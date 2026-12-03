#!/bin/bash
# Takes the README screenshots on an Android emulator (.github/workflows/screenshots.yml).
# Taps AndroidCraft's buttons by their names (uiautomator), so it keeps working
# when the layout moves. Every step saves its picture, and the screen's element
# dump when a button is not found (out/debug), so a failed step is easy to fix.
set -u
OUT=out
mkdir -p $OUT/debug
PKG=com.suppa.browser
# Every adb call has a time limit, and the script ends as soon as the emulator is gone
# (an adb call waiting for a device that crashed would wait forever).
a() { timeout "${T:-40}" adb "$@"; }
alive() { [ "$(timeout 10 adb get-state 2>/dev/null)" = device ] || { echo "emulator is gone - stopping"; exit 0; }; }
shot() { sleep "${2:-3}"; alive; a shell cmd statusbar collapse >/dev/null 2>&1; sleep 0.5; a exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
dump() { alive; a shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; a pull /sdcard/u.xml "$OUT/debug/u.xml" >/dev/null 2>&1; }
# Taps the first element whose text or description contains $1 (case-insensitive).
# $3 $4: where to tap when the dump does not show it (WebView content is not
# always in the dump), on the 1080x2400 pixel_6 screen.
tap() {
  dump
  local xy
  xy=$(python3 .github/screenshots/find.py "$OUT/debug/u.xml" "$1")
  if [ -z "$xy" ]; then
    echo "not found: $1"
    cp "$OUT/debug/u.xml" "$OUT/debug/missing-$(echo "$1" | tr -c 'a-zA-Z0-9' _).xml"
    a exec-out screencap -p > "$OUT/debug/missing-$(echo "$1" | tr -c 'a-zA-Z0-9' _).png"
    [ -n "${3:-}" ] || return 1
    echo "tapping $1 at $3 $4"
    xy="$3 $4"
  fi
  a shell input tap $xy
  sleep "${2:-2}"
}
# A short scroll up on the page: brings back the address bar if the page scrolled
# it away (46dp: less than pull-to-reload's 90dp).
bar() { alive; a shell input swipe 540 1200 540 1320 400; sleep 1; }
open_url() { alive; a shell am start -a android.intent.action.VIEW -d "$1" -n $PKG/.MainActivity >/dev/null; sleep "${2:-8}"; }

a shell settings put global window_animation_scale 0
a shell settings put global transition_animation_scale 0
a shell settings put global animator_duration_scale 0
a shell cmd uimode night yes
T=180 a install -r app.apk
a shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true

# First start: the start page (and the "default browser?" question, answered).
a shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 12
shot first-start 1
tap "Don't ask again" 2 825 1311 || a shell input keyevent KEYCODE_BACK
shot start 2

# A few pages in tabs.
open_url "https://en.wikipedia.org/wiki/Android_(operating_system)" 10
open_url "https://www.bbc.com/news" 10
open_url "https://github.com/Un1que0ff/BrowserCraft" 10
open_url "https://en.m.wikipedia.org/wiki/Web_browser" 12
bar; shot page 2

# The ≡ menu.
bar; tap "^menu" 2 1016 196 && shot menu 1 && { a shell input keyevent KEYCODE_BACK; sleep 1; }

# The tabs screen (the tabs button says how many tabs are open).
# (Its name is "4 tabs"; the star's "saved tabs bar" must not match.)
bar; tap "^[0-9]+ (incognito )?tabs$" 3 914 196 && shot tabs 1 && { a shell input keyevent KEYCODE_BACK; sleep 2; }

# Reader mode, from the menu (on a fresh tab: a Back too many would leave the app).
open_url "https://en.m.wikipedia.org/wiki/Web_browser" 12
bar; tap "^menu" 2 1016 196 && tap "Reader mode" 4 578 1393 && shot reader 1
a shell input keyevent KEYCODE_BACK; sleep 2

# A PDF in the tab.
open_url "https://mozilla.github.io/pdf.js/web/compressed.tracemonkey-pldi-09.pdf" 25
shot pdf 3
a logcat -d -t 600 > "$OUT/debug/logcat-pdf.txt" 2>/dev/null || true

# Settings: appearance (languages) and privacy (filter lists).
open_url "https://suppa.settings/" 8
shot settings 1
tap "Privacy" 3 124 504 && shot settings-privacy 1
tap "Browsing" 3 848 420 && shot settings-browsing 1

# Google with "Web only".
open_url "https://www.google.com/search?q=android+browser" 12
tap "Accept all" 4 || tap "Reject all" 4 || true
shot google 4

# The log, for problems on the device.
alive
a logcat -d > "$OUT/debug/logcat.txt" 2>/dev/null || true
ls -la $OUT
