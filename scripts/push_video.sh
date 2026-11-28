#!/usr/bin/env bash
# Mac の動画を、H20 に挿してある USBメモリへ Wi-Fi で送り、再生をやり直す
#   ./scripts/push_video.sh 動画1.mp4 [動画2.mp4 ...]
#   ./scripts/push_video.sh --replace 動画.mp4   → USB直下の古い動画を消してから送る（入れ替え）
#   ./scripts/push_video.sh --list               → USB直下の中身を表示
source "$(dirname "$0")/common.sh"
require_device

REPLACE=0; LIST=0; files=()
for a in "$@"; do
  case "$a" in --replace) REPLACE=1 ;; --list) LIST=1 ;; *) files+=("$a") ;; esac
done

# USBメモリの場所（/storage/XXXX-XXXX）を探す
vol="$(sh_ ls /storage | grep -vE '^(emulated|self|sdcard0)$' | head -1)"
if [ -z "$vol" ]; then echo "H20 に USBメモリが挿さっていません。" >&2; exit 1; fi
dst="/storage/$vol"
echo "USBメモリ: $dst"

if [ $LIST -eq 1 ]; then sh_ ls -l "$dst"; exit 0; fi
if [ ${#files[@]} -eq 0 ]; then echo "送る動画ファイルを指定してください。例: ./scripts/push_video.sh ~/Movies/ad.mp4" >&2; exit 1; fi
for f in "${files[@]}"; do [ -f "$f" ] || { echo "見つかりません: $f" >&2; exit 1; }; done

# 書き込みテスト（普通の権限で書けなければ root で /mnt/media_rw を使う）
USE_ROOT=0
if sh_ "touch $dst/.h20test 2>&1" | grep -qiE "denied|read-only|failed"; then
  USE_ROOT=1; echo "（root で書き込みます）"
else
  sh_ "rm -f $dst/.h20test"
fi

if [ $REPLACE -eq 1 ]; then
  echo "USB直下の古い動画を削除…"
  for ext in mp4 m4v mkv mov avi ts m2ts mpg mpeg wmv flv webm 3gp MP4 MOV MKV AVI; do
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
sh_ am broadcast -a com.bestdelight.h20home.PLAY -n com.bestdelight.h20home/.ControlReceiver >/dev/null
echo "完了。USB直下の中身:"
sh_ ls -l "$dst"
