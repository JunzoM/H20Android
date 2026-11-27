#!/usr/bin/env bash
# 長時間再生中のメモリを記録する（Ctrl+C で終了）
#   ./scripts/memlog.sh        → 10分ごと
#   ./scripts/memlog.sh 60     → 60秒ごと
source "$(dirname "$0")/common.sh"
require_device
interval="${1:-600}"
out="$LOG_DIR/memlog_${SERIAL}_$(date +%Y%m%d_%H%M).csv"
echo "time,uptime_min,mem_avail_mb,app_pss_mb,mediaserver_pss_mb,cpu_temp_c" | tee "$out"
while true; do
  avail=$(sh_ cat /proc/meminfo | awk '/MemAvailable/{print int($2/1024)}')
  [ -n "$avail" ] || avail=$(sh_ cat /proc/meminfo | awk '/MemFree|^Cached/{s+=$2} END{print int(s/1024)}')
  app=$(sh_ dumpsys meminfo com.bestdelight.h20home | awk '/TOTAL/{print int($2/1024); exit}')
  ms=$(sh_ dumpsys meminfo mediaserver | awk '/TOTAL/{print int($2/1024); exit}')
  t=$(sh_ cat /sys/class/thermal/thermal_zone0/temp 2>/dev/null); [ -n "$t" ] && t=$((t/1000))
  up=$(sh_ cat /proc/uptime | awk '{print int($1/60)}')
  echo "$(date +%H:%M),$up,$avail,${app:-},${ms:-},${t:-}" | tee -a "$out"
  sleep "$interval"
done
