package api

import (
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"math"
	"net/http"
	"regexp"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/fuyutsuki4427/to-do-list/server/internal/config"
	"github.com/fuyutsuki4427/to-do-list/server/internal/store"
	"golang.org/x/crypto/bcrypt"
)

const (
	authBodyLimit = 64 << 10
	syncBodyLimit = 2 << 20
	bcryptCost    = 11
	longHashTag   = "bcrypt-sha256:"
)

var usernamePattern = regexp.MustCompile(`^[a-zA-Z0-9._-]{3,32}$`)

type handler struct {
	cfg       config.Config
	store     *store.Store
	logger    *slog.Logger
	limiter   *rateLimiter
	dummyHash []byte
}

type authRequest struct {
	Username   string `json:"username"`
	Password   string `json:"password"`
	InviteCode string `json:"inviteCode"`
}

type userResponse struct {
	User store.User `json:"user"`
}

type sessionResponse struct {
	Token string     `json:"token"`
	User  store.User `json:"user"`
}

type syncRequest struct {
	Cursor  int64              `json:"cursor"`
	Changes []store.TodoRecord `json:"changes"`
}

type syncResponse struct {
	Cursor     int64              `json:"cursor"`
	ServerTime int64              `json:"serverTime"`
	Changes    []store.TodoRecord `json:"changes"`
}

func New(cfg config.Config, db *store.Store, logger *slog.Logger) (http.Handler, error) {
	var dummyPassword [32]byte
	rand.Read(dummyPassword[:])
	dummyHash, err := bcrypt.GenerateFromPassword(dummyPassword[:], bcryptCost)
	if err != nil {
		return nil, err
	}
	h := &handler{cfg: cfg, store: db, logger: logger, limiter: newRateLimiter(cfg.RateLimitPerMin), dummyHash: dummyHash}
	mux := http.NewServeMux()
	addRoute(mux, "GET", "/api/v1/health", h.health)
	addRoute(mux, "POST", "/api/v1/auth/register", h.limitAuth(h.register))
	addRoute(mux, "POST", "/api/v1/auth/login", h.limitAuth(h.login))
	addRoute(mux, "POST", "/api/v1/auth/logout", h.withAuth(h.logout))
	addRoute(mux, "GET", "/api/v1/auth/me", h.withAuth(h.me))
	addRoute(mux, "POST", "/api/v1/sync", h.withAuth(h.sync))
	mux.HandleFunc("/", func(w http.ResponseWriter, _ *http.Request) {
		writeError(w, http.StatusNotFound, "Not found", "invalid_request")
	})
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		mux.ServeHTTP(w, r)
	}), nil
}

func addRoute(mux *http.ServeMux, method, path string, endpoint http.HandlerFunc) {
	mux.HandleFunc(method+" "+path, endpoint)
	mux.HandleFunc(path, func(w http.ResponseWriter, _ *http.Request) {
		allow := method
		if method == http.MethodGet {
			allow += ", HEAD"
		}
		w.Header().Set("Allow", allow)
		writeError(w, http.StatusMethodNotAllowed, "Method not allowed", "invalid_request")
	})
}

func (h *handler) health(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusOK, struct {
		Status            string `json:"status"`
		AllowRegistration bool   `json:"allowRegistration"`
		InviteRequired    bool   `json:"inviteRequired"`
	}{"ok", h.cfg.AllowRegistration, h.cfg.AllowRegistration && h.cfg.InviteCode != ""})
}

func (h *handler) limitAuth(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if !h.limiter.allow(clientIP(r, h.cfg.TrustedProxies), time.Now()) {
			writeError(w, http.StatusTooManyRequests, "Too many requests", "rate_limited")
			return
		}
		next(w, r)
	}
}

func (h *handler) register(w http.ResponseWriter, r *http.Request) {
	if !h.cfg.AllowRegistration {
		writeError(w, http.StatusForbidden, "Registration is disabled", "registration_disabled")
		return
	}
	input, ok := readJSON[authRequest](w, r, authBodyLimit)
	if !ok {
		return
	}
	username := strings.TrimSpace(input.Username)
	passwordLength := utf8.RuneCountInString(input.Password)
	if !usernamePattern.MatchString(username) || passwordLength < 8 || passwordLength > 128 {
		writeError(w, http.StatusBadRequest, "Invalid username or password format", "invalid_request")
		return
	}
	if h.cfg.InviteCode != "" {
		expected := sha256.Sum256([]byte(h.cfg.InviteCode))
		provided := sha256.Sum256([]byte(input.InviteCode))
		if subtle.ConstantTimeCompare(expected[:], provided[:]) != 1 {
			writeError(w, http.StatusForbidden, "Invalid invite code", "invalid_invite_code")
			return
		}
	}
	passwordHash, err := hashPassword(input.Password)
	if err != nil {
		h.internalError(w, "hash registration password")
		return
	}
	token := newToken()
	now := time.Now().UnixMilli()
	user, err := h.store.CreateUserWithSession(r.Context(), username, passwordHash, tokenDigest(token), now, h.expiresAt(now))
	if errors.Is(err, store.ErrUsernameTaken) {
		writeError(w, http.StatusConflict, "Username is taken", "username_taken")
		return
	}
	if err != nil {
		h.internalError(w, "register account")
		return
	}
	writeJSON(w, http.StatusCreated, sessionResponse{Token: token, User: user})
}

func (h *handler) login(w http.ResponseWriter, r *http.Request) {
	input, ok := readJSON[authRequest](w, r, authBodyLimit)
	if !ok {
		return
	}
	user, err := h.store.GetUserByUsername(r.Context(), strings.TrimSpace(input.Username))
	if errors.Is(err, store.ErrNotFound) {
		material, _ := passwordMaterial(input.Password)
		_ = bcrypt.CompareHashAndPassword(h.dummyHash, material)
		invalidCredentials(w)
		return
	}
	if err != nil {
		h.internalError(w, "look up login account")
		return
	}
	if !verifyPassword(user.PasswordHash, input.Password) {
		invalidCredentials(w)
		return
	}
	token := newToken()
	now := time.Now().UnixMilli()
	if err := h.store.CreateSession(r.Context(), user.ID, tokenDigest(token), now, h.expiresAt(now)); err != nil {
		h.internalError(w, "create login session")
		return
	}
	writeJSON(w, http.StatusOK, sessionResponse{Token: token, User: user})
}

func invalidCredentials(w http.ResponseWriter) {
	writeError(w, http.StatusUnauthorized, "Invalid username or password", "invalid_credentials")
}

func passwordMaterial(password string) ([]byte, string) {
	if len(password) <= 72 {
		return []byte(password), ""
	}
	// Bcrypt accepts at most 72 bytes. Tag the SHA-256 input format for longer passwords.
	digest := sha256.Sum256([]byte(password))
	return []byte(hex.EncodeToString(digest[:])), longHashTag
}

func hashPassword(password string) (string, error) {
	material, tag := passwordMaterial(password)
	hash, err := bcrypt.GenerateFromPassword(material, bcryptCost)
	return tag + string(hash), err
}

func verifyPassword(hash, password string) bool {
	material, providedTag := passwordMaterial(password)
	bcryptHash, longPassword := strings.CutPrefix(hash, longHashTag)
	matches := bcrypt.CompareHashAndPassword([]byte(bcryptHash), material) == nil
	return matches && longPassword == (providedTag == longHashTag)
}

func newToken() string {
	var raw [32]byte
	rand.Read(raw[:])
	return base64.RawURLEncoding.EncodeToString(raw[:])
}

func tokenDigest(token string) string {
	digest := sha256.Sum256([]byte(token))
	return hex.EncodeToString(digest[:])
}

func (h *handler) expiresAt(now int64) int64 {
	const millisPerDay = int64(24 * time.Hour / time.Millisecond)
	days := int64(h.cfg.SessionTTLDays)
	if days > (math.MaxInt64-now)/millisPerDay {
		return math.MaxInt64
	}
	return now + days*millisPerDay
}

func (h *handler) withAuth(next func(http.ResponseWriter, *http.Request, store.User, string)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		fields := strings.Fields(r.Header.Get("Authorization"))
		if len(fields) != 2 || !strings.EqualFold(fields[0], "Bearer") {
			unauthorized(w)
			return
		}
		hash := tokenDigest(fields[1])
		user, err := h.store.GetUserBySessionTokenHash(r.Context(), hash, time.Now().UnixMilli())
		if errors.Is(err, store.ErrNotFound) {
			unauthorized(w)
			return
		}
		if err != nil {
			h.internalError(w, "look up session")
			return
		}
		next(w, r, user, hash)
	}
}

func unauthorized(w http.ResponseWriter) {
	w.Header().Set("WWW-Authenticate", "Bearer")
	writeError(w, http.StatusUnauthorized, "Unauthorized", "unauthorized")
}

func (h *handler) logout(w http.ResponseWriter, r *http.Request, _ store.User, hash string) {
	if err := h.store.DeleteSession(r.Context(), hash); err != nil {
		h.internalError(w, "delete session")
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func (h *handler) me(w http.ResponseWriter, _ *http.Request, user store.User, _ string) {
	writeJSON(w, http.StatusOK, userResponse{User: user})
}

func (h *handler) sync(w http.ResponseWriter, r *http.Request, user store.User, _ string) {
	input, ok := readJSON[syncRequest](w, r, syncBodyLimit)
	if !ok {
		return
	}
	if input.Cursor < 0 {
		writeError(w, http.StatusBadRequest, "Invalid sync cursor", "invalid_request")
		return
	}
	cursor, pulled, err := h.store.SyncTodos(r.Context(), user.ID, input.Cursor, input.Changes)
	if errors.Is(err, store.ErrInvalidTodo) {
		writeError(w, http.StatusBadRequest, "Invalid todo record", "invalid_request")
		return
	}
	if err != nil {
		h.internalError(w, "sync todos")
		return
	}
	writeJSON(w, http.StatusOK, syncResponse{Cursor: cursor, ServerTime: time.Now().UnixMilli(), Changes: pulled})
}

func readJSON[T any](w http.ResponseWriter, r *http.Request, limit int64) (*T, bool) {
	r.Body = http.MaxBytesReader(w, r.Body, limit)
	defer r.Body.Close()
	decoder := json.NewDecoder(r.Body)
	var input *T
	err := decoder.Decode(&input)
	if err == nil {
		err = decoder.Decode(new(json.RawMessage))
		if errors.Is(err, io.EOF) && input != nil {
			return input, true
		}
	}
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, http.StatusRequestEntityTooLarge, "Request body too large", "invalid_request")
	} else {
		writeError(w, http.StatusBadRequest, "Invalid JSON request", "invalid_request")
	}
	return nil, false
}

func (h *handler) internalError(w http.ResponseWriter, operation string) {
	h.logger.Error("Request failed", "operation", operation)
	writeError(w, http.StatusInternalServerError, "Internal server error", "internal_error")
}

func writeError(w http.ResponseWriter, status int, message, code string) {
	writeJSON(w, status, struct {
		Error string `json:"error"`
		Code  string `json:"code"`
	}{message, code})
}

func writeJSON(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(value)
}
