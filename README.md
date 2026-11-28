# H20 Android 端末 簡素化・高速化

目的: **ブラウザ / 動画・写真再生 / Files** だけ残し、他を無効化して軽くする。
方式: Mac から adb で操作（root化・ROM書き換えなし）。無効化は `pm disable-user` なので **いつでも元に戻せる**。

## 端末メモ
- モデル H20 / 表示 Android 10 / カーネル 3.10.104 / `userdebug` + `test-keys`
- 実体は Android 7.1.2（SDK 25）/ SoC rk322x / RAM 1GB（表示の「10」は偽装）

## 1. 準備（Mac・初回のみ）
- `brew install android-platform-tools`
- このリポジトリを clone して `chmod +x scripts/*.sh`

## 2. H20 側で adb を有効化
- 設定 → 端末情報 → 「ビルド」を **7回** 押す → 開発者向けオプションが出る
- 開発者向けオプション → **USBデバッグ ON**（「ネットワークADB / ADB over network」があれば それも ON）
- IPアドレスは 設定 → 端末情報 → ステータス で確認

## 3. 接続
- USB: `./scripts/connect.sh` → H20 に「USBデバッグを許可」が出たら許可
- Wi-Fi: `./scripts/connect.sh 192.168.x.x`
- 「接続OK」と端末情報が出ればOK

## 4. 実行
1. `./scripts/inventory.sh` — 中身を `logs/` に保存（変更なし）→ **ファイルをClaudeに渡す**と `config/disable.txt` を端末専用に調整
2. `./scripts/simplify.sh` — ドライラン（何をするか表示だけ）
3. `./scripts/simplify.sh --apply` — 適用
4. `adb reboot`

## 無効化しても勝手に起動するアプリを止める
- 工場テスト系アプリは「常駐」設定のため、無効化しても起動時に立ち上がることがある
- `./scripts/hide.sh` で確認 → `./scripts/hide.sh --apply` → `adb reboot`
- root権限で `pm hide`（未インストール扱い）にする。削除ではない

## 元に戻す
- `./scripts/restore.sh` → `adb reboot`（無効化・非表示の両方を戻す）

## 設定ファイル
| ファイル | 内容 |
|---|---|
| `config/disable.txt` | 無効化するアプリ |
| `config/protect.txt` | 絶対に無効化しないもの（部分一致。ブラウザ・動画・Files・ランチャー等） |
| `config/compile.txt` | 事前コンパイルして起動を速くするアプリ |

## Googleサービスも止める（任意・効果大）
- `./scripts/simplify.sh --google` → `--google --apply`
- gms（約115MB）が止まる。Playストア・Chromeログイン不可、閲覧は可

## simplify.sh がやること
- 不要アプリ無効化（電話/SIM・時計・電卓・カレンダー・メール・カメラ・スクリーンセーバー・ライブ壁紙・印刷 など）
- アニメーションOFF（3種）
- スクリーンセーバーOFF
- キャッシュ整理
- 残すアプリを `speed` で事前コンパイル

## 自作ホーム「H20 ホーム」（launcher/）
- **USBメモリを挿すと、中の動画をファイル名順に全画面でリピート再生**。抜くとホームに戻る
- USBを挿したまま電源を入れた時も自動再生
- 再生中のリモコン: ◀▶ 前/次の動画、決定 一時停止、戻る ホームへ（挿し直すまで自動再生しない）
- 「動画・写真」: USBの動画・写真を一覧表示（MediaCenterの代わり）。動画は選んだ所から全部リピート、写真は◀▶で送る
- ホーム: ブラウザ / 動画・写真 / ファイル / 設定。USBに動画があれば「USBの動画を再生」ボタンが出る
- 対応形式: mp4 m4v mkv mov avi ts m2ts mpg wmv flv webm 3gp（USB直下〜3階層まで）
- **24時間運用向け**: 毎日4:00に自動再起動（root）／再生が10秒止まったら自動で開き直し／動画1本ならそのままループ（最も安定）
- 再起動テスト: `./scripts/install_launcher.sh --test-reboot`（初回は SuperSU の許可が必要）
- メモリ記録: `./scripts/memlog.sh`（10分ごとにCSV。1〜2日回して増え続けないか確認）
- 動画のおすすめ形式: H.264 / 1080p / 30fps / 8Mbps以下。複数本は1本につなげるとより安定
- 動画の入れ替え: `./scripts/push_video.sh 動画.mp4`（本体に追加）／`--replace`（本体の動画を入れ替え）／`--usb`（USBへ）／`--list`／`--delete 名前`。送信後に自動で再生し直す
- 再生の優先: USBに動画があればUSB → 無ければ本体（/sdcard/H20Videos）。USBを抜くと本体の動画に切り替わる
- 毎朝の再起動後は必ず自動再生に戻る
- ビルド: `launcher/` を push すると GitHub Actions が APK を作り、Releases の `launcher-latest` に置く
- 入れる: `./scripts/install_launcher.sh`
- 元のホームに戻す: `adb shell cmd package set-home-activity com.hx.mboxlauncher/.Launcher`
