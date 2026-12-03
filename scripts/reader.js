// AndroidCraft - Reader mode (≡ -> Reader mode): the
// article of the page as clean text in your theme and font. The article is
// found by Readability from Mozilla (scripts/readability/Readability.js,
// Apache-2.0, https://github.com/mozilla/readability), the same as Firefox's
// Reader View (ported from BrowserCraft). Run again (≡ -> Reader mode, ×, or
// the phone's Back) to go back to the page.
// AndroidCraft puts window.__bcReaderOpts (colours, font, size, texts) and
// Readability in front of this file. Edit, then press "Update" in the browser.
(function () {
  const O = window.__bcReaderOpts || {};
  const T = (k, d) => (O.text && O.text[k]) || d;
  const ROOT = 'bc-reader';
  const send = (obj) => {
    try { window.suppaPage.postMessage(JSON.stringify(Object.assign({ t: 'reader' }, obj))); } catch (e) {}
  };

  // Second time: back to the page.
  const open = document.getElementById(ROOT);
  if (open) {
    if (window.__bcReaderClose) window.__bcReaderClose();
    return;
  }

  function toast(text) {
    const t = document.createElement('div');
    t.textContent = text;
    t.style.cssText = 'all:initial;position:fixed;z-index:2147483647;left:50%;bottom:28px;transform:translateX(-50%);' +
      'padding:10px 18px;border-radius:10px;font:600 14px system-ui,"Segoe UI",sans-serif;' +
      'background:' + (O.fg || '#ececec') + ';color:' + (O.bg || '#161616') + ';box-shadow:0 4px 18px rgba(0,0,0,.3)';
    (document.body || document.documentElement).appendChild(t);
    setTimeout(() => t.remove(), 2600);
  }

  let article = null;
  try {
    // Readability changes the document it reads: give it a copy. The article
    // comes back as elements, not HTML text: pages with Trusted Types (Google,
    // YouTube...) refuse innerHTML from scripts.
    article = new Readability(document.cloneNode(true), { charThreshold: 400, serializer: (el) => el }).parse();
  } catch (e) {}
  if (!document.body || !article || !article.content || (article.textContent || '').trim().length < 250) {
    toast(T('none', 'This page has no article to show in Reader mode'));
    return;
  }

  let font = O.font === 'sans' ? 'sans' : 'serif';
  let size = Math.min(32, Math.max(14, Number(O.size) || 20));
  const bg = O.bg || '#161616', fg = O.fg || '#ececec', muted = O.muted || '#9a9a9a';
  const border = O.border || '#383838', accent = O.accent || '#5b9dff', field = O.field || '#272727';
  const SERIF = 'Georgia, "Iowan Old Style", "Palatino Linotype", "Noto Serif", "DejaVu Serif", serif';
  const SANS = '"Segoe UI", system-ui, -apple-system, "Noto Sans", "DejaVu Sans", sans-serif';

  const css = `
    html.bc-reader-on, html.bc-reader-on body { background: ${bg} !important; overflow: auto !important; height: auto !important; margin: 0 !important; padding: 0 !important; }
    html.bc-reader-on body > *:not(#${ROOT}) { display: none !important; }
    #${ROOT} { all: initial; display: block; min-height: 100vh; background: ${bg}; color: ${fg};
      font-family: var(--bcr-font); font-size: var(--bcr-size); line-height: 1.65; text-align: start; }
    #${ROOT} * { box-sizing: border-box; max-width: 100%; }
    #${ROOT} .bcr-bar { position: sticky; top: 0; z-index: 2; display: flex; align-items: center; gap: 6px;
      padding: 8px 16px; background: ${bg}; border-bottom: 1px solid ${border}; font: 13px ${SANS}; color: ${muted}; }
    #${ROOT} .bcr-bar span { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    #${ROOT} .bcr-bar button { all: initial; font: 600 13px ${SANS}; color: ${fg}; background: ${field}; border: 1px solid ${border};
      border-radius: 7px; height: 28px; min-width: 32px; padding: 0 10px; cursor: pointer; text-align: center; box-sizing: border-box; }
    #${ROOT} .bcr-bar button:hover { border-color: ${accent}; }
    #${ROOT} .bcr-page { width: min(42em, 100%); margin: 0 auto; padding: 28px 20px 80px; }
    #${ROOT} .bcr-site { color: ${accent}; font: 600 13px ${SANS}; letter-spacing: .03em; text-transform: uppercase; }
    #${ROOT} h1.bcr-title { font-size: 1.9em; line-height: 1.2; margin: .35em 0 .3em; font-weight: 700; color: ${fg}; }
    #${ROOT} .bcr-meta { color: ${muted}; font: 13px ${SANS}; margin-bottom: 1.6em; padding-bottom: 1.2em; border-bottom: 1px solid ${border}; }
    #${ROOT} .bcr-body p, #${ROOT} .bcr-body li, #${ROOT} .bcr-body blockquote, #${ROOT} .bcr-body figcaption,
    #${ROOT} .bcr-body dd, #${ROOT} .bcr-body dt, #${ROOT} .bcr-body td, #${ROOT} .bcr-body th { color: ${fg}; font-family: inherit; }
    #${ROOT} .bcr-body p { margin: 0 0 1em; }
    #${ROOT} .bcr-body h2, #${ROOT} .bcr-body h3, #${ROOT} .bcr-body h4 { color: ${fg}; line-height: 1.3; margin: 1.4em 0 .5em; font-family: inherit; }
    #${ROOT} .bcr-body a { color: ${accent}; text-decoration: underline; text-underline-offset: 2px; }
    #${ROOT} .bcr-body img, #${ROOT} .bcr-body video, #${ROOT} .bcr-body svg, #${ROOT} .bcr-body iframe {
      max-width: 100%; height: auto; display: block; margin: 1em auto; border-radius: 6px; }
    #${ROOT} .bcr-body figure { margin: 1.2em 0; }
    #${ROOT} .bcr-body figcaption { color: ${muted}; font-size: .8em; text-align: center; }
    #${ROOT} .bcr-body blockquote { margin: 1em 0; padding: .2em 1em; border-left: 3px solid ${accent}; color: ${muted}; }
    #${ROOT} .bcr-body pre, #${ROOT} .bcr-body code { font-family: Consolas, "DejaVu Sans Mono", monospace; font-size: .85em;
      background: ${field}; border-radius: 4px; }
    #${ROOT} .bcr-body pre { padding: 12px; overflow: auto; white-space: pre; }
    #${ROOT} .bcr-body code { padding: 1px 4px; }
    #${ROOT} .bcr-body table { border-collapse: collapse; display: block; overflow: auto; }
    #${ROOT} .bcr-body td, #${ROOT} .bcr-body th { border: 1px solid ${border}; padding: 4px 8px; font-size: .9em; }
    #${ROOT} .bcr-body ul, #${ROOT} .bcr-body ol { padding-left: 1.4em; }
    #${ROOT} .bcr-body hr { border: none; border-top: 1px solid ${border}; }
  `;
  // A constructed style sheet: pages whose Content-Security-Policy allows only
  // their own styles still take it (a <style> element is the fallback).
  let sheet = null, style = null;
  try {
    sheet = new CSSStyleSheet();
    sheet.replaceSync(css);
  } catch (e) {
    sheet = null;
    style = document.createElement('style');
    style.id = ROOT + '-style';
    style.textContent = css;
  }

  const root = document.createElement('div');
  root.id = ROOT;
  root.setAttribute('lang', article.lang || document.documentElement.lang || '');
  if (article.dir) root.dir = article.dir;

  const bar = document.createElement('div');
  bar.className = 'bcr-bar';
  const where = document.createElement('span');
  where.textContent = T('title', 'Reader mode');
  const btn = (text, title, fn) => {
    const b = document.createElement('button');
    b.textContent = text;
    b.title = title;
    b.addEventListener('click', fn);
    return b;
  };
  const fontBtn = btn('', T('font', 'Serif or sans-serif font'), () => { font = font === 'serif' ? 'sans' : 'serif'; apply(true); });
  bar.append(
    where,
    btn('A−', T('smaller', 'Smaller text'), () => { size = Math.max(14, size - 1); apply(true); }),
    btn('A+', T('larger', 'Larger text'), () => { size = Math.min(32, size + 1); apply(true); }),
    fontBtn,
    btn('✕', T('close', 'Close Reader mode'), () => close()),
  );

  const page = document.createElement('div');
  page.className = 'bcr-page';
  const site = document.createElement('div');
  site.className = 'bcr-site';
  site.textContent = article.siteName || location.hostname.replace(/^www\./, '');
  const h1 = document.createElement('h1');
  h1.className = 'bcr-title';
  h1.textContent = article.title || document.title;
  const meta = document.createElement('div');
  meta.className = 'bcr-meta';
  const words = (article.textContent || '').trim().split(/\s+/).length;
  const minutes = Math.max(1, Math.round(words / 220));
  meta.textContent = [article.byline, T('minutes', '{} min read').replace('{}', minutes)].filter(Boolean).join(' · ');
  const body = document.createElement('div');
  body.className = 'bcr-body';
  body.appendChild(document.importNode(article.content, true));
  // Only the text and pictures: no scripts, page styles or event handlers.
  for (const s of body.querySelectorAll('script, style, link, noscript, iframe[srcdoc]')) s.remove();
  for (const el of body.querySelectorAll('*')) {
    for (const a of [...el.attributes]) {
      if (/^on/i.test(a.name) || /^\s*javascript:/i.test(a.value) && /^(href|src|action|formaction|xlink:href)$/i.test(a.name)) el.removeAttribute(a.name);
    }
  }
  page.append(site, h1, meta, body);
  root.append(bar, page);

  function apply(save) {
    root.style.setProperty('--bcr-font', font === 'serif' ? SERIF : SANS);
    root.style.setProperty('--bcr-size', size + 'px');
    fontBtn.textContent = font === 'serif' ? T('sans', 'Sans') : T('serif', 'Serif');
    if (save) send({ font, size });
  }

  const scroll = window.scrollY;
  function onKey(e) {
    if (e.key === 'Escape' && !e.defaultPrevented) { e.preventDefault(); close(); }
  }
  function close() {
    root.remove();
    if (style) style.remove();
    if (sheet) document.adoptedStyleSheets = document.adoptedStyleSheets.filter((x) => x !== sheet);
    document.documentElement.classList.remove('bc-reader-on');
    document.removeEventListener('keydown', onKey, true);
    window.scrollTo(0, scroll);
    window.__bcReaderClose = null;
    send({ closed: true });
  }
  window.__bcReaderClose = close;

  apply(false);
  if (sheet) document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
  else (document.head || document.documentElement).appendChild(style);
  document.body.appendChild(root);
  document.documentElement.classList.add('bc-reader-on');
  document.addEventListener('keydown', onKey, true);
  window.scrollTo(0, 0);
  send({ opened: true });
})();
