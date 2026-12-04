# BlackCam（黒画面ビデオカメラ）

起動するとすぐに録画を始め、画面を真っ黒（明るさ最低）にして電池を節約する録画専用カメラです。
再構築仕様書（`specs/blackcam/BlackCam_再構築仕様書.md`）にもとづく作り直しで、9章の改善提案 P0〜P9 をすべて取り込んでいます。

## インストール
スマホで Releases の [`android-camera-latest`](../../releases/tag/android-camera-latest) から `BlackCam-debug.apk` をダウンロードしてインストールします。
デバッグ鍵（`app/debug.keystore`、パスワード `android` / alias `androiddebugkey`）を固定しているので、新しいビルドを上書きインストールできます。

## 使い方（かんたん）
1. 初回だけ権限を許可し、「画面は黒いままですが録画しています」の案内で OK を押すと録画が始まります。
2. 止めるときはホームに戻るだけ（戻るボタン・画面オフでも止まります）。保存は通知を出しながら最後まで行います。
3. 画面をタップすると設定パネル。録画開始／停止、残り時間、画質3択、音声、保存先、カメラ3択（メイン／超広角／望遠）、録画一覧。
4. 細かい設定は「詳しい設定」を開いたときだけ表示されます（開いた状態は記憶）。

## 改善提案の実装（P0〜P9）
| # | 内容 | 実装 |
|---|---|---|
| P0 | かんたん表示と詳しい設定の分離 | 初回案内カード、パネルは画質3択・音声・保存先・カメラ3択が既定、「詳しい設定」に解像度/fps/コーデック/ビットレート等。カメラ画面は「おすすめ」の一言を先に、性能表と試し撮りの数値は折りたたみ |
| P1 | デバッグ鍵の固定 | `app/debug.keystore` を debug の signingConfig で使用 |
| P2 | 発熱・電池・容量の保護 | 熱状態 SEVERE 以上・電池5%未満（充電中を除く）・空き500MB未満で自動停止・保存し、理由を表示（次回起動時も） |
| P3 | ループ録画（オプション） | 「詳しい設定」で上限容量を選ぶと、超えた分を古い順に削除。録画一覧の長押しで「ロック」した動画は残す |
| P4 | 分割間隔（オプション） | 約3.9GBごとの分割に加えて N 分ごとに分割（同じ入力 Surface のまま MediaRecorder を切り替え） |
| P5 | クイック設定タイル・ウィジェット | タイル「BlackCam 録画」とホーム画面ウィジェット。タップで起動して即録画 |
| P6 | 録画一覧 | DCIM/Movies/選んだフォルダの BlackCam 動画を一覧・サムネイル・再生・共有・削除 |
| P7 | 日時・位置の焼き込み（オプション） | OpenGL ES でカメラ映像に日時（任意で速度・緯度経度）を合成して録画 |
| P8 | 設定の即時反映 | 「今すぐ反映」で保存→停止→新しい設定で開始 |
| P9 | 音量キーで開始・停止 | 黒画面のまま音量キーで切り替え（振動で合図、設定でオフ可） |

## ビルド
```
cd android-camera
./gradlew testDebugUnitTest lintDebug assembleDebug
```
Android SDK 36・JDK 17。CI（`.github/workflows/android-camera.yml`）がテスト・lint・デバッグAPKを作り（署名用 Secrets があるときだけ `bundleRelease` も）、
デバッグAPKを Release `android-camera-latest` に置きます。リリース署名は Secrets
`BLACKCAM_KEYSTORE_BASE64` / `BLACKCAM_KEYSTORE_PASSWORD` / `BLACKCAM_KEY_ALIAS` / `BLACKCAM_KEY_PASSWORD` があるときだけ使います。

## 構成
- `domain/` Android に依存しない計算（ビットレート、容量、向き、35mm換算、ズーム、保護判定、ループ削除、分割、焼き込み文字）。JVM 単体テストあり。
- `recording/` `VideoRecorder`（Camera2＋MediaRecorder、永続入力 Surface）、`GlOverlay`（P7）、`RecordingService`（前面サービス、P2/P3）。
- `system/` カメラ一覧と性能、MediaStore/SAF への保存と救済、タイル、ウィジェット。
- `ui/` カメラとズーム画面（試し撮り）、録画一覧。`MainActivity` が黒画面と設定パネル。

Play 公開の手順は [PLAY_STORE.md](PLAY_STORE.md)、プライバシーポリシーは [PRIVACY.md](PRIVACY.md)。

## GitHub の容量を増やさない工夫
- APK は Release `android-camera-latest` の1ファイルを毎回上書き（古いビルドは残らない）。
- Actions のアーティファクトは、失敗時のレポート（3日で削除）と、署名用 Secrets があるときの AAB（7日で削除）だけ。
- Gradle キャッシュは main ブランチだけが書き込み、古いものは自動で削除。
- CI は push 時だけ実行（PR で二重に走らせない）。ビルド成果物はリポジトリに含めない（`.gitignore`）。
