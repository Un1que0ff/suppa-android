// AndroidCraft - runs at the start of every web page (and frame).
// Talks to AndroidCraft through window.suppaPage, which only answers for this page's
// own origin:
//   -> {t:'hello'}                       <- {t:'css', css}  site-specific ad hiding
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
