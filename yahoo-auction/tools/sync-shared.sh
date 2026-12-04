#!/bin/sh
# shared/ の共通コアとルールを Chrome 拡張フォルダへコピーする（拡張は外のフォルダを読めないため）。
cd "$(dirname "$0")/.." && cp shared/yano-core.js shared/yano-rules.json chrome-extension/ && echo synced
