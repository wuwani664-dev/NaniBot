package tunnel

import (
	"bufio"
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"
)

func setup(t *testing.T, dial dialFunc) (*proxy, *http.Client) {
	p, err := newProxy(dial, time.Second, t.Logf)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(p.close)
	return p, &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(&url.URL{Scheme: "http", Host: p.addr})}}
}

func get(t *testing.T, c *http.Client, method, u, token, body string) *http.Response {
	req, _ := http.NewRequest(method, u, strings.NewReader(body))
	req.Header.Set(tokenHeader, token)
	req.Header.Set("X-Key", "k")
	res, err := c.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { res.Body.Close() })
	return res
}

func TestProxy(t *testing.T) {
	next := make(chan bool)
	laptop := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/stream" {
			for range 3 {
				fmt.Fprintln(w, "frame")
				w.(http.Flusher).Flush()
				<-next // the next frame only comes after the phone got this one
			}
			return
		}
		b, _ := io.ReadAll(r.Body)
		w.WriteHeader(201)
		fmt.Fprint(w, r.Method, r.Host, r.URL.RequestURI(), string(b), r.Header.Get("X-Key"), r.Header.Get(tokenHeader), r.Header.Get("X-Forwarded-For"))
	}))
	defer laptop.Close()
	p, c := setup(t, func(ctx context.Context, n, addr string) (net.Conn, error) {
		if addr != "100.1.2.3:8765" {
			t.Errorf("dialed %s", addr)
		}
		return (&net.Dialer{}).DialContext(ctx, n, laptop.Listener.Addr().String())
	})
	base := "http://100.1.2.3:8765"

	res := get(t, c, "POST", base+"/cmd?a=1", p.token, "{x}")
	b, _ := io.ReadAll(res.Body)
	if res.StatusCode != 201 || string(b) != "POST100.1.2.3:8765/cmd?a=1{x}k" {
		t.Errorf("got %d %q", res.StatusCode, b)
	}
	if res := get(t, c, "GET", base+"/", "wrong", ""); res.StatusCode != 407 {
		t.Errorf("wrong token: %d", res.StatusCode)
	}
	lines := bufio.NewScanner(get(t, c, "GET", base+"/stream", p.token, "").Body)
	for i := range 3 {
		if !lines.Scan() || lines.Text() != "frame" {
			t.Fatalf("frame %d missing", i)
		}
		next <- true
	}
}

func TestProxyErrors(t *testing.T) {
	for want, dial := range map[string]dialFunc{
		"login": func(context.Context, string, string) (net.Conn, error) { return nil, errLogin },
		"unreachable": func(ctx context.Context, _, _ string) (net.Conn, error) {
			<-ctx.Done()
			return nil, errors.New("timeout")
		},
	} {
		p, c := setup(t, dial)
		res := get(t, c, "GET", "http://100.1.2.3:1/x", p.token, "")
		if res.StatusCode != 502 || res.Header.Get(errorHeader) != want {
			t.Errorf("%s: got %d %q", want, res.StatusCode, res.Header.Get(errorHeader))
		}
	}
}
