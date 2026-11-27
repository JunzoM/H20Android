#!/usr/bin/env bash
# simplify.sh / hide.sh で止めたアプリと設定を元に戻す
# （ログに頼らず、config のリストに載っているものを全部戻す）
source "$(dirname "$0")/common.sh"
require_device

all="$(for f in "$ROOT_DIR"/config/disable*.txt; do read_list "$f"; done; cat "$LOG_DIR"/hidden_*.txt "$LOG_DIR"/disabled_*.txt 2>/dev/null)"
all="$(echo "$all" | grep -v '^$' | sort -u)"

for pkg in $all; do
  if ! sh_ pm list packages "$pkg" | grep -qx "package:$pkg"; then
    # 非表示だと一覧に出ない → unhide を試す
    if root_sh pm unhide "$pkg" 2>/dev/null | grep -qi 'hidden state: false'; then echo "再表示 $pkg"; fi
  fi
  if sh_ pm list packages -d | grep -qx "package:$pkg"; then
    echo "有効化 $pkg"; sh_ pm enable "$pkg" >/dev/null
  fi
done
for f in "$LOG_DIR"/hidden_*.txt "$LOG_DIR"/disabled_*.txt; do
  [ -e "$f" ] && mv "$f" "$f.restored_$(date +%Y%m%d_%H%M)"
done

sh_ settings put global window_animation_scale 1
sh_ settings put global transition_animation_scale 1
sh_ settings put global animator_duration_scale 1
echo "元に戻しました。再起動: adb reboot"
