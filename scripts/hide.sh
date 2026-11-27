#!/usr/bin/env bash
# 無効化しても勝手に起動してくる常駐アプリを「非表示(pm hide)」にして完全に止める。
# 非表示 = システムから見て未インストール扱い。削除ではないので restore.sh で戻せる。
#   ./scripts/hide.sh           → 無効化済みなのに動いているアプリを表示（ドライラン）
#   ./scripts/hide.sh --apply   → それらを非表示にする（root使用）
source "$(dirname "$0")/common.sh"
require_device

APPLY=0; [ "${1:-}" = "--apply" ] && APPLY=1
hidden_log="$LOG_DIR/hidden_${SERIAL}.txt"; touch "$hidden_log"

running="$(sh_ ps | awk '{print $NF}' | sed 's/:.*//' | sort -u)"
targets=""
for pkg in $(sh_ pm list packages -d | sed 's/^package://'); do
  is_protected "$pkg" && continue
  echo "$running" | grep -qx "$pkg" && targets="$targets $pkg"
done

if [ -z "$targets" ]; then echo "無効化済みで動いているアプリはありません。"; exit 0; fi
echo "無効化済みなのに動いているアプリ:"; for p in $targets; do echo "  $p"; done
if [ $APPLY -eq 0 ]; then echo; echo "非表示にするには: ./scripts/hide.sh --apply"; exit 0; fi

for p in $targets; do
  if root_sh pm hide "$p" | grep -qi 'hidden state: true'; then
    echo "  非表示 $p"; grep -qx "$p" "$hidden_log" || echo "$p" >> "$hidden_log"
  else echo "  失敗 $p"; fi
done
echo; echo "完了。再起動して確認: adb reboot → ./scripts/hide.sh（何も出なければOK）"
