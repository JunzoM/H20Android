#!/usr/bin/env bash
# 共通処理（macOS標準のbash 3.2でも動くように書いています）
set -u

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT_DIR/logs"
mkdir -p "$LOG_DIR"

if ! command -v adb >/dev/null 2>&1; then
  echo "adb が見つかりません。先に: brew install android-platform-tools" >&2
  exit 1
fi

# 複数台つながっている時は ADB_SERIAL=xxxx ./scripts/... で指定
if [ -n "${ADB_SERIAL:-}" ]; then
  ADB=(adb -s "$ADB_SERIAL")
else
  ADB=(adb)
fi

sh_() { "${ADB[@]}" shell "$@" | tr -d '\r'; }

require_device() {
  local state
  state="$("${ADB[@]}" get-state 2>/dev/null || true)"
  if [ "$state" != "device" ]; then
    echo "H20 に接続できていません（状態: ${state:-なし}）。README の接続手順を確認してください。" >&2
    "${ADB[@]}" devices -l >&2
    exit 1
  fi
  SERIAL="$("${ADB[@]}" get-serialno | tr -d '\r' | tr ':/' '__')"
}

# コメント(#)と空行を除いてパッケージ名だけ返す
read_list() { sed -e 's/#.*//' -e 's/[[:space:]]//g' "$1" | grep -v '^$' || true; }

is_installed() { sh_ pm list packages "$1" | grep -qx "package:$1"; }

# 保護リストの部分一致で守る（ランチャー・設定・ブラウザ等）
is_protected() {
  local pkg="$1" pat
  for pat in $(read_list "$ROOT_DIR/config/protect.txt"); do
    case "$pkg" in *"$pat"*) return 0 ;; esac
  done
  return 1
}
