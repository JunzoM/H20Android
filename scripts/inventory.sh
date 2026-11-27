#!/usr/bin/env bash
# 端末の中身（アプリ一覧・メモリ・常駐サービス）を logs/ に保存する。変更は一切しない。
source "$(dirname "$0")/common.sh"
require_device

out="$LOG_DIR/inventory_${SERIAL}_$(date +%Y%m%d_%H%M).txt"
{
  echo "=== 端末情報 ==="
  for p in ro.product.model ro.product.manufacturer ro.board.platform ro.hardware \
           ro.build.version.release ro.build.version.sdk ro.build.type ro.build.fingerprint; do
    echo "$p = $(sh_ getprop "$p")"
  done

  echo; echo "=== ホーム(ランチャー) ==="
  sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null \
    || sh_ dumpsys package r | grep -A3 'android.intent.category.HOME' | head -20

  echo; echo "=== 追加インストールアプリ (pm -3) ==="
  sh_ pm list packages -3 -f | sort

  echo; echo "=== システムアプリ (pm -s) ==="
  sh_ pm list packages -s -f | sort

  echo; echo "=== 無効化済み ==="
  sh_ pm list packages -d | sort

  echo; echo "=== メモリ ==="
  sh_ cat /proc/meminfo | head -5
  sh_ dumpsys meminfo | sed -n '/Total PSS by process/,/Total PSS by OOM/p' | head -50

  echo; echo "=== ストレージ ==="
  sh_ df -h /data /system 2>/dev/null || sh_ df
} > "$out" 2>&1

echo "保存しました: $out"
echo "→ このファイルを Claude に渡すと、無効化リスト(config/disable.txt)をこの端末用に作ります。"
