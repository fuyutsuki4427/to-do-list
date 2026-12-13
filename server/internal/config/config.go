package config

import (
	"bufio"
	"errors"
	"fmt"
	"io/fs"
	"net/netip"
	"os"
	"strconv"
	"strings"
)

type Config struct {
	ListenAddr        string
	DBPath            string
	AllowRegistration bool
	InviteCode        string
	SessionTTLDays    int
	RateLimitPerMin   int
	TrustedProxies    []netip.Prefix
}

func Load() (Config, error) {
	path := os.Getenv("ENV_FILE")
	explicit := path != ""
	if !explicit {
		path = ".env"
	}
	fileValues, err := readEnvFile(path)
	if err != nil && (explicit || !errors.Is(err, fs.ErrNotExist)) {
		return Config{}, err
	}
	lookup := func(key, fallback string) string {
		if value, ok := os.LookupEnv(key); ok {
			return value
		}
		if value, ok := fileValues[key]; ok {
			return value
		}
		return fallback
	}
	cfg := Config{
		ListenAddr: lookup("LISTEN_ADDR", ":8080"),
		DBPath:     lookup("DB_PATH", "./data/liubai.db"),
		InviteCode: strings.TrimSpace(lookup("INVITE_CODE", "")),
	}
	cfg.AllowRegistration, err = strconv.ParseBool(strings.TrimSpace(lookup("ALLOW_REGISTRATION", "true")))
	if err != nil {
		return Config{}, errors.New("ALLOW_REGISTRATION must be a boolean")
	}
	cfg.SessionTTLDays, err = positiveInt("SESSION_TTL_DAYS", lookup("SESSION_TTL_DAYS", "90"))
	if err != nil {
		return Config{}, err
	}
	cfg.RateLimitPerMin, err = positiveInt("RATE_LIMIT_PER_MIN", lookup("RATE_LIMIT_PER_MIN", "20"))
	if err != nil {
		return Config{}, err
	}
	if cfg.ListenAddr == "" || cfg.DBPath == "" {
		return Config{}, errors.New("LISTEN_ADDR and DB_PATH must be non-empty")
	}
	if value := strings.TrimSpace(lookup("TRUSTED_PROXY_CIDRS", "")); value != "" {
		for _, entry := range strings.Split(value, ",") {
			prefix, err := netip.ParsePrefix(strings.TrimSpace(entry))
			if err != nil || prefix.Addr().Is4In6() {
				return Config{}, errors.New("TRUSTED_PROXY_CIDRS must contain comma-separated IPv4 or IPv6 CIDRs")
			}
			cfg.TrustedProxies = append(cfg.TrustedProxies, prefix.Masked())
		}
	}
	return cfg, nil
}

func positiveInt(key, value string) (int, error) {
	n, err := strconv.Atoi(strings.TrimSpace(value))
	if err != nil || n < 1 {
		return 0, fmt.Errorf("%s must be a positive integer", key)
	}
	return n, nil
}

func readEnvFile(path string) (map[string]string, error) {
	file, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer file.Close()

	values := make(map[string]string)
	scanner := bufio.NewScanner(file)
	for line := 1; scanner.Scan(); line++ {
		entry := strings.TrimSpace(strings.TrimPrefix(scanner.Text(), "\uFEFF"))
		if entry == "" || strings.HasPrefix(entry, "#") {
			continue
		}
		entry = strings.TrimPrefix(entry, "export ")
		key, value, ok := strings.Cut(entry, "=")
		key = strings.TrimSpace(key)
		if !ok || key == "" || strings.ContainsAny(key, " \t") {
			return nil, fmt.Errorf("invalid environment assignment on line %d", line)
		}
		value, ok = envValue(strings.TrimSpace(value))
		if !ok {
			return nil, fmt.Errorf("invalid environment value on line %d", line)
		}
		values[key] = value
	}
	return values, scanner.Err()
}

func envValue(value string) (string, bool) {
	if value != "" && (value[0] == '"' || value[0] == '\'') {
		quote := value[0]
		for i := 1; i < len(value); i++ {
			if quote == '"' && value[i] == '\\' {
				i++
				continue
			}
			if value[i] != quote {
				continue
			}
			rest := strings.TrimSpace(value[i+1:])
			if rest != "" && !strings.HasPrefix(rest, "#") {
				return "", false
			}
			if quote == '\'' {
				return value[1:i], true
			}
			decoded, err := strconv.Unquote(value[:i+1])
			return decoded, err == nil
		}
		return "", false
	}
	for i := 1; i < len(value); i++ {
		if value[i] == '#' && (value[i-1] == ' ' || value[i-1] == '\t') {
			return strings.TrimSpace(value[:i]), true
		}
	}
	return value, true
}
