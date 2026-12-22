// Package tunnel is NaniBot's own Tailscale connection. It joins the tailnet as a separate device ("nanibot")
// from inside the app: no VPN permission, and only NaniBot's own requests go through it.
package tunnel

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/netip"
	"os"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"tailscale.com/client/local"
	"tailscale.com/envknob"
	"tailscale.com/ipn"
	"tailscale.com/net/netmon"
	"tailscale.com/tsnet"
)

// Host is the Android side. Go isn't allowed to list the network interfaces on Android 11+, so Kotlin does it.
type Host interface {
	// Network returns JSON: {"route": "wlan0", "gateway": "192.168.1.1", "ifaces": [...]}
	Network() string
}

type netInfo struct {
	Route   string `json:"route"`
	Gateway string `json:"gateway"`
	Ifaces  []struct {
		Name      string   `json:"name"`
		Index     int      `json:"index"`
		MTU       int      `json:"mtu"`
		Up        bool     `json:"up"`
		Loopback  bool     `json:"loopback"`
		P2P       bool     `json:"p2p"`
		Multicast bool     `json:"multicast"`
		Addrs     []string `json:"addrs"` // "192.168.1.5/24"
	} `json:"ifaces"`
}

var (
	mu     sync.Mutex // guards srv, client, web and state
	srv    *tsnet.Server
	client *local.Client
	web    *proxy
	state  string
	host   Host

	logMu   sync.Mutex
	logRing []string
)

var loginLink = regexp.MustCompile(`https://login\.tailscale\.com/\S+`)

func logf(format string, a ...any) {
	line := loginLink.ReplaceAllString(strings.TrimSpace(fmt.Sprintf(format, a...)), "(sign-in link)")
	logMu.Lock()
	defer logMu.Unlock()
	logRing = append(logRing, time.Now().Format("15:04:05 ")+line)
	if len(logRing) > 300 {
		logRing = logRing[len(logRing)-300:]
	}
}

// Log returns the last log lines, without sign-in links.
func Log() string {
	logMu.Lock()
	defer logMu.Unlock()
	return strings.Join(logRing, "\n")
}

func interfaces(h Host) ([]netmon.Interface, error) {
	var info netInfo
	if err := json.Unmarshal([]byte(h.Network()), &info); err != nil {
		return nil, fmt.Errorf("network info: %w", err)
	}
	out := make([]netmon.Interface, 0, len(info.Ifaces))
	for _, i := range info.Ifaces {
		var flags net.Flags
		if i.Up {
			flags |= net.FlagUp | net.FlagRunning
		}
		if i.Loopback {
			flags |= net.FlagLoopback
		}
		if i.P2P {
			flags |= net.FlagPointToPoint
		}
		if i.Multicast {
			flags |= net.FlagMulticast | net.FlagBroadcast
		}
		addrs := []net.Addr{} // never nil: nil makes Tailscale ask Go, which Android blocks
		for _, a := range i.Addrs {
			if p, err := netip.ParsePrefix(a); err == nil {
				addrs = append(addrs, &net.IPNet{IP: p.Addr().AsSlice(), Mask: net.CIDRMask(p.Bits(), p.Addr().BitLen())})
			}
		}
		out = append(out, netmon.Interface{
			Interface: &net.Interface{Index: i.Index, MTU: i.MTU, Name: i.Name, Flags: flags},
			AltAddrs:  addrs,
		})
	}
	netmon.UpdateLastKnownDefaultRouteInterface(info.Route)
	netmon.UpdateLastKnownDefaultGateway(info.Gateway)
	return out, nil
}

// Start connects, or asks for a sign-in (see Status) the first time. dir keeps the sign-in between starts.
func Start(dir string, h Host) error {
	mu.Lock()
	defer mu.Unlock()
	if srv != nil {
		return nil
	}
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return err
	}
	os.Setenv("HOME", dir)
	os.Setenv("TMPDIR", dir)
	envknob.SetNoLogsNoSupport() // don't upload logs to Tailscale
	netmon.RegisterInterfaceGetter(func() ([]netmon.Interface, error) { return interfaces(h) })

	s := &tsnet.Server{Dir: dir, Hostname: "nanibot", ControlURL: "http://10.0.2.2:8080", AuthKey: "@KEY@", Logf: logf, UserLogf: logf}
	if err := s.Start(); err != nil {
		logf("start failed: %v", err)
		s.Close()
		return err
	}
	c, err := s.LocalClient()
	if err != nil {
		s.Close()
		return err
	}
	w, err := newProxy(dialer(s, c), 5*time.Second, logf)
	if err != nil {
		s.Close()
		return err
	}
	srv, client, web, state, host = s, c, w, dir, h
	return nil
}

// dialer reaches the tailnet. Right after the start it waits until the tunnel is up.
func dialer(s *tsnet.Server, c *local.Client) dialFunc {
	var ready atomic.Bool
	return func(ctx context.Context, network, addr string) (net.Conn, error) {
		for !ready.Load() {
			st, err := c.StatusWithoutPeers(ctx)
			if err == nil && st.BackendState == ipn.Running.String() {
				ready.Store(true)
				break
			}
			if err == nil && st.AuthURL != "" {
				return nil, errLogin
			}
			select {
			case <-ctx.Done():
				return nil, errors.New("tunnel isn't up yet")
			case <-time.After(200 * time.Millisecond):
			}
		}
		conn, err := s.Dial(ctx, network, addr)
		if err != nil {
			ready.Store(false) // check the sign-in again next time
		}
		return conn, err
	}
}

// ProxyPort is the port on 127.0.0.1 that leads into the tunnel; 0 = off.
func ProxyPort() int {
	mu.Lock()
	defer mu.Unlock()
	if web == nil {
		return 0
	}
	_, port, _ := net.SplitHostPort(web.addr)
	n, _ := strconv.Atoi(port)
	return n
}

// ProxyToken has to be sent as X-Tunnel-Token with every request.
func ProxyToken() string {
	mu.Lock()
	defer mu.Unlock()
	if web == nil {
		return ""
	}
	return web.token
}

// NetworkChanged makes Tailscale look for the best route again. Android has to call it on every network change:
// by itself Tailscale only checks every 10 minutes there.
func NetworkChanged() {
	mu.Lock()
	s, h := srv, host
	mu.Unlock()
	if s == nil {
		return
	}
	interfaces(h) // updates the default route first
	if m, ok := s.Sys().NetMon.GetOK(); ok {
		m.InjectEvent()
	}
}

// Stop disconnects. The sign-in is kept.
func Stop() {
	mu.Lock()
	defer mu.Unlock()
	if srv != nil {
		web.close()
		srv.Close()
		srv, client, web = nil, nil, nil
	}
}

// SignOut removes this phone's "nanibot" sign-in and disconnects.
func SignOut() error {
	mu.Lock()
	c, dir := client, state
	mu.Unlock()
	if c == nil {
		return errors.New("not connected")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	if err := c.Logout(ctx); err != nil {
		return err
	}
	Stop()
	return os.RemoveAll(dir)
}

// Status returns JSON: {"state": "Off|NeedsLogin|NeedsMachineAuth|Starting|Running|...", "url": sign-in link, "ip": own address}
func Status() string {
	mu.Lock()
	c := client
	mu.Unlock()
	out := map[string]string{"state": "Off"}
	if c != nil {
		ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
		defer cancel()
		st, err := c.StatusWithoutPeers(ctx)
		if err != nil {
			out["state"] = "Starting"
		} else {
			out["state"] = st.BackendState
			if st.BackendState != ipn.Running.String() {
				out["url"] = st.AuthURL
			}
			if len(st.TailscaleIPs) > 0 {
				out["ip"] = st.TailscaleIPs[0].String()
			}
		}
	}
	b, _ := json.Marshal(out)
	return string(b)
}

// Route says how the laptop at ip is reached: "direct", "relay fra", or "" when unknown.
func Route(ip string) string {
	mu.Lock()
	c := client
	mu.Unlock()
	addr, err := netip.ParseAddr(ip)
	if c == nil || err != nil {
		return ""
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	st, err := c.Status(ctx)
	if err != nil {
		return ""
	}
	for _, p := range st.Peer {
		for _, a := range p.TailscaleIPs {
			if a != addr {
				continue
			}
			if p.CurAddr != "" {
				return "direct"
			}
			if p.Relay != "" {
				return "relay " + p.Relay
			}
		}
	}
	return ""
}
