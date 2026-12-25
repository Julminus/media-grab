#!/usr/bin/env bash
# Runs inside the emulator job. Exits 0 only if a non-empty mp4 shows up in Movies/MediaGrab.
set -u
mkdir -p smoke
adb install -r app/build/outputs/apk/debug/app-debug.apk
# The software-rendered emulator makes system apps (Pixel Launcher) ANR; keep their dialogs off the screenshots
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
# Clean status bar for screenshots (fixed clock, full battery, no notification icons)
adb shell settings put global sysui_demo_allowed 1
for cmd in "enter" "clock -e hhmm 0941" "battery -e level 100 -e plugged false" \
  "network -e wifi show -e level 4 -e mobile hide" "notifications -e visible false"; do
  adb shell am broadcast -a com.android.systemui.demo -e command $cmd >/dev/null
done
# Open the app normally first (home screenshot), then share the link into the running app
adb shell am start -n dev.julminus.mediagrab/.MainActivity
sleep 6
adb exec-out screencap -p > smoke/home.png
adb shell "am start -n dev.julminus.mediagrab/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Look at this $URL'"
ok=1
for i in $(seq 72); do # up to 6 minutes
  sleep 5
  [ "$i" -eq 4 ] && adb exec-out screencap -p > smoke/progress.png
  if adb shell ls /sdcard/Movies/MediaGrab 2>/dev/null | grep -q '\.mp4'; then ok=0; break; fi
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml 2>/dev/null | grep -q "Couldn't download" && break
done
sleep 3
adb exec-out screencap -p > smoke/screen.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui.xml
adb shell ls -la /sdcard/Movies/MediaGrab | tee smoke/files.txt
adb pull /sdcard/Movies/MediaGrab smoke/
adb logcat -d > smoke/logcat.txt
grep -o 'text="[^"]*"' smoke/ui.xml
# Dark theme (this also re-creates the activity, so the result must survive it)
adb shell cmd uimode night yes
sleep 5
adb exec-out screencap -p > smoke/screen-dark.png
adb shell cmd uimode night no
sleep 5
# The Instagram login screen should open (can't actually log in from CI; just capture it).
# The row can sit below the fold on small screens, so scroll to the bottom and look again.
read -r w h < <(adb shell wm size | grep -o '[0-9]\+x[0-9]\+' | tail -1 | tr x ' ')
adb shell input swipe $((w / 2)) $((h * 8 / 10)) $((w / 2)) $((h * 2 / 10)) 300
sleep 1
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-bottom.xml
read -r x1 y1 x2 y2 < <(grep -o 'text="Log in to Instagram"[^>]*' smoke/ui-bottom.xml | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
sleep 15
adb exec-out screencap -p > smoke/login.png
# Re-opening from Recents replays the old share intent; it must not start the download again
adb shell am force-stop dev.julminus.mediagrab
adb shell rm -f /sdcard/ui.xml
adb shell "am start -f 0x00100000 -n dev.julminus.mediagrab/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '$URL'"
sleep 8
adb exec-out screencap -p > smoke/recents.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-recents.xml
grep -q 'text="Download"' smoke/ui-recents.xml || { echo "FAIL: old share downloaded again from Recents"; ok=1; }
exit $ok
