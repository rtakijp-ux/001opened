// 商品ページ（page.auctions.yahoo.co.jp）は検索ページと別ドメインのため、
// content script から直接 fetch すると CORS で読めない。拡張の裏側で取得して本文を返す。
chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  if (msg && msg.type === 'yano-fetch') {
    const t0 = Date.now();
    fetch(msg.url, { credentials: 'include' })
      .then(async (r) => {
        const text = await r.text();
        reply({ status: r.status, text: text.slice(0, 2000000), bytes: text.length, finalUrl: r.url, ms: Date.now() - t0 });
      })
      .catch((e) => reply({ status: 0, text: '', bytes: 0, finalUrl: msg.url, ms: Date.now() - t0, error: String(e) }));
    return true;
  }
  if (msg && msg.type === 'yano-open') {
    chrome.tabs.create({ url: msg.url, active: !!msg.active });
  }
  return false;
});
