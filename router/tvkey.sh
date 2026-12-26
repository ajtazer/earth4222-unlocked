#!/system/bin/sh
# Runs ON the TV (Android TV shell user), one run per connection: `nc -L -p 8099 sh tvkey.sh` (see tv-arm.sh).
# Reads one line: a key word, or t<hex> = type that text (`input text`; hex of its printable ASCII bytes).
# Whitelist only: anyone on the LAN can reach this port.
read -r k
case "$k" in
  up) c=DPAD_UP ;; down) c=DPAD_DOWN ;; left) c=DPAD_LEFT ;; right) c=DPAD_RIGHT ;; ok) c=DPAD_CENTER ;;
  back) c=BACK ;; home) c=HOME ;; play) c=MEDIA_PLAY_PAUSE ;; rew) c=MEDIA_REWIND ;; ff) c=MEDIA_FAST_FORWARD ;;
  volup) c=VOLUME_UP ;; voldown) c=VOLUME_DOWN ;; mute) c=VOLUME_MUTE ;; power) c=POWER ;; del) c=DEL ;;
  ping) echo ok; exit 0 ;;
  t*)  # hex bytes -> `input text`; decoded by hand: the TV shell has no xxd
    h=${k#t}
    case "$h" in '' | *[!0-9a-f]*) echo bad; exit 0 ;; esac
    [ $(( ${#h} % 2 )) = 0 ] || { echo bad; exit 0; }
    v=$h
    while [ -n "$v" ]; do  # check every byte first: a bad byte must not type the text before it
      b=$((0x${v%${v#??}})); v=${v#??}
      [ "$b" -ge 32 ] && [ "$b" -le 126 ] || { echo bad; exit 0; }
    done
    s=""
    while [ -n "$h" ]; do
      b=$((0x${h%${h#??}})); h=${h#??}
      s="$s$(printf "\\$((b / 64))$((b / 8 % 8))$((b % 8))")"
      # `input text` turns the two characters %s into a space, so never let a % meet an s in the same call
      if [ "$b" = 37 ]; then input text "$s"; s=""; fi
    done
    [ -n "$s" ] && input text "$s"
    echo ok; exit 0 ;;
  *) echo bad; exit 0 ;;
esac
input keyevent KEYCODE_$c && echo ok
