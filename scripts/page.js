// AndroidCraft - runs at the start of every web page (and frame).
// Talks to AndroidCraft through window.suppaPage, which only answers for this page's
// own origin:
//   -> {t:'hello'}                       <- {t:'css', css}  site-specific ad hiding
//                                         <- {t:'proc', rules}  procedural hiding (uBlock's :has-text...)
//                                         <- {t:'pw_fill', items:[{user, pass}]}  saved passwords
//   -> {t:'pw_submit', user, pass}       a sign-in form was sent (AndroidCraft offers to save it)
//   <- {t:'blob', url, token, name}      -> {t:'blob_data', token, data, name}  download of a blob: link
//   -> {t:'own_touch'}                   this touch is the page's own (no pull to reload)
// Edit, then press Update in the browser.
(function () {
  if (window.__suppaPage || !window.suppaPage || /^suppa\./.test(location.hostname)) return;
  window.__suppaPage = true;
  var host = window.suppaPage;
  var send = function (m) { try { host.postMessage(JSON.stringify(m)); } catch (e) {} };

  function addStyle(css) {
    var s = document.createElement('style');
    s.textContent = css;
    (document.head || document.documentElement).appendChild(s);
  }

  // ---- procedural hiding rules (uBlock syntax: :has-text, :upward, :remove, :style...) ----
  var OPS = ['has-text', 'contains', 'upward', 'nth-ancestor', 'remove', 'style', 'min-text-length', 'matches-css',
    'matches-css-before', 'matches-css-after', 'matches-attr', 'matches-path', 'matches-media', 'remove-attr',
    'remove-class', 'watch-attr'];
  function textRe(a) {
    a = (a || '').trim();
    var m = /^\/(.+)\/([imsu]*)$/.exec(a);
    if (m) { try { return new RegExp(m[1], m[2]); } catch (e) { return null; } }
    if (/^".*"$/.test(a) || /^'.*'$/.test(a)) a = a.slice(1, -1);
    return new RegExp(a.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
  }
  // "base:op(arg):op(arg)" -> {base, ops:[[name, arg]]}, or null when it can't be read.
  function parseProc(sel) {
    var ops = [], base = null, i = 0, depth = 0, q = '';
    while (i < sel.length) {
      var c = sel[i];
      if (q) { if (c === '\\') i++; else if (c === q) q = ''; i++; continue; }
      if (c === '"' || c === "'") { q = c; i++; continue; }
      if (c === '(' || c === '[') depth++;
      else if (c === ')' || c === ']') depth--;
      else if (c === ':' && depth === 0) {
        var m = /^:([a-z-]+)\(/.exec(sel.slice(i));
        if (m && OPS.indexOf(m[1]) >= 0) {
          if (base === null) base = sel.slice(0, i).trim();
          // The argument, up to its closing bracket.
          var j = i + m[0].length, d = 1, qq = '';
          for (; j < sel.length; j++) {
            var cj = sel[j];
            if (qq) { if (cj === '\\') j++; else if (cj === qq) qq = ''; continue; }
            if (cj === '"' || cj === "'") qq = cj;
            else if (cj === '(') d++;
            else if (cj === ')' && --d === 0) break;
          }
          if (d !== 0) return null;
          ops.push([m[1], sel.slice(i + m[0].length, j)]);
          i = j + 1;
          // Only more operators may follow.
          if (i < sel.length && sel[i] !== ':') return null;
          continue;
        }
        if (base !== null) return null;
      }
      i++;
    }
    if (!base || !ops.length) return null;
    for (var k = 0; k < ops.length; k++) if (/:(has-text|contains|upward|remove|style|matches-|min-text)/.test(ops[k][1]) && ops[k][0] !== 'style') return null;
    try { document.querySelector(base); } catch (e) { return null; }
    return { base: base, ops: ops };
  }
  function runProc(r) {
    var els;
    try { els = Array.prototype.slice.call(document.querySelectorAll(r.base)); } catch (e) { return; }
    var action = ['hide'];
    for (var k = 0; k < r.ops.length && els.length; k++) {
      var op = r.ops[k][0], arg = r.ops[k][1], re, n;
      if (op === 'has-text' || op === 'contains') {
        re = textRe(arg); if (!re) return;
        els = els.filter(function (el) { return re.test(el.textContent); });
      } else if (op === 'min-text-length') {
        n = parseInt(arg, 10) || 0;
        els = els.filter(function (el) { return el.textContent.length >= n; });
      } else if (op === 'matches-css' || op === 'matches-css-before' || op === 'matches-css-after') {
        var pi = arg.indexOf(':');
        if (pi < 0) return;
        var prop = arg.slice(0, pi).trim(), raw = arg.slice(pi + 1).trim();
        var val = /^\/.*\/[imsu]*$/.test(raw) ? textRe(raw) : new RegExp('^' + raw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '$');
        if (!val) return;
        var pseudo = op === 'matches-css' ? null : '::' + op.slice(12);
        els = els.filter(function (el) { return val.test(getComputedStyle(el, pseudo).getPropertyValue(prop)); });
      } else if (op === 'matches-attr') {
        var eq = arg.indexOf('=');
        var an = textRe(eq < 0 ? arg : arg.slice(0, eq)), av = eq < 0 ? null : textRe(arg.slice(eq + 1));
        els = els.filter(function (el) {
          for (var a = 0; a < el.attributes.length; a++) {
            var at = el.attributes[a];
            if (an.test(at.name) && (!av || av.test(at.value))) return true;
          }
          return false;
        });
      } else if (op === 'matches-path') {
        re = textRe(arg);
        if (!re || !re.test(location.pathname + location.search)) return;
      } else if (op === 'matches-media') {
        try { if (!matchMedia(arg).matches) return; } catch (e) { return; }
      } else if (op === 'upward' || op === 'nth-ancestor') {
        n = /^\d+$/.test(arg.trim()) ? parseInt(arg, 10) : 0;
        els = els.map(function (el) {
          if (n) { for (var u = 0; u < n && el; u++) el = el.parentElement; return el; }
          return el.parentElement && el.parentElement.closest(arg);
        }).filter(Boolean);
      } else if (op === 'remove' || op === 'style' || op === 'remove-attr' || op === 'remove-class') {
        action = [op, arg];
      }
    }
    els.forEach(function (el) {
      if (action[0] === 'hide') el.style.setProperty('display', 'none', 'important');
      else if (action[0] === 'remove') el.remove();
      else if (action[0] === 'style') action[1].split(';').forEach(function (d) {
        var c = d.indexOf(':');
        if (c > 0) el.style.setProperty(d.slice(0, c).trim(), d.slice(c + 1).replace(/!important/, '').trim(), 'important');
      });
      else if (action[0] === 'remove-attr') action[1].split('|').forEach(function (a) { el.removeAttribute(a.trim()); });
      else if (action[0] === 'remove-class') action[1].split('|').forEach(function (a) { el.classList.remove(a.trim()); });
    });
  }
  function procedural(list) {
    var rules = [];
    (list || []).forEach(function (sel) {
      var r = parseProc(sel);
      if (!r) return;
      // Only a style for a plain selector: a style sheet does it.
      if (r.ops.length === 1 && r.ops[0][0] === 'style') {
        addStyle(r.base + '{' + r.ops[0][1].split(';').filter(function (d) { return d.trim(); }).map(function (d) { return d.replace(/!important/, '') + ' !important'; }).join(';') + '}');
        return;
      }
      rules.push(r);
    });
    if (!rules.length) return;
    var run = function () { rules.forEach(function (r) { try { runProc(r); } catch (e) {} }); };
    var timer = 0;
    var start = function () {
      run();
      new MutationObserver(function () { if (!timer) timer = setTimeout(function () { timer = 0; run(); }, 150); })
        .observe(document.documentElement, { childList: true, subtree: true, characterData: true });
    };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true }); else start();
  }

  // ---- passwords: fill in, and offer to save after signing in ----
  var creds = [];
  function visible(el) { return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length); }
  function userFieldFor(pw) {
    var list = Array.prototype.slice.call((pw.form || document).querySelectorAll('input'));
    var i = list.indexOf(pw);
    for (var k = i - 1; k >= 0; k--) {
      var t = (list[k].type || 'text').toLowerCase();
      if ((t === 'text' || t === 'email' || t === 'tel') && visible(list[k])) return list[k];
    }
    return null;
  }
  function setValue(el, v) {
    var proto = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
    proto.set.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }
  function fill() {
    if (!creds.length) return;
    var c = creds[0];
    document.querySelectorAll('input[type=password]').forEach(function (pw) {
      if (!visible(pw) || pw.value || pw.autocomplete === 'new-password') return;
      var u = userFieldFor(pw);
      if (u && !u.value && c.user) setValue(u, c.user);
      setValue(pw, c.pass);
    });
  }
  var lastSent = '';
  function capture(scope) {
    var pws = (scope || document).querySelectorAll('input[type=password]');
    for (var i = 0; i < pws.length; i++) {
      var pw = pws[i];
      if (!pw.value) continue;
      var u = userFieldFor(pw);
      var user = u ? u.value : '';
      var key = user + '\n' + pw.value;
      if (key === lastSent) return;
      lastSent = key;
      send({ t: 'pw_submit', user: user, pass: pw.value });
      return;
    }
  }
  document.addEventListener('submit', function (e) { capture(e.target); }, true);
  // Sign-in pages that never send a real form: the button next to the password.
  document.addEventListener('click', function (e) {
    var b = e.target.closest && e.target.closest('button, input[type=submit], [role=button]');
    if (b && document.querySelector('input[type=password]')) setTimeout(function () { capture(); }, 0);
  }, true);
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Enter' && e.target && e.target.type === 'password') capture();
  }, true);

  // ---- pull down to reload: only when the page itself does not use the touch ----
  // (an inner list that is scrolled down, a map, a game, overscroll-behavior: none...)
  if (window === window.top) {
    var vetoed = false;
    var scrolledUp = function (el) {
      // (the body counts too: some sites scroll it instead of the page)
      for (; el && el !== document.documentElement; el = el.parentElement) {
        if (el.scrollTop > 0) {
          var o = getComputedStyle(el).overflowY;
          if (o === 'auto' || o === 'scroll' || o === 'overlay') return true;
        }
      }
      return false;
    };
    var noPull = function () {
      var r = document.documentElement, b = document.body;
      var ob = function (el) { return el ? getComputedStyle(el).overscrollBehaviorY : ''; };
      return ob(r) === 'none' || ob(r) === 'contain' || ob(b) === 'none' || ob(b) === 'contain';
    };
    window.addEventListener('touchstart', function (e) {
      vetoed = false;
      if (e.touches.length > 1 || scrolledUp(e.target) || noPull()) { vetoed = true; send({ t: 'own_touch' }); }
    }, { capture: true, passive: true });
    // After the page's own handlers (this one is added first, on window, bubbling: it runs last).
    window.addEventListener('touchmove', function (e) {
      if (!vetoed && e.defaultPrevented) { vetoed = true; send({ t: 'own_touch' }); }
    }, { passive: true });
  }

  // ---- strong passwords for sign-up forms ----
  function strongPassword() {
    var sets = ['ABCDEFGHJKLMNPQRSTUVWXYZ', 'abcdefghijkmnopqrstuvwxyz', '23456789', '%$&#@!?*+-'];
    var all = sets.join(''), out = [], r = new Uint32Array(16);
    crypto.getRandomValues(r);
    for (var i = 0; i < 16; i++) out.push((i < 4 ? sets[i] : all)[r[i] % (i < 4 ? sets[i].length : all.length)]);
    for (var j = out.length - 1; j > 0; j--) { var k = r[j] % (j + 1); var t = out[j]; out[j] = out[k]; out[k] = t; }
    return out.join('');
  }
  var chip = null, chipFor = null;
  function hideChip() { if (chip) { chip.remove(); chip = null; chipFor = null; } }
  function placeChip() {
    if (!chip || !chipFor) return;
    var r = chipFor.getBoundingClientRect();
    chip.style.left = Math.max(4, r.left) + 'px';
    chip.style.top = (r.bottom + 4) + 'px';
  }
  function isNewPassword(el) {
    if (!el || el.tagName !== 'INPUT' || el.type !== 'password') return false;
    if (el.autocomplete === 'new-password') return true;
    // Two password fields in one form (password + repeat) = signing up.
    var f = el.form || document;
    return f.querySelectorAll('input[type=password]').length >= 2 && !el.value;
  }
  document.addEventListener('focusin', function (e) {
    var el = e.target;
    hideChip();
    if (!isNewPassword(el) || el.value) return;
    var pw = strongPassword();
    chip = document.createElement('div');
    chip.textContent = '🔑  Use a strong password: ' + pw;
    chipFor = el;
    chip.style.cssText = 'all:initial;position:fixed;z-index:2147483647;' +
      'max-width:calc(100vw - 8px);box-sizing:border-box;padding:9px 12px;border-radius:10px;background:#1f1f1f;color:#ececec;' +
      'font:500 14px system-ui,sans-serif;box-shadow:0 4px 16px rgba(0,0,0,.35);white-space:nowrap;overflow:hidden;text-overflow:ellipsis';
    chip.addEventListener('mousedown', function (ev) { ev.preventDefault(); });
    chip.addEventListener('click', function (ev) {
      ev.preventDefault();
      var f = el.form || document;
      f.querySelectorAll('input[type=password]').forEach(function (p) { if (!p.value || p === el) setValue(p, pw); });
      hideChip();
    });
    document.documentElement.appendChild(chip);
    placeChip();
  }, true);
  document.addEventListener('focusout', function () { setTimeout(hideChip, 200); }, true);
  // The field moves (the keyboard opens, the page scrolls): the offer moves with it.
  window.addEventListener('scroll', placeChip, { passive: true });
  window.addEventListener('resize', placeChip);

  // ---- downloads of blob: links ----
  function blobDownload(m) {
    fetch(m.url).then(function (r) { return r.blob(); }).then(function (b) {
      var fr = new FileReader();
      fr.onload = function () { send({ t: 'blob_data', token: m.token, data: fr.result, name: m.name }); };
      fr.readAsDataURL(b);
    }).catch(function () { send({ t: 'blob_data', token: m.token, data: '', name: m.name }); });
  }

  host.addEventListener('message', function (e) {
    var m;
    try { m = JSON.parse(e.data); } catch (x) { return; }
    if (m.t === 'css') {
      if (document.documentElement) addStyle(m.css);
      else document.addEventListener('DOMContentLoaded', function () { addStyle(m.css); });
    } else if (m.t === 'proc') {
      procedural(m.rules);
    } else if (m.t === 'pw_fill') {
      creds = m.items || [];
      fill();
      document.addEventListener('DOMContentLoaded', fill);
      // Sign-in forms drawn later by the page's own scripts.
      var n = 0;
      var t = setInterval(function () { fill(); if (++n > 20) clearInterval(t); }, 500);
    } else if (m.t === 'blob') {
      blobDownload(m);
    }
  });
  send({ t: 'hello' });
})();
