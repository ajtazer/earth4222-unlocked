# Copy to config.sh (git-ignored) and fill in. Find the MAC with the bulb's getPilot reply or the router's ARP table.
BULB_MAC=aa:bb:cc:dd:ee:ff   # lowercase, with colons
BULB_IP=192.168.1.34         # fallback when the MAC isn't in ARP yet
TV_MAC=aa:bb:cc:dd:ee:00     # Android TV (adb over network on); lowercase, with colons
TV_IP=192.168.1.49           # fallback when the MAC isn't in ARP
