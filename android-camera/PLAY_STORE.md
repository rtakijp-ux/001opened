# Google Play 公開手順（BlackCam）

1. アップロード鍵を作る: `keytool -genkeypair -keystore blackcam-upload.jks -alias blackcam -keyalg RSA -keysize 2048 -validity 10000`
2. リポジトリの Secrets に `BLACKCAM_KEYSTORE_BASE64`（`base64 -w0 blackcam-upload.jks`）、`BLACKCAM_KEYSTORE_PASSWORD`、`BLACKCAM_KEY_ALIAS`、`BLACKCAM_KEY_PASSWORD` を登録すると、CI の `app-release.aab` が署名されます（Actions のアーティファクト `blackcam-build`）。
3. データセーフティ: 「データを収集しない」「共有しない」。
4. プライバシーポリシー URL: `PRIVACY.md` を公開した URL。
5. 前面サービス権限の申告: camera / microphone。用途は「ユーザーが開始した録画を、アプリを離れた後も保存し終えるため」。操作動画を添付。
6. 位置情報: 任意の焼き込み機能のみ（フォアグラウンドのみ、端末外へ送信しない）。
7. レーティング質問票に回答。
8. **審査上の注意**: 隠し撮り・スパイウェアと見なされないよう、ストア説明に「電池節約のため画面を黒くする記録用カメラ」と明記し、無断撮影をしない注意書きを入れる。赤い点と保存中通知は既定オンのままにする。
