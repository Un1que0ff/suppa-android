// AndroidCraft - Flash content (.swf games, animations) through Ruffle, the
// open-source Flash Player emulator (https://ruffle.rs, MIT / Apache-2.0,
// https://github.com/ruffle-rs/ruffle). Adobe's Flash Player ended in 2020
// and no browser engine runs it any more; Ruffle plays most Flash content in
// the page itself.
// Settings -> Browsing -> Play Flash content (on by default).
// Ruffle (about 15 MB) is only loaded on a page that has Flash content, from
// cdn.jsdelivr.net, always the same pinned version, checked with its hash.
// AndroidCraft puts window.__bcFlashOn in front of this file.
// Edit, then reload the page.
(function () {
  if (window.__bcFlashInit) return;
  window.__bcFlashInit = true;
  if (!window.__bcFlashOn || !/^https?:$/.test(location.protocol)) return;

  const RUFFLE = 'https://cdn.jsdelivr.net/npm/@ruffle-rs/ruffle@0.8.0-nightly.2026.11.15/ruffle.js';
  const HASH = 'sha384-jsdk2be753HycucA8P4ckhMEy/ysOd923OnvnZmsQ/nPY25aHJqwHbhciftq5Qj4';

  const swf = (v) => /\.swf($|[?#])/i.test(v || '');
  function isFlash(el) {
    const type = (el.getAttribute('type') || '').toLowerCase();
    if (type === 'application/x-shockwave-flash' || type === 'application/futuresplash') return true;
    if ((el.getAttribute('classid') || '').toLowerCase() === 'clsid:d27cdb6e-ae6d-11cf-96b8-444553540000') return true;
    if (swf(el.getAttribute('src')) || swf(el.getAttribute('data'))) return true;
    const movie = el.querySelector && el.querySelector('param[name="movie" i], param[name="src" i]');
    return !!(movie && swf(movie.getAttribute('value')));
  }

  let loaded = false;
  function load() {
    if (loaded) return;
    loaded = true;
    observer.disconnect();
    // Ruffle's own settings (window.RufflePlayer.config); a page's own come first.
    window.RufflePlayer = window.RufflePlayer || {};
    window.RufflePlayer.config = Object.assign({
      autoplay: 'auto',
      unmuteOverlay: 'visible',
      warnOnUnsupportedContent: false,
      showSwfDownload: false,
      splashScreen: true,
    }, window.RufflePlayer.config || {});
    const s = document.createElement('script');
    s.src = RUFFLE;
    s.integrity = HASH;
    s.crossOrigin = 'anonymous';
    (document.head || document.documentElement).appendChild(s);
  }

  function check() {
    if (loaded) return;
    for (const el of document.querySelectorAll('embed, object')) {
      if (isFlash(el)) { load(); return; }
    }
  }

  // Flash content added later (players built by the page's script).
  let timer = 0;
  const observer = new MutationObserver(() => {
    clearTimeout(timer);
    timer = setTimeout(check, 300);
  });
  const start = () => {
    check();
    if (!loaded) observer.observe(document.documentElement, { childList: true, subtree: true });
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true });
  else start();
})();
