#!/usr/bin/env bash
# Installs the APK on the running emulator, runs the self test and checks the floating cat,
# wallpaper, cover, game and screen saver. Saves screenshots + results in out/api-$1.
set -u
API="$1"; PKG=io.github.dev129.felineui; OUT="out/api-$API"; mkdir -p "$OUT"
fail=0
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
crashed() { adb logcat -d -b crash 2>/dev/null | grep -q "$PKG" || adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$PKG"; }

adb root >/dev/null 2>&1 || true; sleep 3; adb wait-for-device
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb logcat -c
APK=$(ls apk/*.apk | head -1)
adb install -r -g "$APK" | tee "$OUT/install.txt"
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow

echo "== self test"; adb shell am start -W -n $PKG/.SelfTestActivity; sleep 10
adb pull /sdcard/Android/data/$PKG/files/selftest "$OUT/selftest" >/dev/null || echo "pull failed"
cat "$OUT/selftest/results.txt" || true
grep -q "RESULT PASS" "$OUT/selftest/results.txt" 2>/dev/null || { echo "SELFTEST FAILED"; fail=1; }

echo "== floating cat (started from the app, like a real tap)"
adb shell am start -W -n $PKG/.MainActivity --ez start_cat true; sleep 4; shot app
adb shell input keyevent KEYCODE_HOME; sleep 5
adb shell dumpsys window windows > "$OUT/windows.txt"
if grep -q "$PKG" "$OUT/windows.txt" && adb shell dumpsys activity services $PKG | grep -q "CatOverlayService"; then echo "overlay window + service: OK"; else echo "OVERLAY MISSING"; fail=1; fi
shot home-with-cat; sleep 3; shot home-with-cat-2
adb shell dumpsys meminfo $PKG > "$OUT/meminfo.txt"; grep -E "TOTAL" "$OUT/meminfo.txt" | head -2

echo "== live wallpaper preview"
adb shell am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT $PKG/.CatWallpaperService; sleep 7; shot wallpaper-preview
adb shell input keyevent KEYCODE_BACK; sleep 1

echo "== cover"; adb shell am start -W -n $PKG/.CoverActivity; sleep 4; shot cover
adb shell input keyevent KEYCODE_BACK; sleep 1
echo "== game"; adb shell am start -W -n $PKG/.GameActivity; sleep 2; adb shell input tap 200 900; sleep 3; shot game
adb shell input keyevent KEYCODE_BACK; sleep 1

echo "== screen saver"
adb shell settings put secure screensaver_components $PKG/.CoverDream
adb shell am start -n com.android.systemui/.Somnambulator >/dev/null 2>&1; sleep 5; shot screensaver
adb shell input keyevent KEYCODE_WAKEUP; sleep 1

echo "== hide cat from the notification action path"
adb shell am startservice -n $PKG/.CatOverlayService -a io.github.dev129.felineui.STOP >/dev/null 2>&1 || adb shell am start-foreground-service -n $PKG/.CatOverlayService -a io.github.dev129.felineui.STOP
sleep 3
if adb shell dumpsys activity services $PKG | grep -q "ServiceRecord.*CatOverlayService"; then echo "STOP DID NOT STOP"; fail=1; else echo "stopped: OK"; fi

adb logcat -d > "$OUT/logcat.txt"
if crashed; then echo "APP CRASHED"; grep -B2 -A20 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60; fail=1; else echo "no crash: OK"; fi
echo "RESULT api $API: $([ $fail = 0 ] && echo PASS || echo FAIL)" | tee "$OUT/RESULT.txt"
exit $fail
