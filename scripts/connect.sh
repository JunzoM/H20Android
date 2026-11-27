#!/usr/bin/env bash
# 使い方:
#   USB接続:   ./scripts/connect.sh
#   Wi-Fi接続: ./scripts/connect.sh 192.168.x.x
source "$(dirname "$0")/common.sh"

if [ $# -ge 1 ]; then
  host="$1"; case "$host" in *:*) ;; *) host="$host:5555" ;; esac
  adb connect "$host"
  ADB=(adb -s "$host")
fi

"${ADB[@]}" wait-for-device
require_device
echo "接続OK: $SERIAL"
echo "モデル      : $(sh_ getprop ro.product.model)"
echo "表示Ver     : $(sh_ getprop ro.build.version.release)  (SDK $(sh_ getprop ro.build.version.sdk))"
echo "ビルド種別  : $(sh_ getprop ro.build.type)"
echo "SoC         : $(sh_ getprop ro.board.platform)"
