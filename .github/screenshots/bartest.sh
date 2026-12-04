#!/bin/bash
# Address bar test on the emulator: repeated swipes up on a long page, pictures and the log.
set -u
OUT=out; mkdir -p $OUT
PKG=com.suppa.browser
a() { timeout "${T:-40}" adb "$@"; }
shot() { sleep "${2:-1}"; a exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
T=180 a install -r app.apk
a shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 12
a shell input keyevent KEYCODE_BACK; sleep 1
a shell am start -a android.intent.action.VIEW -d "https://github.com/Un1que0ff/suppa-android/releases/tag/v0.4.3" -n $PKG/.MainActivity >/dev/null
sleep 15
shot 00-start
a logcat -c
for i in 1 2 3 4 5 6; do a shell input swipe 540 1800 540 1100 250; shot "0${i}-quick-up" 0.6; done
for i in 1 2 3; do a shell input swipe 540 1800 540 1000 700; shot "1${i}-slow-up" 0.8; done
a shell input swipe 540 1000 540 1500 500; shot 20-down 0.8
a logcat -d -s AndroidCraft:I > $OUT/log.txt
a logcat -d > $OUT/full.txt
tail -40 $OUT/log.txt
