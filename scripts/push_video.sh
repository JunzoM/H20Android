#!/usr/bin/env bash
# Mac の動画を H20 に送り、再生をやり直す（Wi-Fi / VPN どちらでも同じ）
#   ./scripts/push_video.sh 動画.mp4 [...]           → 本体（/sdcard/H20Videos）に追加
#   ./scripts/push_video.sh --replace 動画.mp4       → 本体の動画を全部消してから送る（入れ替え）
#   ./scripts/push_video.sh --usb 動画.mp4           → 挿してあるUSBメモリに送る
#   ./scripts/push_video.sh --list                   → 送り先の中身を表示
#   ./scripts/push_video.sh --delete ファイル名      → 本体の動画を1つ消す
# 再生の優先: USBに動画があればUSB、無ければ本体の動画
source "$(dirname "$0")/common.sh"
require_device

REPLACE=0; LIST=0; USB=0; DEL=""; files=()
while [ $# -gt 0 ]; do
  case "$1" in
    --replace) REPLACE=1 ;; --list) LIST=1 ;; --usb) USB=1 ;;
    --delete) shift; DEL="${1:-}" ;;
    *) files+=("$1") ;;
  esac
  shift
done

USE_ROOT=0
if [ $USB -eq 1 ]; then
  vol="$(sh_ ls /storage | grep -vE '^(emulated|self|sdcard0)$' | head -1)"
  [ -n "$vol" ] || { echo "H20 に USBメモリが挿さっていません。" >&2; exit 1; }
  dst="/storage/$vol"
  if sh_ "touch $dst/.h20test 2>&1" | grep -qiE "denied|read-only|failed"; then USE_ROOT=1; else sh_ "rm -f $dst/.h20test"; fi
else
  dst="/sdcard/H20Videos"
  sh_ "mkdir -p $dst"
fi
echo "送り先: $dst"

play_again() {
  sh_ am broadcast -a com.bestdelight.h20home.PLAY -n com.bestdelight.h20home/.ControlReceiver >/dev/null
}

if [ $LIST -eq 1 ]; then sh_ ls -l "$dst"; sh_ df -h /sdcard | tail -1; exit 0; fi

if [ -n "$DEL" ]; then
  sh_ "rm -f '$dst/$DEL'" && echo "削除: $DEL"; play_again; sh_ ls -l "$dst"; exit 0
fi

[ ${#files[@]} -gt 0 ] || { echo "送る動画を指定してください。例: ./scripts/push_video.sh ~/Movies/ad.mp4" >&2; exit 1; }
for f in "${files[@]}"; do [ -f "$f" ] || { echo "見つかりません: $f" >&2; exit 1; }; done

if [ $REPLACE -eq 1 ]; then
  echo "古い動画を削除…"
  for ext in mp4 m4v mkv mov avi ts m2ts mpg mpeg wmv flv webm 3gp MP4 MOV MKV AVI M4V; do
    if [ $USE_ROOT -eq 1 ]; then root_sh "rm -f /mnt/media_rw/$vol/*.$ext"; else sh_ "rm -f $dst/*.$ext"; fi
  done
fi

for f in "${files[@]}"; do
  name="$(basename "$f")"
  echo "送信中: ${name}（$(du -h "$f" | cut -f1)）"
  if [ $USE_ROOT -eq 0 ]; then
    "${ADB[@]}" push "$f" "$dst/$name" || exit 1
  else
    "${ADB[@]}" push "$f" "/data/local/tmp/$name" || exit 1
    root_sh "cp '/data/local/tmp/$name' '/mnt/media_rw/$vol/$name' && rm '/data/local/tmp/$name'"
  fi
done
sh_ sync

echo "再生をやり直します…"
play_again
echo "完了。送り先の中身:"
sh_ ls -l "$dst"
