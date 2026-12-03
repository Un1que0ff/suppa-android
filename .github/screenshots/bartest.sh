#!/bin/bash
# Address bar test on the emulator: swipes on a long page, takes pictures, keeps the log.
set -u
OUT=out; mkdir -p $OUT
PKG=com.suppa.browser
a() { timeout "${T:-40}" adb "$@"; }
shot() { sleep "${2:-1}"; a exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
T=180 a install -r app.apk
a shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 12
a shell input keyevent KEYCODE_BACK; sleep 1
a shell am start -a android.intent.action.VIEW -d "https://en.m.wikipedia.org/wiki/Web_browser" -n $PKG/.MainActivity >/dev/null
sleep 12
shot 0-start
a logcat -c; a logcat -G 8M
a shell input swipe 540 1700 540 900 600; shot 1-after-swipe-up 1
a shell input swipe 540 1700 540 900 150; shot 2-after-fling-up 2
a shell input swipe 540 900 540 1300 600; shot 3-after-swipe-down 1
a shell input swipe 540 1700 540 1500 600; shot 4-small-up 1
a shell am start -a android.intent.action.VIEW -d "https://github.com/Un1que0ff/suppa-android/releases/tag/v0.4.2" -n $PKG/.MainActivity >/dev/null
sleep 12
shot 5-github
a shell input swipe 540 1700 540 900 600; shot 6-gh-swipe-up 1
a shell input swipe 540 1700 540 900 150; shot 7-gh-fling-up 2
a shell input swipe 540 900 540 1300 600; shot 8-gh-swipe-down 1
a logcat -d -s AndroidCraft:I > $OUT/log.txt; a logcat -d "*:E" | grep -iA25 "FATAL\|AndroidRuntime\|suppa" > $OUT/errors.txt; a logcat -d > $OUT/full.txt
cat $OUT/log.txt | tail -40
