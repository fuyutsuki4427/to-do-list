package api

import (
	"net"
	"net/http"
	"net/netip"
	"strings"
	"sync"
	"time"
)

type authBucket struct {
	tokens float64
	seen   time.Time
}

type rateLimiter struct {
	mu       sync.Mutex
	buckets  map[netip.Addr]authBucket
	capacity float64
	sweepAt  time.Time
}

func newRateLimiter(perMinute int) *rateLimiter {
	return &rateLimiter{buckets: make(map[netip.Addr]authBucket), capacity: float64(perMinute)}
}

func (l *rateLimiter) allow(ip netip.Addr, now time.Time) bool {
	l.mu.Lock()
	defer l.mu.Unlock()
	if !now.Before(l.sweepAt) {
		for address, bucket := range l.buckets {
			if now.Sub(bucket.seen) >= 2*time.Minute {
				delete(l.buckets, address)
			}
		}
		l.sweepAt = now.Add(time.Minute)
	}
	bucket, exists := l.buckets[ip]
	if exists {
		elapsed := max(0, now.Sub(bucket.seen))
		bucket.tokens = min(l.capacity, bucket.tokens+l.capacity*float64(elapsed)/float64(time.Minute))
	} else {
		bucket.tokens = l.capacity
	}
	bucket.seen = now
	allowed := bucket.tokens >= 1
	if allowed {
		bucket.tokens--
	}
	l.buckets[ip] = bucket
	return allowed
}

func clientIP(r *http.Request, trustedProxies []netip.Prefix) netip.Addr {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	peer := parseIP(host)
	if !isTrusted(peer, trustedProxies) {
		return peer
	}
	if forwarded := strings.Join(r.Header.Values("X-Forwarded-For"), ","); forwarded != "" {
		// Work from the nearest hop back to the first address outside the trusted chain.
		hops := strings.Split(forwarded, ",")
		for i := len(hops) - 1; i >= 0; i-- {
			hop := parseIP(hops[i])
			if !hop.IsValid() {
				return peer
			}
			if !isTrusted(hop, trustedProxies) {
				return hop
			}
		}
		return peer
	}
	if realIP := parseIP(r.Header.Get("X-Real-IP")); realIP.IsValid() {
		return realIP
	}
	return peer
}

func parseIP(value string) netip.Addr {
	ip, err := netip.ParseAddr(strings.TrimSpace(value))
	if err != nil {
		return netip.Addr{}
	}
	return ip.WithZone("").Unmap()
}

func isTrusted(ip netip.Addr, prefixes []netip.Prefix) bool {
	for _, prefix := range prefixes {
		if prefix.Contains(ip) {
			return true
		}
	}
	return false
}
