# Markdownノート（md-note）

マークダウン（.md）ファイルを、整った見た目のまま読み書きできる Android アプリです。
仕様: プロジェクトファイル `specs/md-note/Markdownノート_再構築仕様書.md`（v1.2 の再構築＋改善提案 P0〜P9 をすべて反映）。

## できること

| 機能 | 内容 |
|---|---|
| 閲覧モード | 整形表示のまま、タップした段落をその場で編集（記号は隠れる／編集中だけ薄く表示） |
| 構文モード | 記号をそのまま表示・色分けして文書全体を編集 |
| 保存 | 「保存」でだけ元ファイルを上書き。自動保存は同じフォルダの `<名前>_自動保存.md` へ |
| 書き出し・共有 | PDF（直接保存／印刷画面）・Word・Googleドキュメント・HTML・テキスト・マークダウン |
| 表示の設定 | おまかせ設定＋文字の大きさ。「細かく調整する」で本文・コード・構文・見出しH1〜H6・フォント取り込み |

## 改善提案の反映

| # | 内容 | 場所 |
|---|---|---|
| P0 / 8章 | 初回の1問（メモ／構文）、書式ボタンはよく使う5つ＋「…」（使用回数で自動並べ替え）、設定はかんたん→「細かく調整する」、自動保存の説明文、書き出しは「相手に送る（PDF/Word）」と「形式を選ぶ」 | `ui/HomeScreen.kt` `ui/Toolbar.kt` `ui/SettingsScreen.kt` `ui/ExportDialog.kt` |
| P1 | 検索・置換（両モード、前へ／次へ、大文字小文字、正規表現、$1 置換、すべて置換） | `md/Support.kt` `Search`、`ui/EditorScreen.kt` |
| P2 | 画像のプレビュー（相対パス・content・data・URL※設定でオン）と、写真を `images/` にコピーして挿入 | `ui/Rich.kt` `Images`、`data/Store.kt` |
| P3 | 文字コード自動判定（UTF-8 / Shift_JIS / EUC-JP）、保存は元の文字コード・BOM・改行のまま（設定でオフ可） | `md/Support.kt` `TextCodec` |
| P4 | 表をマス目で編集（行・列の追加削除、列揃え）（設定でオフ可） | `ui/TableEditor.kt`、`md/Support.kt` `Table` |
| P5 | 見出し一覧をドロワーにし、今いる見出しをハイライト | `ui/EditorScreen.kt` |
| P6 | PDF を印刷画面なしで直接ファイルに保存（A4、表・画像・改ページ対応） | `data/Exporter.kt` `PdfExport` |
| P7 | ホームでピン留め、許可フォルダ内の .md 一覧（設定でオフ可） | `ui/HomeScreen.kt` |
| P8 | 手動保存後に自動保存コピーを消す設定（既定オフ） | `MainViewModel.save` |
| P9 | `$…$` / `$$…$$` の数式（KaTeX）と mermaid 図をオフライン表示 | `ui/Rich.kt`、`app/build.gradle.kts` |

KaTeX 0.19.1 と mermaid 12.3.0 はビルド時に npm レジストリから取得してアセットに入れます（リポジトリには入れません）。

## ビルド

```sh
cd md-note
./gradlew testDebugUnitTest lintDebug assembleDebug
```

CI は `.github/workflows/md-note.yml`。成功すると Release `md-note-latest` の `MdNote-debug.apk` を上書きします（Actions アーティファクトは失敗時のレポートだけ）。

## 注意

- 署名鍵 `app/debug.keystore` は今回新しく作ったものです。以前の Markdownノート（code003 版）を入れている場合は、一度アンインストールしてから入れてください。
- 4MB を超えるファイルは開けません。
