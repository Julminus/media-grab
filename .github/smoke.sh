#!/usr/bin/env bash
# Runs inside the emulator job. Exits 0 only if every check below passes.
set -u
mkdir -p smoke
# Pages of tiny videos, served from this machine: the emulator sees it as 10.0.2.2
www=$(mktemp -d)
cp .github/fixtures/clip.mp4 "$www/"
echo '<title>One clip</title><video src="clip.mp4"></video>' > "$www/one.html" # for URL=http://10.0.2.2:8791/one.html
echo '<title>Same name</title><video src="clip.mp4"></video>' > "$www/same.html"
{
  echo '<title>Clip list</title>'
  for i in $(seq 22); do [ "$i" -eq 2 ] && f=gone.mp4 || f=clip.mp4; echo "<video src=\"$f?n=$i\"></video>"; done
} > "$www/list.html"
python3 -m http.server 8791 -d "$www" >/dev/null 2>&1 &
server=$!
adb install -r app/build/outputs/apk/release/app-release.apk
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
share() { # page name; waits for the result and leaves the screen's text in smoke/ui-<name>.xml
  adb shell "am start -n dev.julminus.mediagrab/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'http://10.0.2.2:8791/$1.html'"
  for _ in $(seq 48); do
    sleep 5
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > "smoke/ui-$1.xml"
    grep -q "Share video\|Couldn't download" "smoke/ui-$1.xml" && break
  done
  adb exec-out screencap -p > "smoke/$1.png"
  grep -o 'text="[^"]\+"' "smoke/ui-$1.xml"
}
count() { adb shell ls /sdcard/Movies/MediaGrab | grep -c "^$1"; }
# A long list stops at 20, and one missing video doesn't throw the other 19 away
share list
{ [ "$(count 'Clip list')" -eq 19 ] && grep -q "couldn't be downloaded" smoke/ui-list.xml; } ||
  { echo "FAIL: wanted 19 videos and a note, got $(count 'Clip list')"; ok=1; }
# Android stops numbering a repeated name after 32 files; every post by one Instagram user has the same title
# (yt-dlp calls the only video on this page "Same name (1)")
adb shell 'cd /sdcard/Movies/MediaGrab && echo x > "Same name (1).mp4" && for i in $(seq 31); do echo x > "Same name (1) ($i).mp4"; done'
share same
[ "$(count 'Same name')" -eq 33 ] || { echo "FAIL: 33rd video with one name wasn't saved"; ok=1; }
adb shell ls -la /sdcard/Movies/MediaGrab > smoke/files-all.txt
adb logcat -d > smoke/logcat-all.txt
kill $server
exit $ok
