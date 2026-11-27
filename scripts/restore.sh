#!/usr/bin/env bash
# simplify.sh で無効化したアプリと設定を元に戻す
source "$(dirname "$0")/common.sh"
require_device

disabled_log="$LOG_DIR/disabled_${SERIAL}.txt"
if [ -s "$disabled_log" ]; then
  while read -r pkg; do
    [ -n "$pkg" ] || continue
    echo "有効化 $pkg"; sh_ pm enable "$pkg" >/dev/null
  done < "$disabled_log"
  mv "$disabled_log" "$disabled_log.restored_$(date +%Y%m%d_%H%M)"
else
  echo "無効化記録がありません: $disabled_log"
fi

sh_ settings put global window_animation_scale 1
sh_ settings put global transition_animation_scale 1
sh_ settings put global animator_duration_scale 1
echo "アニメーション設定を標準(1x)に戻しました。再起動: adb reboot"
