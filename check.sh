P=dev.wuwani.nanibot
shot() { adb exec-out screencap -p > out/$1.png; }
pos() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml out/u.xml >/dev/null 2>&1; python3 - "$1" <<'PY'
import re,sys
s=open('out/u.xml').read()
m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(sys.argv[1]),s)
if m: a=list(map(int,m.groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2)
PY
}
flip() { xy=$(pos "$1"); echo "flip $1 $xy"; adb shell input tap 280 $((${xy#* } + 25)); }
say() { echo "$(date +%H:%M:%S) $*"; }
peer() { say "$1: $(/tmp/ts/tailscale --socket=/tmp/td.sock status --json | python3 -c 'import json,sys; print([(p["HostName"],"online" if p["Online"] else "offline") for p in json.load(sys.stdin)["Peer"].values()])') requests: $(grep -c 'HTTP/1.1' out/requests.txt)"; }
start() { adb shell am start -W -n $P/.MainActivity >/dev/null; }
{
adb install app/build/outputs/apk/release/app-release.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
start; sleep 5; adb shell input tap 290 595; sleep 2
for i in 1 2 3; do adb shell input swipe 5 420 5 120 600; sleep 1; done
flip "Use built-in Tailscale"; sleep 10; shot 1-on
for i in 1 2 3; do adb shell input swipe 5 420 5 120 600; sleep 1; done
flip "Status in notification bar"; sleep 2; shot 3-notif-off
say "== notification off, home"; adb shell input keyevent HOME; sleep 5; peer f; sleep 150; peer "g after 150s"
adb shell input tap 28 595 >/dev/null
for r in 1 2; do
  start; say "reopened $r"; adb shell input tap 28 595
  for i in 1 2 3 4 5 6 7 8; do sleep 2; say "$i $(grep -c 'HTTP/1.1' out/requests.txt) $(tail -1 out/requests.txt | cut -c1-90)"; shot r$r-$i; done
  adb shell input keyevent HOME; sleep 140; peer "away $r"
done
echo "pid $(adb shell pidof $P)"; adb logcat -d | grep -E "FATAL|F DEBUG" 
} 2>&1 | tee out/run.txt
adb logcat -d | grep -iE "FATAL|AndroidRuntime: |freez.*nanibot|GoLog.*(route|gateway)" | tail -60 > out/logcat.txt
