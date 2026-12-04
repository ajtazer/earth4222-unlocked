#!/bin/bash
# Start the TV's key listener (tvkey.sh on :8099) over adb. It lives until the TV reboots; safe to re-run.
# Uses the TV's own toybox netcat, nothing installed. The router's /api?a=tv&k=... talks to it.
# TV found by MAC via ARP (DHCP moves it); TV_MAC/TV_IP in config.sh.
set -eu
cd "$(dirname "$0")"
. ./config.sh
ADB=${ADB:-$(command -v adb || echo ~/.nexustools/adb)}
ping -c1 -t2 "${TV_IP}" >/dev/null 2>&1 || true   # fills ARP
M=$(echo "$TV_MAC" | sed -E 's/(^|:)0([0-9a-f])/\1\2/g')   # macOS arp drops leading zeros (0a -> a)
IP=$(arp -an | awk -v m="$M" 'tolower($4)==m{gsub(/[()]/,"",$2);print $2;exit}'); IP=${IP:-$TV_IP}
nc -z -G 2 "$IP" 8099 2>/dev/null && { echo "TV listener already up ($IP)"; exit 0; }
nc -z -G 2 "$IP" 5555 2>/dev/null || { echo "TV not reachable at $IP (off, or network debugging disabled)"; exit 1; }
# a long-running adb server can get stuck ("No route to host" while nc gets through): restart it once
"$ADB" connect "$IP:5555" | grep -q "connected to" || { "$ADB" kill-server; "$ADB" connect "$IP:5555" >/dev/null; }
"$ADB" -s "$IP:5555" push tvkey.sh /data/local/tmp/tvkey.sh >/dev/null
# ^: only the listener's own command line starts with "nc"; this wrapper shell's (sh -c ...) contains it too, unanchored pkill kills itself
"$ADB" -s "$IP:5555" shell 'pkill -f "^nc -L -p 8099"; nohup nc -L -p 8099 sh /data/local/tmp/tvkey.sh </dev/null >/dev/null 2>&1 & sleep 1; true'
[ "$(echo ping | nc -w 3 "$IP" 8099)" = ok ] && echo "TV listener up ($IP)" || { echo "TV listener FAILED ($IP)"; exit 1; }
