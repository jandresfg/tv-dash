#!/usr/bin/env bash
#
# start-shizuku.sh
#
# Start Shizuku on an Android TV device (built for a Chromecast with Google TV)
# from a computer with adb, so TV Dash can run its actions. Shizuku stops on
# every reboot. Starting it from the Shizuku app on the TV works too; this
# script is the alternative, and it also keeps adb reachable over Ethernet.
#
# Wireless debugging only works on Wi-Fi, so after a reboot: switch the
# Chromecast to Wi-Fi, turn on Developer options > Wireless debugging, run
# this script, then plug Ethernet back in. Shizuku keeps running until the
# next reboot.
#
# The script also turns on classic network adb (port 5555), so until the next
# reboot the computer can reach the Chromecast over Ethernet too:
#   adb connect <ethernet-ip>:5555   (Settings > Network & Internet > Ethernet; DHCP may change it)
#
# Usage:
#   scripts/start-shizuku.sh                          # connect (mDNS discovery) and start
#   scripts/start-shizuku.sh <ip:port>                # connect to the Wireless debugging address
#   scripts/start-shizuku.sh pair <ip:port> <code>    # pair first ("Pair device with pairing code")
#
# Pairing is needed only if this computer was never paired or the pairing was reset.
# Requires adb (Android platform-tools) on the computer.

set -euo pipefail

if [[ "${1:-}" == "pair" ]]; then
  adb pair "$2" "$3"
  shift 3
fi

if [[ -n "${1:-}" ]]; then
  adb connect "$1"
  serial="$1"
else
  # adb auto-connects paired devices it sees over mDNS; use that if present.
  # mDNS discovery can take several seconds after pairing.
  serial=""
  for _ in $(seq 15); do
    serial=$(adb devices | awk '/_adb-tls-connect.*\tdevice$/ {print $1; exit}')
    [[ -z "$serial" ]] && serial=$(adb mdns services | awk '/_adb-tls-connect/ {print $3; exit}')
    [[ -n "$serial" ]] && break
    sleep 1
  done
  if [[ "$serial" != *_adb-tls-connect* ]]; then
    [[ -z "$serial" ]] && { echo "No Chromecast found via mDNS. Is Wireless debugging on?" >&2; exit 1; }
    adb connect "$serial"
  fi
fi

# Switch to classic network adb first: "adb tcpip" restarts adbd on the device,
# which kills anything started through it, Shizuku included.
ip=$(adb -s "$serial" shell "ip -4 addr show wlan0" | awk '/inet / {sub(/\/.*/, "", $2); print $2}')
adb -s "$serial" tcpip 5555
sleep 3
adb connect "$ip:5555"
serial="$ip:5555"

dir=$(adb -s "$serial" shell pm path moe.shizuku.privileged.api | sed 's/^package://; s/base\.apk$//')
[[ -z "$dir" ]] && { echo "Shizuku is not installed on the device." >&2; exit 1; }
adb -s "$serial" shell "${dir}lib/arm/libshizuku.so"
