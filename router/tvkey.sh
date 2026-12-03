#!/system/bin/sh
# Runs ON the TV (Android TV shell user), one run per connection: `nc -L -p 8099 sh tvkey.sh` (see tv-arm.sh).
# Reads one word, presses that key. Whitelist only: anyone on the LAN can reach this port.
read -r k
case "$k" in
  up) c=DPAD_UP ;; down) c=DPAD_DOWN ;; left) c=DPAD_LEFT ;; right) c=DPAD_RIGHT ;; ok) c=DPAD_CENTER ;;
  back) c=BACK ;; home) c=HOME ;; play) c=MEDIA_PLAY_PAUSE ;; rew) c=MEDIA_REWIND ;; ff) c=MEDIA_FAST_FORWARD ;;
  volup) c=VOLUME_UP ;; voldown) c=VOLUME_DOWN ;; mute) c=VOLUME_MUTE ;; power) c=POWER ;;
  ping) echo ok; exit 0 ;;
  *) echo bad; exit 0 ;;
esac
input keyevent KEYCODE_$c && echo ok
