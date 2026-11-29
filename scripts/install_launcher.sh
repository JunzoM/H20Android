#!/usr/bin/env bash
# 自作ホーム「H20 ホーム」を入れて、標準のホームに設定する
#   ./scripts/install_launcher.sh            → GitHubの最新ビルドをダウンロードして入れる
#   ./scripts/install_launcher.sh path.apk   → 手元のAPKを入れる
source "$(dirname "$0")/common.sh"
require_device

PKG=com.bestdelight.h20home
HOME_ACT="$PKG/.HomeActivity"
if [ "${1:-}" = "--test-reboot" ]; then
  echo "今すぐ再起動テストをします。H20 に SuperSU の許可画面が出たら「許可（常に）」を選んでください。"
  sh_ am broadcast -a com.bestdelight.h20home.TEST_REBOOT -n "$PKG/.DailyReboot"
  exit 0
fi
apk="${1:-}"
if [ -z "$apk" ]; then
  apk="$LOG_DIR/H20Home.apk"
  echo "最新ビルドをダウンロード中…"
  curl -fL -o "$apk" https://github.com/JunzoM/H20Android/releases/download/launcher-latest/H20Home.apk || {
    echo "ダウンロード失敗。GitHub の Releases に launcher-latest があるか確認してください。" >&2; exit 1; }
fi

echo "インストール中…"
out="$("${ADB[@]}" install -r "$apk" 2>&1)"; echo "$out"
if echo "$out" | grep -qE "UPDATE_INCOMPATIBLE|signatures do not match|INCONSISTENT_CERTIFICATES"; then
  echo "署名が違うため、古いアプリを削除して入れ直します（クラウド設定は再登録が必要）…"
  "${ADB[@]}" uninstall "$PKG"
  out="$("${ADB[@]}" install "$apk" 2>&1)"; echo "$out"
fi
if ! echo "$out" | grep -q "Success"; then
  echo "インストールに失敗しました。上のメッセージを確認してください。" >&2; exit 1
fi
echo "入ったバージョン: $(sh_ dumpsys package $PKG | grep -m1 versionName | tr -d ' ')"

echo "標準のホームに設定…"
if ! sh_ cmd package set-home-activity "$HOME_ACT" | grep -qi success; then
  sh_ pm set-home-activity "$HOME_ACT" || true
fi
sh_ input keyevent KEYCODE_HOME
echo "完了。H20 の画面が新しいホームになっていればOK。"
echo
echo "毎日4時の自動再起動を確認するには: ./scripts/install_launcher.sh --test-reboot"
echo "元のホームに戻す: adb shell cmd package set-home-activity com.hx.mboxlauncher/.Launcher"
