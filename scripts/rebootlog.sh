#!/usr/bin/env bash
# 毎日4時の再起動の記録を表示
source "$(dirname "$0")/common.sh"
require_device
echo "起動からの時間: $(sh_ uptime)"
echo "--- 記録（最新20件・下が新しい） ---"
sh_ cat /sdcard/H20Videos/h20home-log.txt 2>/dev/null | tail -20
