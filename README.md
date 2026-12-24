# 001opened

再構築仕様書（specs）にもとづいて作り直した個人用アプリをまとめるリポジトリです。アプリごとにサブフォルダを分け、CI もアプリごとに `.github/workflows/<アプリ>.yml` で動かします。

| フォルダ | アプリ | 配布（デバッグAPK） |
|---|---|---|
| `android-camera/` | BlackCam（黒画面ビデオカメラ） | Release `android-camera-latest` |
| `audio-extractor/` | AudioExtractor（Windows 11 ポータブル音声分離ソフト） | Release `audio-extractor-latest` |

## 共通の作り方
- Kotlin＋Android Gradle Plugin 8.13.0、Gradle 8.14.3、JDK 17、compileSdk/targetSdk 36。
- 各アプリの `app/debug.keystore`（パスワード `android` / alias `androiddebugkey`）で署名を固定し、上書きインストールできるようにする。
- GitHub Actions でテスト・lint・デバッグAPKを作り、`<アプリ>-latest` の Release に APK を置く。
