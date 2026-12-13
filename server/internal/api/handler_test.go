package api_test

import (
	"bytes"
	"context"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/fuyutsuki4427/to-do-list/server/internal/api"
	"github.com/fuyutsuki4427/to-do-list/server/internal/config"
	"github.com/fuyutsuki4427/to-do-list/server/internal/store"
)

func newTestServer(t *testing.T, cfg config.Config) http.Handler {
	t.Helper()
	if cfg.SessionTTLDays <= 0 {
		cfg.SessionTTLDays = 30
	}
	if cfg.RateLimitPerMin <= 0 {
		cfg.RateLimitPerMin = 100
	}
	db, err := store.Open(context.Background(), ":memory:")
	if err != nil {
		t.Fatalf("open sqlite memory store: %v", err)
	}
	t.Cleanup(func() { _ = db.Close() })

	logger := slog.New(slog.NewTextHandler(io.Discard, nil))
	h, err := api.New(cfg, db, logger)
	if err != nil {
		t.Fatalf("create api handler: %v", err)
	}
	return h
}

func doJSON(t *testing.T, h http.Handler, method, path, token string, body any) *httptest.ResponseRecorder {
	t.Helper()
	var reader io.Reader
	if body != nil {
		raw, err := json.Marshal(body)
		if err != nil {
			t.Fatalf("marshal body: %v", err)
		}
		reader = bytes.NewReader(raw)
	}
	req := httptest.NewRequest(method, path, reader)
	req.RemoteAddr = "127.0.0.1:42424"
	if body != nil {
		req.Header.Set("Content-Type", "application/json")
	}
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	rec := httptest.NewRecorder()
	h.ServeHTTP(rec, req)
	return rec
}

func decodeJSON[T any](t *testing.T, rec *httptest.ResponseRecorder) T {
	t.Helper()
	var out T
	if err := json.Unmarshal(rec.Body.Bytes(), &out); err != nil {
		t.Fatalf("decode response (%d): %v, body=%s", rec.Code, err, rec.Body.String())
	}
	return out
}

func TestHealthFlags(t *testing.T) {
	cases := []struct {
		name              string
		allowRegistration bool
		inviteCode        string
		wantAllow         bool
		wantInvite        bool
	}{
		{"open", true, "", true, false},
		{"invite_only", true, "secret-code", true, true},
		{"disabled", false, "secret-code", false, false},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			h := newTestServer(t, config.Config{
				AllowRegistration: tc.allowRegistration,
				InviteCode:        tc.inviteCode,
			})
			rec := doJSON(t, h, http.MethodGet, "/api/v1/health", "", nil)
			if rec.Code != http.StatusOK {
				t.Fatalf("status = %d, want 200", rec.Code)
			}
			var resp struct {
				Status            string `json:"status"`
				AllowRegistration bool   `json:"allowRegistration"`
				InviteRequired    bool   `json:"inviteRequired"`
			}
			resp = decodeJSON[struct {
				Status            string `json:"status"`
				AllowRegistration bool   `json:"allowRegistration"`
				InviteRequired    bool   `json:"inviteRequired"`
			}](t, rec)
			if resp.Status != "ok" || resp.AllowRegistration != tc.wantAllow || resp.InviteRequired != tc.wantInvite {
				t.Fatalf("unexpected health response: %+v", resp)
			}
		})
	}
}

func TestAuthLifecycleAndInviteGate(t *testing.T) {
	h := newTestServer(t, config.Config{
		AllowRegistration: true,
		InviteCode:        "liubai-invite",
	})

	// Missing / wrong invite code rejected
	rec := doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
		"username":   "alice",
		"password":   "strongpass123",
		"inviteCode": "wrong",
	})
	if rec.Code != http.StatusForbidden {
		t.Fatalf("wrong invite status = %d, want 403", rec.Code)
	}

	// Weak password rejected
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
		"username":   "alice",
		"password":   "short",
		"inviteCode": "liubai-invite",
	})
	if rec.Code != http.StatusBadRequest {
		t.Fatalf("weak password status = %d, want 400", rec.Code)
	}

	// Valid registration
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
		"username":   "Alice",
		"password":   "strongpass123",
		"inviteCode": "liubai-invite",
	})
	if rec.Code != http.StatusCreated {
		t.Fatalf("register status = %d, want 201, body=%s", rec.Code, rec.Body.String())
	}
	regResp := decodeJSON[struct {
		Token string     `json:"token"`
		User  store.User `json:"user"`
	}](t, rec)
	if regResp.Token == "" || regResp.User.Username != "Alice" {
		t.Fatalf("unexpected register response: %+v", regResp)
	}

	// Duplicate username (case-insensitive)
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
		"username":   "alice",
		"password":   "strongpass123",
		"inviteCode": "liubai-invite",
	})
	if rec.Code != http.StatusConflict {
		t.Fatalf("duplicate register status = %d, want 409", rec.Code)
	}

	// /auth/me works with token
	rec = doJSON(t, h, http.MethodGet, "/api/v1/auth/me", regResp.Token, nil)
	if rec.Code != http.StatusOK {
		t.Fatalf("/auth/me status = %d, want 200", rec.Code)
	}

	// Logout revokes token immediately
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/logout", regResp.Token, nil)
	if rec.Code != http.StatusNoContent {
		t.Fatalf("logout status = %d, want 204", rec.Code)
	}
	rec = doJSON(t, h, http.MethodGet, "/api/v1/auth/me", regResp.Token, nil)
	if rec.Code != http.StatusUnauthorized {
		t.Fatalf("revoked /auth/me status = %d, want 401", rec.Code)
	}

	// Login works with correct password and rejects wrong password
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/login", "", map[string]string{
		"username": "alice",
		"password": "wrongpassword",
	})
	if rec.Code != http.StatusUnauthorized {
		t.Fatalf("bad login status = %d, want 401", rec.Code)
	}
	rec = doJSON(t, h, http.MethodPost, "/api/v1/auth/login", "", map[string]string{
		"username": "alice",
		"password": "strongpass123",
	})
	if rec.Code != http.StatusOK {
		t.Fatalf("valid login status = %d, want 200", rec.Code)
	}
}

func TestRegistrationDisabledAndRateLimit(t *testing.T) {
	h := newTestServer(t, config.Config{
		AllowRegistration: false,
		RateLimitPerMin:   2,
	})
	rec1 := doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
		"username": "bob",
		"password": "strongpass123",
	})
	if rec1.Code != http.StatusForbidden {
		t.Fatalf("disabled reg status = %d, want 403", rec1.Code)
	}

	_ = doJSON(t, h, http.MethodPost, "/api/v1/auth/login", "", map[string]string{
		"username": "bob",
		"password": "strongpass123",
	})
	rec3 := doJSON(t, h, http.MethodPost, "/api/v1/auth/login", "", map[string]string{
		"username": "bob",
		"password": "strongpass123",
	})
	if rec3.Code != http.StatusTooManyRequests {
		t.Fatalf("rate limited status = %d, want 429", rec3.Code)
	}
}

func TestBidirectionalSyncLWWAndUserIsolation(t *testing.T) {
	h := newTestServer(t, config.Config{AllowRegistration: true})

	register := func(username string) string {
		rec := doJSON(t, h, http.MethodPost, "/api/v1/auth/register", "", map[string]string{
			"username": username,
			"password": "strongpass123",
		})
		if rec.Code != http.StatusCreated {
			t.Fatalf("register %s failed: %d %s", username, rec.Code, rec.Body.String())
		}
		return decodeJSON[struct {
			Token string `json:"token"`
		}](t, rec).Token
	}

	tokenA := register("user_a")
	tokenB := register("user_b")

	// Empty sync returns JSON [] (never null)
	emptyRec := doJSON(t, h, http.MethodPost, "/api/v1/sync", tokenA, map[string]any{
		"cursor":  0,
		"changes": []any{},
	})
	if emptyRec.Code != http.StatusOK {
		t.Fatalf("empty sync status = %d", emptyRec.Code)
	}
	if !strings.Contains(emptyRec.Body.String(), `"changes":[]`) {
		t.Fatalf("expected empty JSON array for changes, got: %s", emptyRec.Body.String())
	}

	// Device A pushes 2 tasks
	pinTs := int64(1001)
	pushA := doJSON(t, h, http.MethodPost, "/api/v1/sync", tokenA, map[string]any{
		"cursor": 0,
		"changes": []store.TodoRecord{
			{
				SyncID:      "todo-1",
				Content:     "起草季度总结",
				CreatedDate: "2026-12-12",
				IsPinned:    true,
				PinnedAt:    &pinTs,
				CreatedAt:   1000,
				UpdatedAt:   1001,
			},
			{
				SyncID:      "todo-2",
				Content:     "整理书架",
				CreatedDate: "2026-12-13",
				CreatedAt:   1002,
				UpdatedAt:   1002,
			},
		},
	})
	if pushA.Code != http.StatusOK {
		t.Fatalf("pushA status = %d, body=%s", pushA.Code, pushA.Body.String())
	}
	resA1 := decodeJSON[struct {
		Cursor  int64              `json:"cursor"`
		Changes []store.TodoRecord `json:"changes"`
	}](t, pushA)
	if resA1.Cursor != 2 || len(resA1.Changes) != 2 {
		t.Fatalf("unexpected resA1: %+v", resA1)
	}

	// User B must NOT see User A's todos
	pullUserB := doJSON(t, h, http.MethodPost, "/api/v1/sync", tokenB, map[string]any{
		"cursor":  0,
		"changes": []any{},
	})
	resUserB := decodeJSON[struct {
		Cursor  int64              `json:"cursor"`
		Changes []store.TodoRecord `json:"changes"`
	}](t, pullUserB)
	if resUserB.Cursor != 0 || len(resUserB.Changes) != 0 {
		t.Fatalf("user isolation violated: %+v", resUserB)
	}

	// Device B (same user_a) updates todo-1 with newer updatedAt and soft-deletes todo-2
	delTs := int64(2005)
	pushDev2 := doJSON(t, h, http.MethodPost, "/api/v1/sync", tokenA, map[string]any{
		"cursor": 2,
		"changes": []store.TodoRecord{
			{
				SyncID:      "todo-1",
				Content:     "完成季度总结终稿",
				CreatedDate: "2026-12-12",
				IsPinned:    false,
				CreatedAt:   1000,
				UpdatedAt:   2000,
			},
			{
				SyncID:      "todo-2",
				Content:     "整理书架",
				CreatedDate: "2026-12-13",
				CreatedAt:   1002,
				UpdatedAt:   delTs,
				DeletedAt:   &delTs,
			},
		},
	})
	if pushDev2.Code != http.StatusOK {
		t.Fatalf("pushDev2 failed: %d %s", pushDev2.Code, pushDev2.Body.String())
	}

	// Device A tries to push stale edit to todo-1 (updatedAt=1500 < 2000) -> LWW keeps server version & returns it!
	pushStale := doJSON(t, h, http.MethodPost, "/api/v1/sync", tokenA, map[string]any{
		"cursor": 2,
		"changes": []store.TodoRecord{
			{
				SyncID:      "todo-1",
				Content:     "旧草稿不应覆盖",
				CreatedDate: "2026-12-12",
				CreatedAt:   1000,
				UpdatedAt:   1500,
			},
		},
	})
	if pushStale.Code != http.StatusOK {
		t.Fatalf("pushStale failed: %d", pushStale.Code)
	}
	resStale := decodeJSON[struct {
		Cursor  int64              `json:"cursor"`
		Changes []store.TodoRecord `json:"changes"`
	}](t, pushStale)
	if resStale.Cursor != 4 || len(resStale.Changes) != 2 {
		t.Fatalf("expected cursor 4 and 2 pulled records, got %+v", resStale)
	}
	if resStale.Changes[0].Content != "完成季度总结终稿" || resStale.Changes[0].UpdatedAt != 2000 {
		t.Fatalf("LWW failed, got %+v", resStale.Changes[0])
	}
	if resStale.Changes[1].DeletedAt == nil || *resStale.Changes[1].DeletedAt != delTs {
		t.Fatalf("tombstone missing, got %+v", resStale.Changes[1])
	}
}
