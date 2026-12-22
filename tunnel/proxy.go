package tunnel

import (
	"context"
	"crypto/rand"
	"crypto/subtle"
	"errors"
	"log"
	"net"
	"net/http"
	"net/http/httputil"
	"time"
)

const (
	tokenHeader = "X-Tunnel-Token" // only NaniBot knows it, so other apps on the phone can't use the tunnel
	errorHeader = "X-Tunnel-Error" // "login" or "unreachable": the answer is from the tunnel, not from the laptop
)

var errLogin = errors.New("sign-in needed")

type dialFunc func(ctx context.Context, network, addr string) (net.Conn, error)

// proxy is a small HTTP proxy on 127.0.0.1 that sends NaniBot's requests into the tunnel.
type proxy struct {
	addr, token string
	srv         *http.Server
	tr          *http.Transport
}

func newProxy(dial dialFunc, timeout time.Duration, logf func(string, ...any)) (*proxy, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return nil, err
	}
	p := &proxy{addr: ln.Addr().String(), token: rand.Text()}
	p.tr = &http.Transport{
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			ctx, cancel := context.WithTimeout(ctx, timeout)
			defer cancel()
			return dial(ctx, network, addr)
		},
		DisableCompression:  true,
		MaxIdleConnsPerHost: 8,
		IdleConnTimeout:     30 * time.Second,
	}
	rp := &httputil.ReverseProxy{
		Rewrite:       func(r *httputil.ProxyRequest) { r.Out.Host = r.In.Host },
		Transport:     p.tr,
		FlushInterval: -1, // pictures go through right away
		ErrorLog:      log.New(logWriter(logf), "", 0),
		ErrorHandler: func(w http.ResponseWriter, r *http.Request, err error) {
			why := "unreachable"
			if errors.Is(err, errLogin) {
				why = "login"
			}
			if r.Context().Err() == nil {
				logf("%s %s: %v", r.Method, r.URL.Path, err)
			}
			w.Header().Set(errorHeader, why)
			w.WriteHeader(http.StatusBadGateway)
		},
	}
	p.srv = &http.Server{Handler: http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if subtle.ConstantTimeCompare([]byte(r.Header.Get(tokenHeader)), []byte(p.token)) != 1 || r.URL.Scheme != "http" {
			w.WriteHeader(http.StatusProxyAuthRequired)
			return
		}
		r.Header.Del(tokenHeader)
		rp.ServeHTTP(w, r)
	})}
	go p.srv.Serve(ln)
	return p, nil
}

func (p *proxy) close() {
	p.srv.Close()
	p.tr.CloseIdleConnections()
}

type logWriter func(string, ...any)

func (l logWriter) Write(b []byte) (int, error) { l("proxy: %s", b); return len(b), nil }
