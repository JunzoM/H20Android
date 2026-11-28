#!/usr/bin/env bash
# Googleドライブの共有フォルダを H20 に登録する（1回だけ）
#   ./scripts/cloud_setup.sh "<フォルダのURL または ID>" "<APIキー>"
#   ./scripts/cloud_setup.sh --sync     → 今すぐ確認
#   ./scripts/cloud_setup.sh --status   → 最後の確認結果と、本体の cloud フォルダの中身
source "$(dirname "$0")/common.sh"
require_device
PKG=com.bestdelight.h20home

case "${1:-}" in
  --sync)
    sh_ am broadcast -a $PKG.SYNC -n $PKG/.ControlReceiver >/dev/null
    echo "確認を開始しました（ダウンロードがあると数分〜かかります）。進み具合: ./scripts/cloud_setup.sh --status"
    exit 0 ;;
  --status)
    echo "--- 最後の確認 ---"
    root_sh "cat /data/data/$PKG/shared_prefs/cloud.xml" 2>/dev/null | grep -o 'name="status">[^<]*' | sed 's/name="status">//'
    echo "--- 本体の cloud フォルダ ---"
    sh_ ls -l /sdcard/H20Videos/cloud 2>/dev/null
    sh_ df -h /sdcard | tail -1
    echo "--- 直近のログ ---"
    sh_ logcat -d -s H20Home | tail -15
    exit 0 ;;
esac

[ $# -ge 2 ] || { echo '使い方: ./scripts/cloud_setup.sh "<フォルダのURL または ID>" "<APIキー>"' >&2; exit 1; }
folder="$1"; key="$2"
# URL から ID を取り出す（.../folders/<ID>?usp=... の形）
case "$folder" in
  *folders/*) folder="${folder##*folders/}"; folder="${folder%%\?*}"; folder="${folder%%/*}" ;;
  *id=*) folder="${folder##*id=}"; folder="${folder%%&*}" ;;
esac
echo "フォルダID: $folder"

echo "Macから接続テスト…"
q="'${folder}'+in+parents"
res="$(curl -s "https://www.googleapis.com/drive/v3/files?q=${q}&fields=files(name,size)&supportsAllDrives=true&includeItemsFromAllDrives=true&key=${key}")"
if echo "$res" | grep -q '"files"'; then
  echo "OK。フォルダの中身:"; echo "$res" | grep -o '"name": *"[^"]*"' | sed 's/"name": *//'
else
  echo "接続できません。フォルダの共有設定（リンクを知っている全員）とAPIキー（Drive API 有効）を確認してください。"
  echo "$res" | head -20; exit 1
fi

sh_ am broadcast -a $PKG.CLOUD_CONFIG -n $PKG/.ControlReceiver --es folder "$folder" --es key "$key" >/dev/null
echo "H20 に登録しました。30秒ほどで最初の確認が始まり、以後30分ごとに確認します。"
echo "進み具合: ./scripts/cloud_setup.sh --status"
