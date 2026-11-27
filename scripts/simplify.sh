#!/usr/bin/env bash
# 不要アプリの無効化＋高速化設定。
#   ./scripts/simplify.sh           → 実行前に何をするか表示（ドライラン）
#   ./scripts/simplify.sh --apply   → 実際に適用
#   --google を追加するとGoogleサービス一式も無効化（config/disable_google.txt）
# 無効化は pm disable-user（削除ではない）。restore.sh でいつでも戻せます。
source "$(dirname "$0")/common.sh"
require_device

APPLY=0; GOOGLE=0
for a in "$@"; do
  case "$a" in --apply) APPLY=1 ;; --google) GOOGLE=1 ;; esac
done
LISTS="$ROOT_DIR/config/disable.txt"
[ $GOOGLE -eq 1 ] && LISTS="$LISTS $ROOT_DIR/config/disable_google.txt"
run() { if [ $APPLY -eq 1 ]; then sh_ "$@"; else echo "  (dry) adb shell $*"; fi; }

disabled_log="$LOG_DIR/disabled_${SERIAL}.txt"
touch "$disabled_log"

echo "== 1. 不要アプリの無効化 =="
for pkg in $(for f in $LISTS; do read_list "$f"; done); do
  if is_protected "$pkg"; then echo "  SKIP(保護) $pkg"; continue; fi
  if ! is_installed "$pkg"; then continue; fi
  echo "  無効化 $pkg"
  if [ $APPLY -eq 1 ]; then
    if sh_ pm disable-user --user 0 "$pkg" | grep -qi 'disabled'; then
      grep -qx "$pkg" "$disabled_log" || echo "$pkg" >> "$disabled_log"
    else
      echo "    → 失敗（そのまま続行）"
    fi
  fi
done

echo "== 2. アニメーションOFF（体感速度アップ） =="
run settings put global window_animation_scale 0
run settings put global transition_animation_scale 0
run settings put global animator_duration_scale 0

echo "== 3. スクリーンセーバー/自動更新系をOFF =="
run settings put secure screensaver_enabled 0
run settings put secure screensaver_activate_on_sleep 0
run settings put secure screensaver_activate_on_dock 0
run settings put global package_verifier_enable 0

echo "== 4. キャッシュ整理 =="
run pm trim-caches 999G

echo "== 5. 残すアプリを事前コンパイル（起動高速化） =="
for pkg in $(read_list "$ROOT_DIR/config/compile.txt"); do
  is_installed "$pkg" || continue
  echo "  compile $pkg"
  run cmd package compile -m speed -f "$pkg"
done

if [ $APPLY -eq 1 ]; then
  echo; echo "完了。再起動して反映: adb reboot"
  echo "無効化した一覧: $disabled_log （restore.sh で元に戻せます）"
else
  echo; echo "ドライランでした。問題なければ同じオプションに --apply を付けて実行"
fi
