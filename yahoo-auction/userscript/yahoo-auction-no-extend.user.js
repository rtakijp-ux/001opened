// ==UserScript==
// @name         ヤフオク 自動延長なし抽出
// @namespace    https://github.com/rtakijp-ux/001opened
// @version      1.0.0
// @description  検索結果から自動延長が「なし」の商品だけを一覧表示（Chrome 拡張と同じ中身を読み込む）
// @match        https://auctions.yahoo.co.jp/search/search*
// @match        https://auctions.yahoo.co.jp/search/opensearch*
// @match        https://auctions.yahoo.co.jp/category/list/*
// @match        https://page.auctions.yahoo.co.jp/jp/auction/*
// @require      https://raw.githubusercontent.com/rtakijp-ux/001opened/main/yahoo-auction/shared/yano-core.js
// @require      https://raw.githubusercontent.com/rtakijp-ux/001opened/main/yahoo-auction/chrome-extension/content.js
// @resource     rules https://raw.githubusercontent.com/rtakijp-ux/001opened/main/yahoo-auction/shared/yano-rules.json
// @grant        GM_xmlhttpRequest
// @grant        GM_getResourceText
// @grant        GM_openInTab
// @connect      page.auctions.yahoo.co.jp
// @connect      auctions.yahoo.co.jp
// @run-at       document-idle
// ==/UserScript==
// 中身は @require の 2 ファイル（Android アプリ・Chrome 拡張と共通）。このファイルには処理を書かない。
