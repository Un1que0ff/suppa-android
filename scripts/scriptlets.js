// AndroidCraft - anti-ad scriptlets: the "##+js(...)" rules of the filter lists
// (uBlock Origin syntax), for the sites they name. They run in the page before
// its own scripts and defuse ad and anti-adblock code: a property that throws
// when an ad script reads it, a timer or event listener that never runs, a
// JSON answer with its ad parts taken out...
// AndroidCraft's own code for the most used uBlock scriptlets (names and
// arguments as in https://github.com/gorhill/uBlock/wiki/Resources-Library).
// Rules for scriptlets that are not here are ignored. AndroidCraft calls
// __acScriptlets(data) after this file with the rules of the lists.
// Edit, then reload the page (Settings -> Privacy -> Reload scripts).
window.__acScriptlets = function (D) {
  'use strict';
  try { delete window.__acScriptlets; } catch (e) { window.__acScriptlets = undefined; }
  if (!D || !location.hostname) return;
  const host = location.hostname.toLowerCase().replace(/\.$/, '');
  // Ads allowed on this site (the shield in the menu).
  const site = host.replace(/^www\./, '');
  if ((D.allow || []).some((a) => site === a || site.endsWith('.' + a))) return;

  // The names a rule can give this site: a.b.example.com, b.example.com,
  // example.com... and "example.*" for every country version of a site.
  const keys = [];
  for (let h = host; ;) {
    keys.push(h);
    const labels = h.split('.');
    if (labels.length > 1) {
      keys.push(labels.slice(0, -1).join('.') + '.*');
      if (labels.length > 2) keys.push(labels.slice(0, -2).join('.') + '.*');
    }
    const i = h.indexOf('.');
    if (i < 0) break;
    h = h.slice(i + 1);
  }
  const on = new Set();
  const off = new Set();
  let allOff = false;
  for (const k of keys) {
    for (const i of D.hosts[k] || []) on.add(i);
    for (const i of D.off[k] || []) { if (i < 0) allOff = true; else off.add(i); }
  }
  if (allOff || !on.size) return;

  // ---- helpers ----
  const magic = String.fromCharCode(Date.now() % 26 + 97) + Math.floor(Math.random() * 982451653 + 982451653).toString(36);
  const abort = () => { throw new ReferenceError(magic); };
  window.addEventListener('error', (e) => {
    if (typeof e.message === 'string' && e.message.includes(magic)) { e.preventDefault(); e.stopImmediatePropagation(); }
  }, true);
  const esc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  // "text", "/regex/flags" or "" (anything); a leading "!" turns it around.
  function pattern(s) {
    s = s == null ? '' : String(s);
    let not = false;
    if (s.startsWith('!')) { not = true; s = s.slice(1); }
    let re;
    const m = /^\/(.+)\/([gimsu]*)$/.exec(s);
    try { re = m ? new RegExp(m[1], m[2].replace('g', '')) : new RegExp(esc(s)); } catch (e) { re = new RegExp(esc(s)); }
    return { test: (t) => re.test(String(t)) !== not, any: s === '' && !not };
  }
  function fnText(f) {
    try {
      if (typeof f === 'function') return Function.prototype.toString.call(f);
      if (f && typeof f.handleEvent === 'function') return Function.prototype.toString.call(f.handleEvent);
      return String(f);
    } catch (e) { return ''; }
  }
  const noop = function () {};
  function constant(raw, how) {
    let v;
    switch (raw) {
      case 'undefined': v = undefined; break;
      case 'false': v = false; break;
      case 'true': v = true; break;
      case 'null': v = null; break;
      case "''": case '': case 'emptyStr': v = ''; break;
      case 'noopFunc': v = function () {}; break;
      case 'trueFunc': v = function () { return true; }; break;
      case 'falseFunc': v = function () { return false; }; break;
      case 'throwFunc': v = function () { throw new Error(''); }; break;
      case 'noopCallbackFunc': v = function () { return noop; }; break;
      case 'emptyArr': case '[]': v = []; break;
      case 'emptyObj': case '{}': v = {}; break;
      case 'noopThisFunc': v = function () { return this; }; break;
      case 'yes': case 'no': case 'on': case 'off': v = raw; break;
      case 'NaN': v = NaN; break;
      case 'Infinity': v = Infinity; break;
      case '-1': v = -1; break;
      default:
        if (/^-?\d+(\.\d+)?$/.test(raw)) { v = Number(raw); if (Math.abs(v) > 0x7FFF) return { bad: true }; }
        else if (/^'.*'$/.test(raw) || /^".*"$/.test(raw)) v = raw.slice(1, -1);
        else return { bad: true };
    }
    if (how === 'asFunction') { const x = v; v = function () { return x; }; }
    else if (how === 'asCallback') { const x = v; v = function () { return function () { return x; }; }; }
    else if (how === 'asResolved') v = Promise.resolve(v);
    else if (how === 'asRejected') { v = Promise.reject(v); v.catch(noop); }
    return { v };
  }
  // Follows a property path ("a.b.c") from window, waiting for the parts that
  // don't exist yet, and calls trap(owner, prop) for the last one.
  function chain(owner, path, trap) {
    const dot = path.indexOf('.');
    if (dot < 0) { trap(owner, path); return; }
    const prop = path.slice(0, dot);
    const rest = path.slice(dot + 1);
    let v;
    try { v = owner[prop]; } catch (e) { return; }
    if (v instanceof Object || (typeof v === 'object' && v !== null)) { chain(v, rest, trap); return; }
    if (v !== undefined) return;
    let inner;
    try {
      Object.defineProperty(owner, prop, {
        configurable: true,
        get() { return inner; },
        set(a) {
          inner = a;
          if (a instanceof Object) chain(a, rest, trap);
        },
      });
    } catch (e) {}
  }
  function define(owner, prop, desc) {
    try {
      const od = Object.getOwnPropertyDescriptor(owner, prop);
      if (od && od.configurable === false) return false;
      Object.defineProperty(owner, prop, Object.assign({ configurable: true }, desc));
      return true;
    } catch (e) { return false; }
  }
  const ready = (fn) => {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', fn, { once: true }); else fn();
  };
  // Runs fn now, when the page is parsed and on every change for a while ("stay": always).
  function watch(fn, behavior) {
    const b = String(behavior || '');
    const run = () => { try { fn(); } catch (e) {} };
    run();
    ready(run);
    let timer = 0;
    const mo = new MutationObserver(() => { if (!timer) timer = setTimeout(() => { timer = 0; run(); }, 50); });
    const start = () => mo.observe(document.documentElement || document, { childList: true, subtree: true, attributes: b.includes('stay') });
    if (document.documentElement) start(); else ready(start);
    if (!b.includes('stay')) setTimeout(() => mo.disconnect(), 10000);
  }
  function walk(obj, path, cb) {
    // "a.b.[].c": [] / * = every item; cb(owner, key) for the last part.
    const parts = path.split('.');
    const go = (o, i) => {
      if (o === null || typeof o !== 'object') return;
      const p = parts[i];
      const keysOf = p === '[]' || p === '*' ? Object.keys(o) : [p];
      for (const k of keysOf) {
        if (!(k in o)) continue;
        if (i === parts.length - 1) cb(o, k); else go(o[k], i + 1);
      }
    };
    go(obj, 0);
  }
  const has = (obj, path) => { let f = false; walk(obj, path, () => { f = true; }); return f; };
  function prune(obj, prunePaths, needlePaths) {
    if (!obj || typeof obj !== 'object') return obj;
    const pp = String(prunePaths || '').split(/ +/).filter(Boolean);
    const np = String(needlePaths || '').split(/ +/).filter(Boolean);
    if (np.length && !np.every((p) => has(obj, p))) return obj;
    for (const p of pp) walk(obj, p, (o, k) => { try { delete o[k]; } catch (e) {} });
    return obj;
  }
  // "url:/ads/ method:POST" or just a needle for the address.
  function requestProps(s) {
    const out = {};
    s = String(s || '');
    if (s === '' || s === '*') return out;
    if (!/^\w+:/.test(s)) { out.url = pattern(s); return out; }
    for (const part of s.split(/\s+/)) {
      const i = part.indexOf(':');
      if (i > 0) out[part.slice(0, i)] = pattern(part.slice(i + 1));
    }
    return out;
  }
  const requestMatches = (props, req) => Object.keys(props).every((k) => props[k].test(req[k] == null ? '' : req[k]));

  // ---- the scriptlets ----
  const S = {};
  S['set-constant'] = (path, raw, how) => {
    if (!path) return;
    const c = constant(String(raw == null ? '' : raw), how);
    if (c.bad) return;
    chain(window, path, (owner, prop) => {
      define(owner, prop, { get() { return c.v; }, set() {} });
    });
  };
  S['abort-on-property-read'] = (path) => {
    if (!path) return;
    chain(window, path, (owner, prop) => define(owner, prop, { get: abort, set() {} }));
  };
  S['abort-on-property-write'] = (path) => {
    if (!path) return;
    chain(window, path, (owner, prop) => {
      if (Object.prototype.hasOwnProperty.call(owner, prop) && path.indexOf('.') < 0) { try { delete owner[prop]; } catch (e) {} }
      define(owner, prop, { get() { return undefined; }, set: abort });
    });
  };
  S['abort-on-stack-trace'] = (path, needle) => {
    if (!path) return;
    const n = pattern(needle);
    chain(window, path, (owner, prop) => {
      let v = owner[prop];
      const check = () => { if (n.test(new Error().stack || '')) abort(); };
      define(owner, prop, { get() { check(); return v; }, set(a) { check(); v = a; } });
    });
  };
  S['abort-current-script'] = (path, needle, context) => {
    if (!path) return;
    const n = pattern(needle);
    const ctx = context ? pattern(context) : null;
    const thisScript = document.currentScript;
    chain(window, path, (owner, prop) => {
      let v;
      try { v = owner[prop]; } catch (e) {}
      const check = () => {
        const e = document.currentScript;
        if (!(e instanceof HTMLScriptElement) || e === thisScript) return;
        if (ctx && !ctx.test(e.src || '')) return;
        // An outside script (src=...) has no text: only an empty needle matches it.
        if (n.test(e.src ? '' : e.textContent)) abort();
      };
      define(owner, prop, { get() { check(); return v; }, set(a) { check(); v = a; } });
    });
  };
  S['addEventListener-defuser'] = (type, needle) => {
    const t = pattern(type);
    const n = pattern(needle);
    const orig = EventTarget.prototype.addEventListener;
    EventTarget.prototype.addEventListener = new Proxy(orig, {
      apply(target, self, args) {
        if (t.test(args[0]) && n.test(fnText(args[1]))) return;
        return Reflect.apply(target, self, args);
      },
    });
  };
  const timerIf = (name) => (needle, delay) => {
    const n = pattern(needle);
    let d = delay == null ? '' : String(delay);
    const notD = d.startsWith('!');
    if (notD) d = d.slice(1);
    const dn = d === '' ? null : parseInt(d, 10);
    const orig = window[name];
    window[name] = new Proxy(orig, {
      apply(target, self, args) {
        const text = fnText(args[0]);
        const dOk = dn === null || ((args[1] | 0) === dn) !== notD;
        if (n.test(text) && dOk) args[0] = noop;
        return Reflect.apply(target, self, args);
      },
    });
  };
  S['no-setTimeout-if'] = timerIf('setTimeout');
  S['no-setInterval-if'] = timerIf('setInterval');
  const booster = (name, def) => (needle, delay, boost) => {
    const n = pattern(needle);
    const d = delay === undefined || delay === '' || delay === '*' ? (delay === '*' ? -1 : def) : parseInt(delay, 10);
    let b = parseFloat(boost);
    if (!(b >= 0.001 && b <= 50)) b = 0.05;
    const orig = window[name];
    window[name] = new Proxy(orig, {
      apply(target, self, args) {
        if ((d < 0 || (args[1] | 0) === d) && n.test(fnText(args[0]))) args[1] = (args[1] | 0) * b;
        return Reflect.apply(target, self, args);
      },
    });
  };
  S['nano-setInterval-booster'] = booster('setInterval', 1000);
  S['nano-setTimeout-booster'] = booster('setTimeout', 1000);
  S['window.open-defuser'] = (needle) => {
    const n = pattern(needle);
    const orig = window.open;
    window.open = new Proxy(orig, {
      apply(target, self, args) {
        if (!n.test(args[0] == null ? '' : args[0])) return Reflect.apply(target, self, args);
        // A pretend window, so the page doesn't notice.
        const fake = { closed: false, close() { this.closed = true; }, focus: noop, blur: noop, postMessage: noop, document: { write: noop, close: noop }, location: {} };
        return fake;
      },
    });
  };
  S['nowebrtc'] = () => {
    const Fake = function () { return { close: noop, createDataChannel: noop, createOffer: () => Promise.resolve(), setRemoteDescription: () => Promise.resolve(), addEventListener: noop, removeEventListener: noop }; };
    for (const k of ['RTCPeerConnection', 'webkitRTCPeerConnection']) if (window[k]) window[k] = Fake;
  };
  S['remove-node-text'] = (nodeName, needle) => {
    const nn = pattern(nodeName.startsWith('/') ? nodeName : '/^' + esc(nodeName) + '$/i');
    const n = pattern(needle);
    const check = (node) => {
      if (!nn.test(node.nodeName)) return;
      if (n.test(node.textContent)) { if (node.nodeType === 3) node.textContent = ''; else node.textContent = ''; }
    };
    const mo = new MutationObserver((list) => {
      for (const m of list) for (const node of m.addedNodes) {
        check(node);
        if (node.nodeType === 1 && node.querySelectorAll) node.querySelectorAll('script').forEach(check);
      }
    });
    mo.observe(document, { childList: true, subtree: true });
    ready(() => setTimeout(() => mo.disconnect(), 10000));
  };
  S['remove-attr'] = (attrs, selector, behavior) => {
    const list = String(attrs || '').split(/\s*\|\s*/).filter(Boolean);
    if (!list.length) return;
    const sel = selector || list.map((a) => '[' + a + ']').join(',');
    watch(() => document.querySelectorAll(sel).forEach((el) => list.forEach((a) => el.removeAttribute(a))), behavior);
  };
  S['remove-class'] = (classes, selector, behavior) => {
    const list = String(classes || '').split(/\s*\|\s*/).filter(Boolean);
    if (!list.length) return;
    const sel = selector || list.map((c) => '.' + CSS.escape(c)).join(',');
    watch(() => document.querySelectorAll(sel).forEach((el) => el.classList.remove(...list)), behavior);
  };
  S['no-fetch-if'] = (props, body) => {
    if (!window.fetch) return;
    const p = requestProps(props);
    const text = body === 'emptyObj' ? '{}' : body === 'emptyArr' ? '[]' : '';
    window.fetch = new Proxy(window.fetch, {
      apply(target, self, args) {
        let req = { url: '', method: 'GET' };
        try {
          const a = args[0];
          if (a instanceof Request) req = { url: a.url, method: a.method, mode: a.mode, body: '' };
          else req.url = String(a);
          if (args[1]) for (const k of ['method', 'mode', 'body', 'headers']) if (args[1][k] != null) req[k] = String(args[1][k]);
        } catch (e) {}
        if (!requestMatches(p, req)) return Reflect.apply(target, self, args);
        const r = new Response(text, { status: 200, statusText: 'OK', headers: { 'Content-Type': 'text/plain' } });
        try { Object.defineProperty(r, 'url', { value: req.url }); } catch (e) {}
        return Promise.resolve(r);
      },
    });
  };
  S['no-xhr-if'] = (props, directive) => {
    const p = requestProps(props);
    const X = XMLHttpRequest.prototype;
    const open = X.open;
    const send = X.send;
    const caught = new WeakSet();
    X.open = function (method, url) {
      if (requestMatches(p, { method: String(method), url: String(url) })) caught.add(this); else caught.delete(this);
      this.__acUrl = String(url);
      return open.apply(this, arguments);
    };
    X.send = function () {
      if (!caught.has(this)) return send.apply(this, arguments);
      const body = directive === 'true' ? 'x'.repeat(10) : '';
      const xhr = this;
      const fake = { readyState: 4, status: 200, statusText: 'OK', response: body, responseText: body, responseURL: xhr.__acUrl || '' };
      for (const k of Object.keys(fake)) try { Object.defineProperty(xhr, k, { value: fake[k], configurable: true }); } catch (e) {}
      setTimeout(() => {
        for (const t of ['readystatechange', 'load', 'loadend']) {
          try { xhr.dispatchEvent(new Event(t)); } catch (e) {}
        }
      }, 1);
    };
  };
  S['json-prune'] = (prunePaths, needlePaths) => {
    if (!prunePaths && !needlePaths) return;
    const parse = JSON.parse;
    JSON.parse = new Proxy(parse, { apply(target, self, args) { return prune(Reflect.apply(target, self, args), prunePaths, needlePaths); } });
    if (window.Response) {
      const json = Response.prototype.json;
      Response.prototype.json = new Proxy(json, { apply(target, self, args) { return Reflect.apply(target, self, args).then((o) => prune(o, prunePaths, needlePaths)); } });
    }
  };
  S['json-prune-fetch-response'] = (prunePaths, needlePaths, propsToMatch) => {
    if (!window.fetch) return;
    const p = requestProps(propsToMatch);
    window.fetch = new Proxy(window.fetch, {
      apply(target, self, args) {
        const url = args[0] instanceof Request ? args[0].url : String(args[0]);
        const res = Reflect.apply(target, self, args);
        if (!requestMatches(p, { url })) return res;
        return res.then((r) => r.clone().json().then((o) => {
          const out = new Response(JSON.stringify(prune(o, prunePaths, needlePaths)), { status: r.status, statusText: r.statusText, headers: r.headers });
          try { Object.defineProperty(out, 'url', { value: r.url }); } catch (e) {}
          return out;
        }).catch(() => r));
      },
    });
  };
  S['noeval'] = () => { window.eval = new Proxy(window.eval, { apply() {} }); };
  S['noeval-if'] = (needle) => {
    const n = pattern(needle);
    window.eval = new Proxy(window.eval, { apply(t, s, a) { if (n.test(a[0])) return; return Reflect.apply(t, s, a); } });
  };
  const SAFE_VALUES = /^(true|false|yes|no|y|n|ok|accept|accepted|reject|rejected|allow|allowed|deny|denied|on|off|0|1|-1|\d{1,5}|''|)$/i;
  S['set-cookie'] = (name, value, path) => {
    if (!name || !SAFE_VALUES.test(value || '')) return;
    const v = value === "''" ? '' : value;
    document.cookie = encodeURIComponent(name) + '=' + encodeURIComponent(v) + '; path=' + (path === 'none' ? location.pathname : '/') + '; max-age=31536000';
  };
  S['cookie-remover'] = (needle) => {
    const n = pattern(needle);
    const rm = () => {
      for (const c of document.cookie.split(';')) {
        const name = c.split('=')[0].trim();
        if (!name || !n.test(name)) continue;
        for (const d of ['', '; domain=' + location.hostname, '; domain=.' + location.hostname.replace(/^www\./, '')]) {
          document.cookie = name + '=; path=/; max-age=0' + d;
        }
      }
    };
    rm();
    window.addEventListener('beforeunload', rm);
  };
  const storage = (kind) => (key, value) => {
    if (!key) return;
    let v;
    switch (value) {
      case '$remove$': try { window[kind].removeItem(key); } catch (e) {} return;
      case 'emptyObj': v = '{}'; break;
      case 'emptyArr': v = '[]'; break;
      case 'emptyStr': case "''": case '': v = ''; break;
      default:
        if (!SAFE_VALUES.test(value) && value !== 'undefined' && value !== 'null') return;
        v = value;
    }
    try { window[kind].setItem(key, v); } catch (e) {}
  };
  S['set-local-storage-item'] = storage('localStorage');
  S['set-session-storage-item'] = storage('sessionStorage');
  // BlockAdBlock / FuckAdBlock: always "no ad blocker here".
  S['nobab'] = () => {
    const B = function () { this._nd = []; };
    B.prototype.check = function () { this._nd.forEach((f) => { try { f(); } catch (e) {} }); return true; };
    B.prototype.emitEvent = function () { return this; };
    B.prototype.clearEvent = noop;
    B.prototype.on = function (detected, f) { if (!detected) this.onNotDetected(f); return this; };
    B.prototype.onDetected = function () { return this; };
    B.prototype.onNotDetected = function (f) { if (typeof f === 'function') { this._nd.push(f); setTimeout(f, 1); } return this; };
    B.prototype.setOption = function () { return this; };
    B.prototype.options = {};
    const inst = new B();
    for (const k of ['BlockAdBlock', 'FuckAdBlock', 'SniffAdBlock']) define(window, k, { value: B, writable: false });
    for (const k of ['blockAdBlock', 'fuckAdBlock', 'sniffAdBlock']) define(window, k, { value: inst, writable: false });
  };
  S['popads-dummy'] = () => {
    define(window, 'PopAds', { get: abort, set() {} });
    define(window, 'popns', { get: abort, set() {} });
  };
  S['popads.net'] = () => {
    for (const k of ['_pop', 'PopAds', 'popns']) define(window, k, { get: abort, set() {} });
  };
  S['refresh-defuser'] = () => {
    ready(() => document.querySelectorAll('meta[http-equiv="refresh" i]').forEach((m) => m.remove()));
  };
  S['disable-newtab-links'] = () => {
    document.addEventListener('click', (e) => {
      const a = e.target && e.target.closest && e.target.closest('a[target]');
      if (a && a.target !== '_self') { e.preventDefault(); e.stopPropagation(); }
    }, true);
  };

  const ALIAS = {
    set: 'set-constant', aopr: 'abort-on-property-read', aopw: 'abort-on-property-write', aost: 'abort-on-stack-trace',
    acs: 'abort-current-script', acis: 'abort-current-script', 'abort-current-inline-script': 'abort-current-script',
    aeld: 'addEventListener-defuser', 'prevent-addEventListener': 'addEventListener-defuser',
    nostif: 'no-setTimeout-if', 'prevent-setTimeout': 'no-setTimeout-if', 'setTimeout-defuser': 'no-setTimeout-if',
    nosiif: 'no-setInterval-if', 'prevent-setInterval': 'no-setInterval-if', 'setInterval-defuser': 'no-setInterval-if',
    'nano-sib': 'nano-setInterval-booster', 'adjust-setInterval': 'nano-setInterval-booster',
    'nano-stb': 'nano-setTimeout-booster', 'adjust-setTimeout': 'nano-setTimeout-booster',
    nowoif: 'window.open-defuser', 'no-window-open-if': 'window.open-defuser', 'prevent-window-open': 'window.open-defuser',
    rmnt: 'remove-node-text', ra: 'remove-attr', rc: 'remove-class',
    'prevent-fetch': 'no-fetch-if', 'prevent-xhr': 'no-xhr-if', 'prevent-eval-if': 'noeval-if',
    'remove-cookie': 'cookie-remover', 'bab-defuser': 'nobab', nofab: 'nobab', 'fuckadblock.js-3.2.0': 'nobab',
    'prevent-refresh': 'refresh-defuser',
  };
  for (const i of on) {
    if (off.has(i)) continue;
    const call = D.calls[i];
    if (!call) continue;
    let name = String(call[0]).replace(/\.js$/, '');
    name = ALIAS[name] || name;
    const fn = S[name];
    if (!fn) continue;
    try { fn.apply(null, call.slice(1)); } catch (e) {}
  }
};
