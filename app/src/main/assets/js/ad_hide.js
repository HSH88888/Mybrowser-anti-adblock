// 광고 차단 켬일 때: 광고 자리를 CSS로 숨김
(function () {
  if (window.__mybAd) return;
  window.__mybAd = 1;
  var st = document.createElement('style');
  st.textContent =
    'ins.adsbygoogle,.adsbygoogle,[id^="div-gpt-ad"],[id^="google_ads_iframe"],iframe[src*="googlesyndication"],iframe[src*="doubleclick"],iframe[src*="mobon.net"],iframe[src*="realclick"],iframe[src*="dable.io"]{display:none!important}';
  (document.head || document.documentElement).appendChild(st);
})();
