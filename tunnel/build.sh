#!/usr/bin/env bash
# Builds app/libs/tunnel.aar (NaniBot's built-in Tailscale). Needs Go and the Android NDK; the GitHub builds run it.
set -euo pipefail
cd "$(dirname "$0")"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-}}"
go test proxy.go proxy_test.go
bin="$(mktemp -d)"
GOBIN="$bin" go install golang.org/x/mobile/cmd/gomobile golang.org/x/mobile/cmd/gobind
mkdir -p ../app/libs
# 16384 = memory page size of newer phones
PATH="$bin:$PATH" gomobile bind -target "${TUNNEL_TARGET:-android/arm64}" -androidapi 26 -javapkg dev.wuwani -trimpath \
  -ldflags "-s -w -linkmode=external -extldflags=-Wl,-z,max-page-size=16384" -o ../app/libs/tunnel.aar .
rm -f ../app/libs/tunnel-sources.jar
ls -l ../app/libs
