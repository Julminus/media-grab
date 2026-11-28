#!/usr/bin/env bash
# Runs inside the emulator job. Exits 0 only if a non-empty mp4 shows up in Movies/MediaGrab.
set -u
mkdir -p smoke
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell "am start -n dev.julminus.mediagrab/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Look at this $URL'"
ok=1
for _ in $(seq 72); do # up to 6 minutes
  sleep 5
  if adb shell ls /sdcard/Movies/MediaGrab 2>/dev/null | grep -q '\.mp4'; then ok=0; break; fi
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml 2>/dev/null | grep -q 'Failed' && break
done
sleep 3
adb exec-out screencap -p > smoke/screen.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui.xml
adb shell ls -la /sdcard/Movies/MediaGrab | tee smoke/files.txt
adb shell 'for f in /sdcard/Movies/MediaGrab/*.mp4; do cat "$f"; break; done' > smoke/video.mp4 2>/dev/null
adb logcat -d > smoke/logcat.txt
grep -o 'text="[^"]*"' smoke/ui.xml
exit $ok
