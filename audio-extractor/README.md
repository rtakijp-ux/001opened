# AudioExtractor（音声分離ソフト）

Windows 11 向けの **インストール不要・管理者権限不要（ポータブル）** な音声分離・変換ソフトです。  
MP4 などの動画ファイルから音声データだけを抽出し、任意のコーデック・ビットレート・サンプルレート・チャンネルで保存できます。

## 配布（ポータブル ZIP）

GitHub Actions が `windows-latest` で自動ビルドし、Release `audio-extractor-latest` に `AudioExtractor-win-x64-portable.zip` を公開します。  
ZIP には `.NET 8` 自己完結型の `AudioExtractor.exe` と `ffmpeg.exe` / `ffprobe.exe` が同梱されているため、**展開するだけで即利用できます**。

## 主な機能

- **ドラッグ＆ドロップ / 複数ファイル一括処理**（フォルダごと追加も可能）
- **対応入力**: MP4, MKV, MOV, AVI, WMV, FLV, WebM, TS, M2TS, MPG, 3GP などの動画、および各種音声ファイル
- **出力コーデック**:
  - 無劣化コピー (`copy`) — 再エンコードなし・超高速・元コーデックに応じた拡張子を自動判定
  - MP3 (`libmp3lame`)
  - AAC (`.m4a`)
  - FLAC（可逆圧縮）
  - WAV (PCM 16-bit / 24-bit 非圧縮)
  - Opus (`.opus`)
  - OGG Vorbis (`.ogg`)
  - ALAC (Apple Lossless / `.m4a`)
  - AC-3 (`.ac3`)
  - WMA v2 (`.wma`)
- **ビットレート**: 64k〜320k の選択、または任意値の直接入力（例: `144`, `224k`）
- **サンプルレート**: 元と同じ / 48000 / 44100 / 96000 / 32000 / 22050 Hz
- **チャンネル**: 元と同じ / ステレオ (2ch) / モノラル (1ch)
- **複数音声トラック対応**: `ffprobe` でトラック一覧を取得し、抽出するトラックを選択可能
- **その他**: メタデータ保持、音量ノーマライズ (`loudnorm`)、連番リネーム/上書き/スキップ、サフィックス指定、追加 FFmpeg 引数、詳細ログ表示、キャンセル処理

## 権限・ポータブル設計

- `app.manifest` で `requestedExecutionLevel level="asInvoker"` を指定（UAC 管理者権限プロンプト不要）
- レジストリ・`AppData`・`Program Files` を一切使用しない
- 設定は実行ファイルと同じフォルダの `settings.json` に保存（読み取り専用フォルダでは黙ってスキップ）
- `ffmpeg.exe` / `ffprobe.exe` は実行ファイルと同じフォルダ（または `ffmpeg/`・`tools/`・`bin/` サブフォルダ）から自動検出（システム `PATH` の変更なし）

## 構成

- `AudioExtractor/` — WPF アプリ本体（`net8.0-windows`）
- `AudioExtractor.Tests/` — `FfmpegCommandBuilder` 等の単体テスト（`net8.0` クロスプラットフォーム）
- `portable-readme.txt` — 配布 ZIP に同梱する簡易説明書

## ローカルテスト / ビルド

```bash
# 単体テスト（Linux / Windows 共通）
dotnet test audio-extractor/AudioExtractor.Tests/AudioExtractor.Tests.csproj

# Windows 向け自己完結型シングルファイル発行
dotnet publish audio-extractor/AudioExtractor/AudioExtractor.csproj `
  -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -o dist/AudioExtractor
```
