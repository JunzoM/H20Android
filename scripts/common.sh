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
  # IPはDHCPで変わるので、ログの名前は有線/無線のMACアドレスで固定
  local mac
  mac="$(sh_ cat /sys/class/net/eth0/address 2>/dev/null)"
  [ -n "$mac" ] || mac="$(sh_ cat /sys/class/net/wlan0/address 2>/dev/null)"
  if [ -n "$mac" ]; then SERIAL="H20_$(echo "$mac" | tr -d ':')"
  else SERIAL="$("${ADB[@]}" get-serialno | tr -d '\r' | tr ':/' '__')"; fi
}

# root権限でコマンド実行（SuperSU の su → だめなら adb root）
root_sh() {
  if [ -z "${ROOT_MODE:-}" ]; then
    if sh_ su -c id 2>/dev/null | grep -q 'uid=0'; then ROOT_MODE=su
    else
      local target; target="$("${ADB[@]}" get-serialno | tr -d '\r')"
      "${ADB[@]}" root >/dev/null 2>&1; sleep 3
      case "$target" in *:*) adb connect "$target" >/dev/null; sleep 1 ;; esac
      "${ADB[@]}" wait-for-device
      if sh_ id | grep -q 'uid=0'; then ROOT_MODE=adbroot
      else echo "root権限が取れませんでした" >&2; return 1; fi
    fi
  fi
  if [ "$ROOT_MODE" = su ]; then sh_ "su -c '$*'"; else sh_ "$@"; fi
}

# コメント(#)と空行を除いてパッケージ名だけ返す
read_list() { sed -e 's/#.*//' -e 's/[[:space:]]//g' "$1" | grep -v '^$' || true; }

is_installed() { sh_ pm list packages "$1" | grep -qx "package:$1"; }

# 保護リスト（完全一致）に載っていれば守る
is_protected() { read_list "$ROOT_DIR/config/protect.txt" | grep -qx "$1"; }
