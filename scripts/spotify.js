// AndroidCraft - Spotify ad blocker for the web player (open.spotify.com).
// Settings -> Privacy -> Ad blocker -> Spotify (on by default, with the ad blocker).
//  * AndroidCraft's filter rules block Spotify's ad requests (filter_lists.rs);
//  * an audio or video ad that still plays is muted, sped up to its end and
//    skipped, then your sound comes back;
//  * ad banners and "Upgrade to Premium" boxes in the player are hidden.
// Which parts of the page show an ad (Spotify's own data-testid names and
// "Advertisement" labels) we learned from two MIT-licensed projects:
// Spotify Ad Skipper by devycx (based on simonwep's original,
// https://github.com/devycx/spotify-ad-skipper) and Spotify Ad Shield by
// Yasmanth Vemula (https://github.com/YASMANTH-VEMALA/spotify-ad-blocker).
// This is AndroidCraft's own code. Edit, then reload the page.
(function () {
  if (window.__bcSpotify) return;
  window.__bcSpotify = true;
  if (location.hostname !== 'open.spotify.com' || window.top !== window) return;

  // Spotify plays through <audio>/<video> elements it may never put in the
  // page: they are noted when they start playing.
  const media = new Set();
  try {
    const play = HTMLMediaElement.prototype.play;
    HTMLMediaElement.prototype.play = function () {
      media.add(this);
      return play.apply(this, arguments);
    };
  } catch (e) {}
  const allMedia = () => {
    for (const el of document.querySelectorAll('audio, video')) media.add(el);
    return [...media];
  };

  // Ad banners and upsells (hidden with CSS; the player's layout stays intact).
  const HIDE = [
    '[data-testid="ad-banner"]', '[data-testid="top-bar-ad"]', '[data-testid="leaderboard-ad"]',
    '[data-testid="billboard-ad"]', '[data-testid="companion-ad"]', '[data-testid="ad-iframe"]',
    '[data-testid="premium-upsell-banner"]', '[data-testid="home-upsell-banner"]',
    '[data-testid="video-player-ad-overlay"]', '.video-ad-overlay',
  ];
  const addCss = () => {
    const root = document.head || document.documentElement;
    if (!root) return false;
    const s = document.createElement('style');
    s.id = 'bc-spotify';
    s.textContent = HIDE.join(',\n') + '{display:none!important}';
    root.appendChild(s);
    return true;
  };
  if (!addCss()) document.addEventListener('readystatechange', addCss, { once: true });

  const AD_TEXT = /^(advertisement|sponsored|spotify\s*ad|anuncio|publicidad|werbung|anzeige|реклама|广告|廣告)$/i;
  const AD_LINK = /^\/(ad|ads|sponsored)(\/|$)/i;
  // Is an ad playing? (the "now playing" part of the player says so)
  function adPlaying() {
    if (document.querySelector('[data-testid="context-item-info-ad-title"], [data-testid="context-item-info-ad-subtitle"], [data-testid="track-info-advertiser"], [data-testid="context-item-info-advertiser"], section[aria-label="Advertiser"]')) return true;
    const widget = document.querySelector('[data-testid="now-playing-widget"]');
    if (!widget) return false;
    if (/advert|реклам|werbung|anuncio|广告/i.test(widget.getAttribute('aria-label') || '')) return true;
    for (const el of widget.querySelectorAll('[data-testid="context-item-info-subtitles"], [data-testid="context-item-info-artist"], [data-testid="context-item-info-title"]')) {
      if (AD_TEXT.test((el.textContent || '').trim())) return true;
    }
    const a = widget.querySelector('[data-testid="context-item-info-title"] a[href], a[href]');
    return !!(a && AD_LINK.test(a.getAttribute('href') || ''));
  }

  let skipped = false;
  let saved = null; // per element: the listener's own sound and speed, put back after the ad
  function check() {
    const ad = adPlaying();
    if (ad) {
      if (!saved) saved = new Map();
      for (const el of allMedia()) {
        if (!saved.has(el)) saved.set(el, { muted: el.muted, rate: el.playbackRate > 4 ? 1 : el.playbackRate });
        el.muted = true;
        try { el.playbackRate = 16; } catch (e) {}
        if (isFinite(el.duration) && el.duration > 0 && el.currentTime < el.duration - 0.2) {
          try { el.currentTime = el.duration; } catch (e) {}
        }
      }
      // Skip, once per ad (never twice, or the song after it would go too).
      const next = document.querySelector('[data-testid="control-button-skip-forward"]');
      if (!skipped && next && !next.disabled && next.getAttribute('aria-disabled') !== 'true') {
        skipped = true;
        try { next.click(); } catch (e) {}
      }
    } else if (saved) {
      for (const [el, s] of saved) {
        el.muted = s.muted;
        try { el.playbackRate = s.rate; } catch (e) {}
      }
      saved = null;
      skipped = false;
    }
  }
  setInterval(check, 300);
})();
