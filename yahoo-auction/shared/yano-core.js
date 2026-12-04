/*
 * ヤフオク 自動延長なし抽出 — 共通コア（P5）
 * Android アプリ（WebView に注入）・Chrome 拡張・ユーザースクリプトで同じファイルを使う。
 * ルール（セレクタ・判定パターン）は yano-rules.json にあり、ここには持たない。
 */
(function (root) {
  'use strict';

  var CLEAN = [
    [/<!--[\s\S]*?-->/g, ' '],
    [/<(script|style|noscript|svg)\b[\s\S]*?<\/\1>/gi, ' '],
    [/<(script|style)\b[\s\S]*$/i, ' '],
    [/<[^>]*$/, ' '],
    [/<br\s*\/?>/gi, ' '],
    [/<[^>]+>/g, ' '],
    [/&nbsp;/g, ' '], [/&amp;/g, '&'], [/&lt;/g, '<'], [/&gt;/g, '>'], [/&quot;/g, '"'], [/&#39;/g, "'"],
    [/[\s　]+/g, ' ']
  ];

  /** HTML から見えている文字だけを取り出す（タグを挟んだ「自動延長</dt><dd>なし」も繋がる）。 */
  function stripTags(html) {
    var s = String(html || '');
    for (var i = 0; i < CLEAN.length; i++) s = s.replace(CLEAN[i][0], CLEAN[i][1]);
    return s.trim();
  }

  /** Yahoo の「不正アクセス防止」ページ。出たら直ちに全体を止める。 */
  var BLOCKED = 'Yahooのアクセス制限';

  function normalizeAnswer(v) {
    v = String(v).toLowerCase();
    if (v === 'あり' || v === '有り' || v === 'true' || v === '1') return 'あり';
    if (v === 'なし' || v === '無し' || v === 'false' || v === '0') return 'なし';
    return null;
  }

  function around(text, index, len) {
    var from = Math.max(0, index - 10);
    return text.substr(from, len || 40).trim();
  }

  /**
   * 商品ページの HTML から自動延長の有無を判定する。
   * 戻り値: { result: 'あり'|'なし'|null, source: '本文'|'JSON'|null, snippet, reason }
   */
  function judgeHtml(html, rules) {
    var j = rules.judge;
    var text = stripTags(html);
    var i, m, re;
    var blocked = j.blockedPatterns || [];
    for (i = 0; i < blocked.length; i++) {
      if (text.indexOf(blocked[i]) >= 0) return { result: null, source: null, snippet: blocked[i], reason: BLOCKED };
    }
    for (i = 0; i < j.textPatterns.length; i++) {
      re = new RegExp(j.textPatterns[i]);
      m = re.exec(text);
      if (m) return { result: normalizeAnswer(m[1]), source: '本文', snippet: around(text, m.index, 30), reason: null };
    }
    for (i = 0; i < j.jsonPatterns.length; i++) {
      re = new RegExp(j.jsonPatterns[i]);
      m = re.exec(html);
      if (m) return { result: normalizeAnswer(m[1]), source: 'JSON', snippet: m[0].substr(0, 60), reason: null };
    }
    for (i = 0; i < j.endedPatterns.length; i++) {
      if (text.indexOf(j.endedPatterns[i]) >= 0) return { result: null, source: null, snippet: j.endedPatterns[i], reason: '終了済み' };
    }
    var k = text.indexOf(j.keyword);
    if (k >= 0) return { result: null, source: null, snippet: around(text, k, 50), reason: '「' + j.keyword + '」はあるが値が読めない' };
    return { result: null, source: null, snippet: text.substr(0, 40), reason: '「' + j.keyword + '」の文字なし' };
  }

  /** 終了日時を本文から探す。now を基準に年を補う。見つからなければ null。 */
  function findEndTime(text, rules, now) {
    now = now || Date.now();
    var pats = rules.judge.endTimePatterns || [];
    for (var i = 0; i < pats.length; i++) {
      var m = new RegExp(pats[i]).exec(text);
      if (!m) continue;
      var base = new Date(now);
      var d = new Date(base.getFullYear(), +m[1] - 1, +m[2], +m[3], +m[4], 0, 0);
      if (d.getTime() < now - 7 * 864e5) d.setFullYear(d.getFullYear() + 1);
      return d.getTime();
    }
    return null;
  }

  function firstMatch(text, pattern) {
    var m = new RegExp(pattern).exec(text || '');
    return m ? m[1] : null;
  }

  function attr(el, names) {
    for (var i = 0; i < names.length; i++) {
      var v = el.getAttribute && el.getAttribute(names[i]);
      if (v) return v;
    }
    return null;
  }

  /** 検索結果ページ（document）から商品カードを集める。 */
  function parseSearchDocument(doc, rules, baseUrl) {
    var s = rules.search;
    var items = [], seen = {}, cardsFound = 0, usedSelector = null;
    for (var c = 0; c < s.cardSelectors.length; c++) {
      var cards = doc.querySelectorAll(s.cardSelectors[c]);
      var got = [];
      for (var i = 0; i < cards.length; i++) {
        var card = cards[i];
        var link = card.querySelector(s.linkSelector);
        if (!link) continue;
        var href = new URL(link.getAttribute('href'), baseUrl).href;
        var id = attr(link, ['data-auction-id']) || firstMatch(href, s.auctionIdPattern);
        if (!id || seen[id]) continue;
        seen[id] = true;
        var text = (card.textContent || '').replace(/[\s　]+/g, ' ');
        var img = card.querySelector('img');
        got.push({
          id: id,
          url: 'https://page.auctions.yahoo.co.jp/jp/auction/' + id,
          title: attr(link, ['data-auction-title', 'title']) || (link.textContent || '').trim() || (img && img.getAttribute('alt')) || id,
          image: attr(link, ['data-auction-img']) || (img && (img.getAttribute('data-src') || img.getAttribute('src'))) || '',
          priceText: firstMatch(text, '([0-9,]+\\s*円)') || '',
          buyNow: /即決/.test(text),
          bids: +(firstMatch(text, '入札\\s*([0-9]+)') || firstMatch(text, '([0-9]+)\\s*件?入札') || 0),
          timeLeft: firstMatch(text, '(?:残り)?\\s*([0-9]+\\s*(?:日|時間|分|秒))') || ''
        });
      }
      cardsFound = cards.length;
      if (got.length) { items = got; usedSelector = s.cardSelectors[c]; break; }
    }
    if (!items.length) {
      items = cardsFromLinks(doc, rules, baseUrl);
      if (items.length) usedSelector = 'リンクから推定';
    }
    var next = null;
    for (var n = 0; n < s.nextSelectors.length && !next; n++) {
      var a = doc.querySelector(s.nextSelectors[n]);
      if (a && a.getAttribute('href')) next = new URL(a.getAttribute('href'), baseUrl).href;
    }
    var nextTexts = s.nextTexts || ['次へ', '次のページ'];
    if (!next) {
      var all = doc.querySelectorAll('a[href]');
      for (var q = 0; q < all.length && !next; q++) {
        if (nextTexts.indexOf((all[q].textContent || '').trim()) >= 0) next = new URL(all[q].getAttribute('href'), baseUrl).href;
      }
    }
    var html = doc.documentElement ? doc.documentElement.outerHTML : '';
    var bodyText = doc.body ? doc.body.textContent : '';
    var total = null;
    for (var t = 0; t < s.totalPatterns.length && total === null; t++) {
      var v = firstMatch(html, s.totalPatterns[t]) || firstMatch(bodyText, s.totalPatterns[t]);
      if (v) total = +v.replace(/,/g, '');
    }
    return { items: items, next: next, total: total, cardsFound: cardsFound, selector: usedSelector };
  }

  function idOfLink(a, rules) {
    return attr(a, ['data-auction-id']) || firstMatch(a.getAttribute('href') || '', rules.search.auctionIdPattern);
  }

  /** カードのセレクタが合わないとき: 商品リンクごとに、その商品だけを含むいちばん外側の要素をカードとみなす。 */
  function cardsFromLinks(doc, rules, baseUrl) {
    var links = doc.querySelectorAll('a[href]'), first = {}, order = [];
    for (var i = 0; i < links.length; i++) {
      var id = idOfLink(links[i], rules);
      if (id && !first[id]) { first[id] = links[i]; order.push(id); }
    }
    return order.map(function (id) {
      var card = first[id];
      while (card.parentElement && card.parentElement.tagName !== 'BODY') {
        var p = card.parentElement, ids = {}, n = 0, as = p.querySelectorAll('a[href]');
        for (var k = 0; k < as.length; k++) { var x = idOfLink(as[k], rules); if (x && !ids[x]) { ids[x] = 1; n++; } }
        if (n > 1) break;
        card = p;
      }
      var best = first[id], own = card.querySelectorAll('a[href]');
      for (var m = 0; m < own.length; m++) {
        if (idOfLink(own[m], rules) === id && (own[m].textContent || '').trim().length > (best.textContent || '').trim().length) best = own[m];
      }
      var text = (card.textContent || '').replace(/[\s\u3000]+/g, ' ');
      var img = card.querySelector('img');
      return {
        id: id,
        url: 'https://page.auctions.yahoo.co.jp/jp/auction/' + id,
        title: attr(best, ['data-auction-title', 'title']) || (best.textContent || '').trim() || (img && img.getAttribute('alt')) || id,
        image: attr(best, ['data-auction-img']) || (img && (img.getAttribute('data-src') || img.getAttribute('src'))) || '',
        priceText: firstMatch(text, '([0-9,]+\\s*円)') || '',
        buyNow: /即決/.test(text),
        bids: +(firstMatch(text, '入札\\s*([0-9]+)') || firstMatch(text, '([0-9]+)\\s*件?入札') || 0),
        timeLeft: firstMatch(text, '(?:残り)?\\s*([0-9]+\\s*(?:日|時間|分|秒))') || ''
      };
    });
  }

  function textOf(el) { return ((el.innerText || el.textContent || el.value || el.getAttribute('aria-label') || '') + '').replace(/\s+/g, ' ').trim(); }

  function hasAny(s, list) { for (var i = 0; i < list.length; i++) if (s.indexOf(list[i]) >= 0) return true; return false; }

  /** ページ上のウォッチボタンを探す。{ button, candidates: [文言...] } */
  function findWatchButton(doc, rules) {
    var w = rules.watch;
    var els = doc.querySelectorAll('button, a, [role=button], input[type=button], input[type=submit]');
    var cands = [], best = null;
    for (var t = 0; t < w.buttonTexts.length && !best; t++) {
      for (var i = 0; i < els.length; i++) {
        var s = textOf(els[i]);
        if (!s || s.length > 40 || s.indexOf(w.buttonTexts[t]) < 0) continue;
        if (cands.indexOf(s) < 0) cands.push(s);
        if (!best && !hasAny(s, w.excludeTexts)) best = els[i];
      }
    }
    return { button: best, candidates: cands };
  }

  /** ウォッチボタンを押して、2.5秒後に結果を callback({status, detail}) で返す。 */
  function clickWatch(doc, rules, callback) {
    var f = findWatchButton(doc, rules);
    if (!f.button) {
      var done = f.candidates.filter(function (s) { return hasAny(s, rules.watch.doneTexts); });
      callback({ status: done.length ? 'already' : 'notfound', detail: '候補: ' + (f.candidates.join(' / ') || 'なし') });
      return;
    }
    var before = textOf(f.button);
    try { f.button.click(); } catch (e) { callback({ status: 'error', detail: String(e) }); return; }
    setTimeout(function () {
      var after = findWatchButton(doc, rules);
      var all = after.candidates.join(' / ');
      var ok = hasAny(all, rules.watch.doneTexts) || (after.button && textOf(after.button) !== before) || !after.button;
      callback({ status: ok ? 'added' : 'unknown', detail: '押した: 「' + before + '」 → 後: ' + (all || 'ボタンなし') });
    }, 2500);
  }

  var api = {
    BLOCKED: BLOCKED,
    stripTags: stripTags,
    judgeHtml: judgeHtml,
    findEndTime: findEndTime,
    parseSearchDocument: parseSearchDocument,
    findWatchButton: findWatchButton,
    clickWatch: clickWatch
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.YanoCore = api;
})(typeof window !== 'undefined' ? window : this);
