# 001opened

再構築仕様書（specs）にもとづいて作り直した個人用アプリをまとめるリポジトリです。アプリごとにサブフォルダを分け、CI もアプリごとに `.github/workflows/<アプリ>.yml` で動かします。

| フォルダ | アプリ | 配布（デバッグAPK） |
|---|---|---|
| `android-camera/` | BlackCam（黒画面ビデオカメラ） | Release `android-camera-latest` |

## 共通の作り方
- Kotlin＋Android Gradle Plugin 8.13.0、Gradle 8.14.3、JDK 17、compileSdk/targetSdk 36。
- 各アプリの `app/debug.keystore`（パスワード `android` / alias `androiddebugkey`）で署名を固定し、上書きインストールできるようにする。
- GitHub Actions でテスト・lint・デバッグAPKを作り、`<アプリ>-latest` の Release に APK を置く。

## 容量を増やさない運用（新アプリ追加時のチェックリスト）
GitHub の容量は「リポジトリ本体（git）」「Actions のアーティファクト・キャッシュ」「Release の添付ファイル」に分かれます。どのアプリも次の形にそろえます。

- **CI は雛形から作る**: [`templates/android-app-ci.yml`](templates/android-app-ci.yml) を `.github/workflows/<アプリ>.yml` にコピーし、`__APP__` などを置き換える。雛形には以下の設定が入っています。
  - `push` と手動実行のみ、`paths` でそのアプリのフォルダが変わったときだけ動く。同じブランチの古い実行は自動キャンセル。
  - アーティファクトは失敗時のレポートだけ（3日で削除）。AAB は署名用 Secrets があるときだけ（7日で削除）。成功時の APK はアーティファクトに上げない。
  - Gradle キャッシュは `main` だけが書き込み、古いエントリは自動削除。
  - Release は `<アプリ>-latest` の 1 つだけで、APK 1 ファイルを毎回上書き。バージョンごとのタグや Release は作らない。
- **git に入れないもの**: `build/`・`.gradle/`・APK/AAB・本番用の鍵（`*.jks`）。ルートの `.gitignore` が全アプリ共通で弾きます（`app/debug.keystore` だけは許可）。
- **画像・音声などの素材**: 1 ファイル数百KB を超えるものは WebP/圧縮してから入れる。大きな学習モデルや動画はリポジトリに入れず、アプリ内ダウンロードにする。
- **一度入れた大きなファイルは消しても履歴に残る**ので、コミット前に `git status` で生成物が混ざっていないか確認する。
- リポジトリ設定 → Actions → General の「Artifact and log retention」を短く（例: 3日）しておくと、雛形を使わない古いワークフローの分も早く消えます。
