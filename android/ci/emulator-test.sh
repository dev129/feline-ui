#!/usr/bin/env bash
# Installs the APK on the running emulator, runs the self test and checks the floating cat,
# wallpaper, cover, game and screen saver. Saves screenshots + results in out/api-$1.
set -u
API="$1"; PKG=io.github.dev129.felineui; OUT="out/api-$API"; mkdir -p "$OUT"
fail=0
shot() { timeout 30 adb exec-out screencap -p > "$OUT/$1.png"; }
A() { timeout 60 adb "$@"; }   # never let one step hang the run
crashed() { adb logcat -d -b crash 2>/dev/null | grep -q "$PKG" || adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$PKG"; }

echo "== boot"; A root >/dev/null 2>&1 || true; sleep 5; timeout 120 adb wait-for-device; A shell getprop sys.boot_completed
A shell settings put global window_animation_scale 0; A shell settings put global transition_animation_scale 0
A logcat -c
APK=$(ls apk/*.apk | head -1)
A install -r -g "$APK" | tee "$OUT/install.txt"
A shell appops set $PKG SYSTEM_ALERT_WINDOW allow

echo "== self test"; A shell am start -W -n $PKG/.SelfTestActivity; sleep 10
A pull /sdcard/Android/data/$PKG/files/selftest "$OUT/selftest" >/dev/null || echo "pull failed"
cat "$OUT/selftest/results.txt" || true
grep -q "RESULT PASS" "$OUT/selftest/results.txt" 2>/dev/null || { echo "SELFTEST FAILED"; fail=1; }

echo "== light and dark mode (Android 10+ has a system dark mode)"
for m in no yes; do
  if A shell cmd uimode night $m >/dev/null 2>&1; then
    n=$([ $m = yes ] && echo dark || echo light); sleep 2
    A shell am start -W -n $PKG/.SelfTestActivity >/dev/null; sleep 6
    A pull /sdcard/Android/data/$PKG/files/selftest/widget-layout-$n.png "$OUT/widget-$n.png" >/dev/null 2>&1
    A shell am start -W -n $PKG/.MainActivity; sleep 3; shot app-$n
    for k in 2 3; do A shell input swipe 160 560 160 130 900; sleep 2; shot app-$n-$k; done
    A shell input keyevent KEYCODE_BACK; sleep 1
    A shell am start -W -n $PKG/.StudioActivity; sleep 4; shot studio-$n
    for k in 2 3 4; do A shell input swipe 160 560 160 300 900; sleep 2; shot studio-$n-$k; done
    A shell input keyevent KEYCODE_BACK; sleep 1
    A shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $PKG/.CatWallpaperService; sleep 6; shot wallpaper-$n
    A shell input keyevent KEYCODE_BACK; sleep 1
  else echo "no system dark mode on API $API"; fi
done
A shell cmd uimode night no >/dev/null 2>&1

echo "== floating cat (started from the app, like a real tap)"
A shell am start -W -n $PKG/.MainActivity --ez start_cat true; sleep 4; shot app
A shell input keyevent KEYCODE_HOME; sleep 5
A shell dumpsys window windows > "$OUT/windows.txt"
if grep -q "$PKG" "$OUT/windows.txt" && A shell dumpsys activity services $PKG | grep -q "CatOverlayService"; then echo "overlay window + service: OK"; else echo "OVERLAY MISSING"; fail=1; fi
shot home-with-cat; sleep 3; shot home-with-cat-2
if A shell cmd uimode night yes >/dev/null 2>&1; then sleep 4; shot home-with-cat-dark; A shell cmd uimode night no >/dev/null 2>&1; sleep 2; fi
A shell dumpsys meminfo $PKG > "$OUT/meminfo.txt"; grep -E "TOTAL" "$OUT/meminfo.txt" | head -2

echo "== live wallpaper preview"
A shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $PKG/.CatWallpaperService; sleep 7; shot wallpaper-preview
A shell input keyevent KEYCODE_BACK; sleep 1

echo "== cover"; A shell am start -W -n $PKG/.CoverActivity; sleep 4; shot cover
A shell input keyevent KEYCODE_BACK; sleep 1
echo "== game"; A shell am start -W -n $PKG/.GameActivity; sleep 2; A shell input tap 200 400; sleep 3; shot game
A shell input keyevent KEYCODE_BACK; sleep 1

echo "== screen saver"
A shell settings put secure screensaver_components $PKG/.CoverDream
A shell am start -n com.android.systemui/.Somnambulator >/dev/null 2>&1; sleep 5; shot screensaver
A shell input keyevent KEYCODE_WAKEUP; sleep 1

echo "== charging cover: screen off (like AOD), then the charger goes in"
A shell am start -W -n $PKG/.SelfTestActivity --ez charge_cover true >/dev/null; sleep 3
A shell input keyevent KEYCODE_HOME; sleep 1
if A shell dumpsys activity services $PKG | grep -q "ChargeWatchService"; then echo "charge watcher running: OK"; else echo "CHARGE WATCHER MISSING"; fail=1; fi
A shell dumpsys battery unplug; A shell dumpsys battery set level 64; sleep 1
A shell input keyevent KEYCODE_SLEEP; sleep 3
A shell dumpsys power | grep -E "mWakefulness=" | head -1
A shell dumpsys battery set ac 1; sleep 8
A shell dumpsys power | grep -E "mWakefulness=" | head -1 | tee "$OUT/wake-after-plug.txt"
A shell dumpsys activity activities > "$OUT/activities-plugged.txt"
if grep -E "mResumedActivity|topResumedActivity|ResumedActivity" "$OUT/activities-plugged.txt" | grep -q "CoverActivity"; then echo "cover opened on plug-in from screen off: OK"; else echo "COVER DID NOT OPEN ON PLUG-IN"; fail=1; fi
grep -q "Awake" "$OUT/wake-after-plug.txt" && echo "screen turned on: OK" || { echo "SCREEN DID NOT TURN ON"; fail=1; }
shot charging-cover-eating
A shell dumpsys battery set level 100; sleep 12; shot charging-cover-full
A shell dumpsys battery set ac 0; sleep 4
A shell dumpsys activity activities > "$OUT/activities-unplugged.txt"
if grep -E "mResumedActivity|topResumedActivity|ResumedActivity" "$OUT/activities-unplugged.txt" | grep -q "CoverActivity"; then echo "COVER STILL OPEN AFTER UNPLUG"; fail=1; else echo "cover closed on unplug: OK"; fi
A shell dumpsys battery reset
A shell input keyevent KEYCODE_WAKEUP; sleep 1; A shell wm dismiss-keyguard >/dev/null 2>&1; sleep 1
A shell am start -W -n $PKG/.SelfTestActivity --ez charge_cover false >/dev/null; sleep 2

echo "== hide cat from the notification action path"
A shell am startservice -n $PKG/.CatOverlayService -a io.github.dev129.felineui.STOP >/dev/null 2>&1 || A shell am start-foreground-service -n $PKG/.CatOverlayService -a io.github.dev129.felineui.STOP
sleep 3
if A shell dumpsys activity services $PKG | grep -q "ServiceRecord.*CatOverlayService"; then echo "STOP DID NOT STOP"; fail=1; else echo "stopped: OK"; fi

A logcat -d > "$OUT/logcat.txt"
if crashed; then echo "APP CRASHED"; grep -B2 -A20 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60; fail=1; else echo "no crash: OK"; fi
echo "RESULT api $API: $([ $fail = 0 ] && echo PASS || echo FAIL)" | tee "$OUT/RESULT.txt"
exit $fail
