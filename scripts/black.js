// AndroidCraft - Settings -> Browsing -> Dark websites -> Black (OLED).
// Only on darkened pages: the page's white and dark grey backgrounds become pure black
// (black pixels are off on OLED screens). Light pages are darkened by Android to dark grey,
// so their white backgrounds are set to black; sites with a dark mode of their own use
// dark greys, which go black too. Coloured backgrounds, pictures and videos stay.
(function () {
  if (window.__suppaBlack || !window.matchMedia || !matchMedia('(prefers-color-scheme: dark)').matches) return;
  window.__suppaBlack = true;
  var SKIP = { IMG: 1, VIDEO: 1, CANVAS: 1, SVG: 1, IFRAME: 1, PICTURE: 1, OBJECT: 1, EMBED: 1 };
  var style = document.createElement('style');
  style.textContent = 'html,body{background-color:#000!important}';
  var addStyle = function () {
    var at = document.head || document.documentElement;
    if (at) { at.appendChild(style); return true; }
    return false;
  };
  // (At the very start of a page there may be no element to put it in yet.)
  if (!addStyle()) document.addEventListener('readystatechange', function f() { if (addStyle()) document.removeEventListener('readystatechange', f); });
  var rgb = /rgba?\(([\d.]+),\s*([\d.]+),\s*([\d.]+)(?:,\s*([\d.]+))?/;
  function blacken(el) {
    if (SKIP[el.tagName.toUpperCase()]) return;
    var bg = getComputedStyle(el).backgroundColor;
    var m = rgb.exec(bg);
    if (!m || (m[4] !== undefined && +m[4] < 0.4)) return;
    var r = +m[1], g = +m[2], b = +m[3];
    var luma = 0.299 * r + 0.587 * g + 0.114 * b;
    var grey = Math.max(r, g, b) - Math.min(r, g, b) < 24;
    // White-ish (darkened to grey by Android) or a dark grey of the site's own dark mode.
    if ((luma > 200 && grey) || (luma < 48 && grey && luma > 0)) el.style.setProperty('background-color', '#000', 'important');
  }
  function scan(root) {
    if (root.nodeType !== 1) return;
    blacken(root);
    var all = root.getElementsByTagName('*');
    for (var i = 0; i < all.length && i < 6000; i++) blacken(all[i]);
  }
  var queued = [], timer = 0;
  function flush() {
    timer = 0;
    var list = queued;
    queued = [];
    for (var i = 0; i < list.length; i++) if (list[i].isConnected) scan(list[i]);
  }
  function start() {
    if (!style.isConnected) addStyle();
    scan(document.documentElement);
    new MutationObserver(function (muts) {
      for (var i = 0; i < muts.length; i++) {
        var a = muts[i].addedNodes;
        for (var k = 0; k < a.length; k++) if (a[k].nodeType === 1 && queued.length < 300) queued.push(a[k]);
      }
      if (queued.length && !timer) timer = setTimeout(flush, 250);
    }).observe(document.documentElement, { childList: true, subtree: true });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true }); else start();
})();
