package store

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"math"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"
	"modernc.org/sqlite"
	sqlite3 "modernc.org/sqlite/lib"
)

var (
	ErrUsernameTaken = errors.New("username taken")
	ErrNotFound      = errors.New("record not found")
	ErrInvalidTodo   = errors.New("invalid todo")
)

type User struct {
	ID           string `json:"id"`
	Username     string `json:"username"`
	PasswordHash string `json:"-"`
}

type TodoRecord struct {
	SyncID        string  `json:"syncId"`
	Content       string  `json:"content"`
	CreatedDate   string  `json:"createdDate"`
	IsPinned      bool    `json:"isPinned"`
	PinnedAt      *int64  `json:"pinnedAt"`
	CompletedDate *string `json:"completedDate"`
	CompletedAt   *int64  `json:"completedAt"`
	CreatedAt     int64   `json:"createdAt"`
	UpdatedAt     int64   `json:"updatedAt"`
	DeletedAt     *int64  `json:"deletedAt"`
}

type Store struct {
	db *sql.DB
}

const schema = `
CREATE TABLE IF NOT EXISTS users (
	id TEXT PRIMARY KEY,
	username TEXT NOT NULL UNIQUE COLLATE NOCASE,
	password_hash TEXT NOT NULL,
	created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS sessions (
	token_hash TEXT PRIMARY KEY,
	user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
	created_at INTEGER NOT NULL,
	expires_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sessions_user_id ON sessions(user_id);
CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON sessions(expires_at);
CREATE TABLE IF NOT EXISTS todos (
	user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
	sync_id TEXT NOT NULL,
	content TEXT NOT NULL,
	created_date TEXT NOT NULL,
	is_pinned INTEGER NOT NULL DEFAULT 0,
	pinned_at INTEGER,
	completed_date TEXT,
	completed_at INTEGER,
	created_at INTEGER NOT NULL,
	updated_at INTEGER NOT NULL,
	deleted_at INTEGER,
	server_seq INTEGER NOT NULL,
	PRIMARY KEY (user_id, sync_id)
);
CREATE INDEX IF NOT EXISTS idx_todos_user_seq ON todos(user_id, server_seq);
CREATE TABLE IF NOT EXISTS user_seq (
	user_id TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
	last_seq INTEGER NOT NULL DEFAULT 0
);
`

func Open(ctx context.Context, path string) (*Store, error) {
	dsn := ":memory:"
	if path != dsn {
		absolute, err := filepath.Abs(path)
		if err != nil {
			return nil, err
		}
		if err := os.MkdirAll(filepath.Dir(absolute), 0o700); err != nil {
			return nil, fmt.Errorf("create database directory: %w", err)
		}
		slashPath := filepath.ToSlash(absolute)
		if !strings.HasPrefix(slashPath, "/") {
			slashPath = "/" + slashPath
		}
		dsn = (&url.URL{Scheme: "file", Path: slashPath}).String()
	}
	// The driver runs these pragmas on every connection, including replacements.
	pragmas := url.Values{"_pragma": {
		"busy_timeout(5000)", "journal_mode(WAL)", "foreign_keys(ON)", "synchronous(NORMAL)",
	}}
	db, err := sql.Open("sqlite", dsn+"?"+pragmas.Encode())
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1)
	if err := migrate(ctx, db); err != nil {
		db.Close()
		return nil, fmt.Errorf("migrate database: %w", err)
	}
	return &Store{db: db}, nil
}

func migrate(ctx context.Context, db *sql.DB) error {
	tx, err := db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	if _, err := tx.ExecContext(ctx, schema); err != nil {
		return err
	}
	return tx.Commit()
}

func (s *Store) Close() error {
	return s.db.Close()
}

type executor interface {
	ExecContext(context.Context, string, ...any) (sql.Result, error)
}

func (s *Store) CreateUser(ctx context.Context, username, passwordHash string) (User, error) {
	return createUser(ctx, s.db, username, passwordHash, time.Now().UnixMilli())
}

func createUser(ctx context.Context, db executor, username, passwordHash string, nowMs int64) (User, error) {
	id, err := uuid.NewRandom()
	if err != nil {
		return User{}, err
	}
	user := User{ID: id.String(), Username: username, PasswordHash: passwordHash}
	_, err = db.ExecContext(ctx, "INSERT INTO users (id, username, password_hash, created_at) VALUES (?, ?, ?, ?)",
		user.ID, user.Username, user.PasswordHash, nowMs)
	var sqliteErr *sqlite.Error
	if errors.As(err, &sqliteErr) && sqliteErr.Code() == sqlite3.SQLITE_CONSTRAINT_UNIQUE {
		return User{}, ErrUsernameTaken
	}
	if err != nil {
		return User{}, err
	}
	return user, nil
}

func (s *Store) CreateUserWithSession(ctx context.Context, username, passwordHash, tokenHash string, nowMs, expiresAtMs int64) (User, error) {
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return User{}, err
	}
	defer tx.Rollback()
	user, err := createUser(ctx, tx, username, passwordHash, nowMs)
	if err != nil {
		return User{}, err
	}
	if err := createSession(ctx, tx, user.ID, tokenHash, nowMs, expiresAtMs); err != nil {
		return User{}, err
	}
	if err := tx.Commit(); err != nil {
		return User{}, err
	}
	return user, nil
}

func (s *Store) GetUserByUsername(ctx context.Context, username string) (User, error) {
	return scanUser(s.db.QueryRowContext(ctx, "SELECT id, username, password_hash FROM users WHERE username = ?", username))
}

func (s *Store) CreateSession(ctx context.Context, userID, tokenHash string, nowMs, expiresAtMs int64) error {
	return createSession(ctx, s.db, userID, tokenHash, nowMs, expiresAtMs)
}

func createSession(ctx context.Context, db executor, userID, tokenHash string, nowMs, expiresAtMs int64) error {
	_, err := db.ExecContext(ctx, "INSERT INTO sessions (token_hash, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)",
		tokenHash, userID, nowMs, expiresAtMs)
	return err
}

func (s *Store) GetUserBySessionTokenHash(ctx context.Context, tokenHash string, nowMs int64) (User, error) {
	return scanUser(s.db.QueryRowContext(ctx, `
		SELECT u.id, u.username, u.password_hash FROM sessions s JOIN users u ON u.id = s.user_id
		WHERE s.token_hash = ? AND s.expires_at > ?`, tokenHash, nowMs))
}

func scanUser(row *sql.Row) (User, error) {
	var user User
	err := row.Scan(&user.ID, &user.Username, &user.PasswordHash)
	if errors.Is(err, sql.ErrNoRows) {
		return User{}, ErrNotFound
	}
	return user, err
}

func (s *Store) DeleteSession(ctx context.Context, tokenHash string) error {
	_, err := s.db.ExecContext(ctx, "DELETE FROM sessions WHERE token_hash = ?", tokenHash)
	return err
}

const upsertTodo = `
INSERT INTO todos (
	user_id, sync_id, content, created_date, is_pinned, pinned_at, completed_date,
	completed_at, created_at, updated_at, deleted_at, server_seq
) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
ON CONFLICT (user_id, sync_id) DO UPDATE SET
	content = excluded.content, created_date = excluded.created_date,
	is_pinned = excluded.is_pinned, pinned_at = excluded.pinned_at,
	completed_date = excluded.completed_date, completed_at = excluded.completed_at,
	created_at = excluded.created_at, updated_at = excluded.updated_at,
	deleted_at = excluded.deleted_at, server_seq = excluded.server_seq
`

func (s *Store) SyncTodos(ctx context.Context, userID string, cursor int64, changes []TodoRecord) (int64, []TodoRecord, error) {
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return 0, nil, err
	}
	defer tx.Rollback()
	if _, err := tx.ExecContext(ctx, "INSERT INTO user_seq (user_id) VALUES (?) ON CONFLICT (user_id) DO NOTHING", userID); err != nil {
		return 0, nil, err
	}
	var seq int64
	if err := tx.QueryRowContext(ctx, "SELECT last_seq FROM user_seq WHERE user_id = ?", userID).Scan(&seq); err != nil {
		return 0, nil, err
	}
	for _, todo := range changes {
		if !validTodo(todo) {
			return 0, nil, ErrInvalidTodo
		}
		var updatedAt int64
		err := tx.QueryRowContext(ctx, "SELECT updated_at FROM todos WHERE user_id = ? AND sync_id = ?", userID, todo.SyncID).Scan(&updatedAt)
		switch {
		case err == nil && updatedAt > todo.UpdatedAt:
			continue
		case err != nil && !errors.Is(err, sql.ErrNoRows):
			return 0, nil, err
		}
		if seq == math.MaxInt64 {
			return 0, nil, errors.New("user sequence exhausted")
		}
		seq++
		_, err = tx.ExecContext(ctx, upsertTodo, userID, todo.SyncID, todo.Content, todo.CreatedDate,
			todo.IsPinned, todo.PinnedAt, todo.CompletedDate, todo.CompletedAt, todo.CreatedAt, todo.UpdatedAt, todo.DeletedAt, seq)
		if err != nil {
			return 0, nil, err
		}
	}
	if _, err := tx.ExecContext(ctx, "UPDATE user_seq SET last_seq = ? WHERE user_id = ?", seq, userID); err != nil {
		return 0, nil, err
	}
	pulled, err := pullTodos(ctx, tx, userID, cursor)
	if err != nil {
		return 0, nil, err
	}
	if err := tx.Commit(); err != nil {
		return 0, nil, err
	}
	return seq, pulled, nil
}

func pullTodos(ctx context.Context, tx *sql.Tx, userID string, cursor int64) ([]TodoRecord, error) {
	rows, err := tx.QueryContext(ctx, `
		SELECT sync_id, content, created_date, is_pinned, pinned_at, completed_date,
			completed_at, created_at, updated_at, deleted_at
		FROM todos WHERE user_id = ? AND server_seq > ? ORDER BY server_seq ASC`, userID, cursor)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	pulled := make([]TodoRecord, 0)
	for rows.Next() {
		var todo TodoRecord
		if err := rows.Scan(&todo.SyncID, &todo.Content, &todo.CreatedDate, &todo.IsPinned,
			&todo.PinnedAt, &todo.CompletedDate, &todo.CompletedAt, &todo.CreatedAt, &todo.UpdatedAt, &todo.DeletedAt); err != nil {
			return nil, err
		}
		pulled = append(pulled, todo)
	}
	return pulled, rows.Err()
}

func validTodo(todo TodoRecord) bool {
	return todo.SyncID != "" && utf8.RuneCountInString(todo.SyncID) <= 128 &&
		utf8.RuneCountInString(todo.Content) <= 4000 && validDate(todo.CreatedDate) &&
		(todo.CompletedDate == nil || validDate(*todo.CompletedDate))
}

func validDate(date string) bool {
	_, err := time.Parse(time.DateOnly, date)
	return err == nil
}
