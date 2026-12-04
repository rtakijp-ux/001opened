/*
 * ヤフオク 自動延長なし抽出 — Chrome 拡張とユーザースクリプト共通の画面部分。
 * 抽出・判定の中身は yano-core.js（Android アプリと共通）と yano-rules.json にある。
 */
(function () {
  'use strict';
  if (window.__yanoLoaded) return;
  window.__yanoLoaded = true;
  var Core = (typeof YanoCore !== 'undefined') ? YanoCore : window.YanoCore;
  var isExt = typeof chrome !== 'undefined' && chrome.runtime && chrome.runtime.id;
  var CACHE_KEY = 'yano_cache_v2';
  var CACHE_DAYS = 8;

  // ------------------------------------------------------------ 環境ごとの差（拡張／ユーザースクリプト）
  function loadRules() {
    if (isExt) return fetch(chrome.runtime.getURL('yano-rules.json')).then(function (r) { return r.json(); });
    /* global GM_getResourceText */
    return Promise.resolve(JSON.parse(GM_getResourceText('rules')));
  }
  function fetchText(url) {
    if (isExt) return new Promise(function (res) { chrome.runtime.sendMessage({ type: 'yano-fetch', url: url }, res); });
    var t0 = Date.now();
    return new Promise(function (res) {
      /* global GM_xmlhttpRequest */
      GM_xmlhttpRequest({
        method: 'GET', url: url, timeout: 20000,
        onload: function (r) { res({ status: r.status, text: r.responseText || '', bytes: (r.responseText || '').length, finalUrl: r.finalUrl || url, ms: Date.now() - t0 }); },
        onerror: function (e) { res({ status: 0, text: '', bytes: 0, finalUrl: url, ms: Date.now() - t0, error: String(e && e.error || 'error') }); },
        ontimeout: function () { res({ status: 0, text: '', bytes: 0, finalUrl: url, ms: Date.now() - t0, error: 'timeout' }); }
      });
    });
  }
  function storeGet() {
    if (isExt) return new Promise(function (res) { chrome.storage.local.get(CACHE_KEY, function (o) { res(o[CACHE_KEY] || {}); }); });
    try { return Promise.resolve(JSON.parse(localStorage.getItem(CACHE_KEY) || '{}')); } catch (e) { return Promise.resolve({}); }
  }
  function storeSet(v) {
    if (isExt) { var o = {}; o[CACHE_KEY] = v; chrome.storage.local.set(o); return; }
    try { localStorage.setItem(CACHE_KEY, JSON.stringify(v)); } catch (e) { /* 容量超過は無視 */ }
  }
  function openTab(url) {
    if (isExt) chrome.runtime.sendMessage({ type: 'yano-open', url: url, active: false });
    /* global GM_openInTab */
    else if (typeof GM_openInTab === 'function') GM_openInTab(url, { active: false });
    else window.open(url, '_blank');
  }
  var sleep = function (ms) { return new Promise(function (r) { setTimeout(r, ms); }); };

  // ------------------------------------------------------------ 商品ページ: #yano-watch で開かれたらウォッチボタンを押す
  if (location.hostname === 'page.auctions.yahoo.co.jp') {
    if (location.hash !== '#yano-watch') return;
    loadRules().then(function (rules) {
      setTimeout(function () {
        Core.clickWatch(document, rules, function (r) {
          var msg = { added: '✓ ウォッチに追加しました', already: '✓ すでにウォッチ済みです', notfound: '⚠ ウォッチのボタンが見つかりません', unknown: '⚠ 未確認（マイオク→ウォッチリストで確認）' }[r.status] || ('⚠ ' + r.status);
          toast(msg + '\n' + r.detail);
        });
      }, 1200);
    });
    return;
  }

  function toast(text) {
    var d = document.createElement('div');
    d.textContent = text;
    d.style.cssText = 'position:fixed;top:12px;right:12px;z-index:2147483647;background:#333;color:#fff;padding:10px 14px;border-radius:8px;white-space:pre-wrap;font:13px sans-serif;max-width:360px';
    document.body.appendChild(d);
    setTimeout(function () { d.remove(); }, 8000);
  }

  // ------------------------------------------------------------ 検索結果ページ: パネル
  var css = '#yano-panel{position:fixed;right:16px;bottom:16px;z-index:2147483646;background:#fff;border:1px solid #ccc;border-radius:10px;padding:10px 12px;box-shadow:0 2px 10px rgba(0,0,0,.2);font:13px sans-serif;color:#222;width:260px}' +
    '#yano-panel button{width:100%;padding:8px;margin-top:6px;background:#b4530b;color:#fff;border:0;border-radius:6px;font-size:14px;cursor:pointer}' +
    '#yano-panel details{margin-top:6px}#yano-panel small{color:#666}' +
    '#yano-modal{position:fixed;inset:5% 8%;z-index:2147483647;background:#fff;border-radius:10px;box-shadow:0 4px 30px rgba(0,0,0,.4);display:flex;flex-direction:column;font:13px sans-serif;color:#222}' +
    '#yano-modal header{padding:10px 14px;border-bottom:1px solid #ddd;display:flex;gap:8px;align-items:center;flex-wrap:wrap}' +
    '#yano-modal .body{overflow:auto;padding:8px 14px;flex:1}#yano-modal .row{display:flex;gap:10px;padding:6px 0;border-bottom:1px solid #eee;cursor:pointer}' +
    '#yano-modal .row img{width:80px;height:80px;object-fit:cover;border-radius:6px;background:#eee}#yano-modal .price{color:#b4530b;font-weight:bold}' +
    '#yano-modal pre{font:11px/1.35 monospace;white-space:pre-wrap;background:#f4f4f4;padding:8px;border-radius:6px}';
  var st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);

  var panel = document.createElement('div');
  panel.id = 'yano-panel';
  panel.innerHTML = '<b>自動延長なし抽出</b><button id="yano-go">自動延長なしを探す</button><div id="yano-status"><small>このページと次の数ページ（最大200件）・約1分</small></div>' +
    '<details><summary>詳しい設定</summary>調べるページ数 <select id="yano-pages"><option value="1">このページのみ</option><option value="2" selected>最大200件</option><option value="5">最大500件</option><option value="10">最大1000件</option></select><br>' +
    '同時に <input id="yano-conc" type="number" min="1" max="6" value="2" style="width:3em">件・間隔 <input id="yano-int" type="number" min="100" step="50" value="1000" style="width:5em">ms<br>' +
    '<label><input id="yano-log" type="checkbox"> 動作ログを表示（原因調べ用）</label></details>';
  document.body.appendChild(panel);
  var $ = function (id) { return document.getElementById(id); };
  try { $('yano-log').checked = localStorage.getItem('yano_debug') === '1'; } catch (e) { /* noop */ }
  $('yano-log').addEventListener('change', function () { try { localStorage.setItem('yano_debug', this.checked ? '1' : '0'); } catch (e) { /* noop */ } });
  $('yano-go').addEventListener('click', run);

  function status(t) { $('yano-status').textContent = t; }

  async function run() {
    $('yano-go').disabled = true;
    var rules = await loadRules();
    var sel = +$('yano-pages').value, maxPages = sel === 1 ? 1 : 50, maxItems = sel === 1 ? 1000 : sel * 100;
    var conc = Math.max(1, Math.min(6, +$('yano-conc').value || 2)), interval = Math.max(100, +$('yano-int').value || 1000);
    var t0 = Date.now(), log = { pages: [], items: [], events: [], stop: '', judgeStop: '' };
    var ev = function (s) { log.events.push(((Date.now() - t0) / 1000).toFixed(1) + '秒 ' + s); };

    // 1) 一覧の収集（1 ページ目は今の画面、以降は取得）
    var items = [], seen = {}, total = null, url = location.href, doc = document, aborted = false;
    for (var pageNo = 1; ; pageNo++) {
      var p = Core.parseSearchDocument(doc, rules, url), added = 0;
      if (total === null) total = p.total;
      p.items.forEach(function (it) { if (!seen[it.id] && items.length < maxItems) { seen[it.id] = 1; items.push(it); added++; } });
      log.pages.push('P' + pageNo + ' カード' + p.cardsFound + '(' + (p.selector || '-') + ') 新規' + added + '/' + p.items.length + ' 累計' + items.length + (p.total ? ' 総数' + p.total : '') + ' 次:' + (p.next ? 'リンク' : 'なし'));
      status('一覧を集めています… ' + items.length + '件');
      if (!p.items.length) { log.stop = '商品が0件のページ（カード候補' + p.cardsFound + '個）'; break; }
      if (items.length >= maxItems) { log.stop = '上限' + maxItems + '件に到達'; break; }
      if (!added) { log.stop = '新しい商品なし'; break; }
      if (pageNo >= maxPages) { log.stop = 'ページ数の上限'; break; }
      if (!p.next) { log.stop = '次ページなし（最後のページ）'; break; }
      await sleep(interval + 300);
      var r = await fetchText(p.next);
      if (Core.judgeHtml(r.text || '', rules).reason === Core.BLOCKED) { log.stop = Core.BLOCKED + '（ブロックページ）'; aborted = true; break; }
      if (r.status !== 200) { log.stop = '一覧ページが HTTP ' + r.status; log.pages.push('P' + (pageNo + 1) + ' HTTP' + r.status + ' ' + (r.error || '')); break; }
      url = p.next;
      doc = new DOMParser().parseFromString(r.text, 'text/html');
    }

    // 2) 判定
    var cache = await storeGet(), now = Date.now(), limit = now - CACHE_DAYS * 864e5;
    Object.keys(cache).forEach(function (k) { if (cache[k].at < limit) delete cache[k]; });
    var results = new Array(items.length), next = 0, done = 0, streak = 0, pauseUntil = 0;
    async function worker() {
      while (next < items.length) {
        var i = next++, it = items[i];
        var c = cache[it.id];
        if (c) { results[i] = { it: it, v: c.ae ? 'あり' : 'なし', cache: true }; log.items.push('#' + (i + 1) + ' ' + it.id + ' キャッシュ → ' + results[i].v); done++; continue; }
        if (aborted) { results[i] = { it: it, v: null, reason: '打ち切りで未確認' }; done++; continue; }
        var attempt = 0, res = null, r = null, missing = 0;
        for (;;) {
          attempt++;
          var w = pauseUntil - Date.now(); if (w > 0) await sleep(w);
          r = await fetchText(it.url);
          await sleep(interval);
          if (r.status === 200 && /login\.yahoo\.co\.jp/.test(r.finalUrl)) { res = { result: null, reason: 'ログイン画面に転送された', snippet: '' }; streak++; break; }
          if (r.status !== 200 && Core.judgeHtml(r.text || '', rules).reason === Core.BLOCKED) { res = { result: null, reason: Core.BLOCKED, snippet: '' }; aborted = true; log.judgeStop = Core.BLOCKED + '（ブロックページ）'; break; }
          if (r.status === 200) {
            streak = 0;
            res = Core.judgeHtml(r.text, rules);
            if (res.reason === Core.BLOCKED) { aborted = true; log.judgeStop = Core.BLOCKED + '（ブロックページ）'; ev('アクセス制限ページを検出 → 停止'); break; }
            if (res.result || res.reason === '終了済み' || missing >= 1) break;
            missing++; ev(it.id + ' 再試行（' + res.reason + '）'); continue;
          }
          streak++;
          res = { result: null, reason: 'HTTP ' + r.status + (r.error ? ' ' + r.error : ''), snippet: '' };
          if (attempt > 2) break;
          pauseUntil = Date.now() + 3000 * attempt; ev('一時停止 ' + 3 * attempt + '秒（' + it.id + ' が ' + res.reason + '）');
        }
        if (res.result) cache[it.id] = { ae: res.result === 'あり', at: Date.now() };
        results[i] = { it: it, v: res.result, reason: res.reason };
        log.items.push('#' + (i + 1) + ' ' + it.id + ' HTTP' + r.status + ' ' + Math.round(r.bytes / 1024) + 'KB ' + r.ms + 'ms 試' + attempt + ' → ' + (res.result || '不明') + (res.source ? '[' + res.source + ']' : '') + (res.reason ? ' 理由:' + res.reason : '') + (res.snippet ? ' 「' + res.snippet.slice(0, 40) + '」' : ''));
        if (streak >= 5 && !aborted) { aborted = true; log.judgeStop = '連続5件失敗（アクセス制限の可能性）'; ev('打ち切り'); }
        done++;
        status('自動延長を確認しています… ' + done + ' / ' + items.length);
      }
    }
    var ws = []; for (var k = 0; k < conc; k++) ws.push(worker());
    await Promise.all(ws);
    storeSet(cache);
    $('yano-go').disabled = false;
    var nashi = results.filter(function (x) { return x.v === 'なし'; }), unknown = results.filter(function (x) { return !x.v; });
    status('完了: ' + items.length + '件中 ' + nashi.length + '件が自動延長なし' + (unknown.length ? '・確認できず ' + unknown.length + '件' : ''));
    show(nashi, unknown, items.length, total, log, t0);
  }

  function summaryText(log, items, total, nashi, unknown, t0) {
    var reasons = {};
    unknown.forEach(function (u) { reasons[u.reason] = (reasons[u.reason] || 0) + 1; });
    return ['【動作ログ】' + new Date(t0).toLocaleString() + ' 所要 ' + ((Date.now() - t0) / 1000).toFixed(0) + '秒 / ' + (isExt ? 'Chrome拡張' : 'ユーザースクリプト'),
      '一覧: ' + log.pages.length + 'ページ → ' + items + '件 / Yahoo表示の総件数 ' + (total || '読めず') + ' / 止まった理由: ' + log.stop,
      '判定: なし ' + nashi.length + ' / 不明 ' + unknown.length + ' / 打ち切り: ' + (log.judgeStop || 'なし'),
      '不明の内訳: ' + (Object.keys(reasons).map(function (k) { return k + ' ×' + reasons[k]; }).join(', ') || 'なし'),
      '--- ページ', log.pages.join('\n'), '--- 出来事', log.events.join('\n'), '--- 商品', log.items.join('\n')].join('\n');
  }

  function show(nashi, unknown, items, total, log, t0) {
    var old = $('yano-modal'); if (old) old.remove();
    var m = document.createElement('div'); m.id = 'yano-modal';
    var debug = $('yano-log').checked;
    m.innerHTML = '<header><b>自動延長なしの商品 (' + nashi.length + '件)</b><small>' + items + '件を確認' + (total ? '（全' + total + '件）' : '') + '</small>' +
      '<select id="yano-sort"><option value="end">終了が近い順</option><option value="cheap">安い順</option><option value="high">高い順</option><option value="bids">入札が多い順</option></select>' +
      '<label><input type="checkbox" id="yano-bn">即決ありのみ</label>' + (debug ? '<button id="yano-copy">ログをコピー</button>' : '') +
      '<span style="flex:1"></span><button id="yano-close">閉じる</button></header><div class="body" id="yano-body"></div>';
    document.body.appendChild(m);
    var text = summaryText(log, items, total, nashi, unknown, t0);
    function mins(s) { var r = /([0-9]+)\s*(日|時間|分|秒)/.exec(s || ''); if (!r) return 1e9; return +r[1] * ({ '日': 1440, '時間': 60, '分': 1, '秒': 0 }[r[2]]); }
    function price(s) { return +((s || '').replace(/[^0-9]/g, '') || 1e12); }
    function render() {
      var list = nashi.slice();
      if ($('yano-bn').checked) list = list.filter(function (x) { return x.it.buyNow; });
      var s = $('yano-sort').value;
      list.sort(function (a, b) {
        if (s === 'cheap') return price(a.it.priceText) - price(b.it.priceText);
        if (s === 'high') return price(b.it.priceText) - price(a.it.priceText);
        if (s === 'bids') return b.it.bids - a.it.bids;
        return mins(a.it.timeLeft) - mins(b.it.timeLeft);
      });
      var body = $('yano-body'); body.innerHTML = '';
      if (!list.length) body.textContent = '見つかりませんでした。';
      list.forEach(function (x) {
        var row = document.createElement('div'); row.className = 'row';
        row.innerHTML = '<img loading="lazy"><div style="flex:1"><div class="t"></div><div class="price"></div><small></small><br><button class="w">☆ウォッチ追加</button></div>';
        row.querySelector('img').src = x.it.image || '';
        row.querySelector('.t').textContent = x.it.title;
        row.querySelector('.price').textContent = (x.it.priceText || '') + (x.it.buyNow ? '　即決あり' : '');
        row.querySelector('small').textContent = '入札 ' + x.it.bids + (x.it.timeLeft ? '　残り ' + x.it.timeLeft : '');
        row.addEventListener('click', function (e) {
          if (e.target.classList.contains('w')) { openTab(x.it.url + '#yano-watch'); e.target.textContent = '別タブで追加中…'; return; }
          window.open(x.it.url, '_blank');
        });
        body.appendChild(row);
      });
      if (unknown.length) {
        var u = document.createElement('p');
        u.textContent = '？ 確認できなかった商品 ' + unknown.length + '件。混み合っている可能性があります。少し時間をおいてもう一度「探す」を押すと、確認できなかった分だけ調べ直します。';
        body.appendChild(u);
      }
      if (debug) { var pre = document.createElement('pre'); pre.textContent = text; body.appendChild(pre); }
    }
    $('yano-sort').addEventListener('change', render);
    $('yano-bn').addEventListener('change', render);
    $('yano-close').addEventListener('click', function () { m.remove(); });
    if (debug) $('yano-copy').addEventListener('click', function () { navigator.clipboard.writeText(text); this.textContent = 'コピーしました'; });
    render();
  }
})();
