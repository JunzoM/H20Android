# H20 Android 端末 簡素化・高速化

目的: **ブラウザ / 動画・写真再生 / Files** だけ残し、他を無効化して軽くする。
方式: Mac から adb で操作（root化・ROM書き換えなし）。無効化は `pm disable-user` なので **いつでも元に戻せる**。

## 端末メモ
- モデル H20 / 表示 Android 10 / カーネル 3.10.104 / `userdebug` + `test-keys`
- ビルドID `NHG47K` は本来 Android 7.1 系のID。中身は 7.1 ベースの可能性大（コマンドは 7.1 でも動くものだけ使用）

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

## 元に戻す
- `./scripts/restore.sh` → `adb reboot`

## 設定ファイル
| ファイル | 内容 |
|---|---|
| `config/disable.txt` | 無効化するアプリ |
| `config/protect.txt` | 絶対に無効化しないもの（部分一致。ブラウザ・動画・Files・ランチャー等） |
| `config/compile.txt` | 事前コンパイルして起動を速くするアプリ |

## simplify.sh がやること
- 不要アプリ無効化（電話/SIM・時計・電卓・カレンダー・メール・カメラ・スクリーンセーバー・ライブ壁紙・印刷 など）
- アニメーションOFF（3種）
- スクリーンセーバーOFF
- キャッシュ整理
- 残すアプリを `speed` で事前コンパイル
