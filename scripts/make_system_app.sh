#!/usr/bin/env bash
# H20ホームを「システムアプリ」にする（毎日の再起動を root/SuperSU なしで行うため）。1回だけ実行。
# userdebug ビルドの adb root / remount を使う。/system に約60KB書き込む。
source "$(dirname "$0")/common.sh"
require_device
PKG=com.bestdelight.h20home
target="$("${ADB[@]}" get-serialno | tr -d '\r')"

reconnect() {
  sleep 4
  case "$target" in *:*) adb connect "$target" >/dev/null 2>&1; sleep 1 ;; esac
  "${ADB[@]}" wait-for-device
}

echo "1/5 最新のアプリを入れる…"
"$(dirname "$0")/install_launcher.sh" >/dev/null || { echo "インストール失敗" >&2; exit 1; }
apk_path="$(sh_ pm path $PKG | sed 's/^package://' | head -1)"
[ -n "$apk_path" ] || { echo "アプリが見つかりません" >&2; exit 1; }
echo "   $apk_path"

echo "2/5 adb を root モードに…"
"${ADB[@]}" root; reconnect
sh_ id | grep -q 'uid=0' || { echo "adb root できませんでした（この端末では不可）" >&2; exit 1; }

echo "3/5 /system を書き込み可能に…"
out="$("${ADB[@]}" remount 2>&1)"; echo "   $out"
if ! echo "$out" | grep -qi "succeeded"; then
  sh_ mount -o rw,remount /system || { echo "/system を書き込み可能にできません" >&2; exit 1; }
fi

echo "4/5 /system/priv-app にコピー…"
free_kb="$(sh_ df /system | awk 'NR==2{print $4}')"
echo "   /system の空き: ${free_kb}KB"
sh_ "mkdir -p /system/priv-app/H20Home && cp '$apk_path' /system/priv-app/H20Home/H20Home.apk && chmod 755 /system/priv-app/H20Home && chmod 644 /system/priv-app/H20Home/H20Home.apk && sync" \
  || { echo "コピー失敗（空き不足の可能性）" >&2; exit 1; }
sh_ ls -l /system/priv-app/H20Home/

echo "5/5 再起動して反映…（1〜2分）"
"${ADB[@]}" reboot; sleep 40; reconnect
sleep 20
if sh_ dumpsys package $PKG | grep -q "android.permission.REBOOT: granted=true"; then
  echo "完了: 再起動の権限が付きました。テスト: ./scripts/install_launcher.sh --test-reboot"
else
  echo "まだ権限がありません。結果を Claude に送ってください:"
  sh_ dumpsys package $PKG | grep -iE "REBOOT|codePath|flags=" | head
fi
