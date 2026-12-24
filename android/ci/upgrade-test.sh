#!/usr/bin/env bash
# Upgrade test: installs the previous release, uses it, then installs the new APK OVER it
# (no uninstall), the way people update. Fails on a package conflict, on lost settings,
# on a versionCode that didn't go up, or on a crash after the update.
#   bash android/ci/upgrade-test.sh <api> <old.apk> <new.apk>
set -u
API="$1"; OLD="$2"; NEW="$3"; PKG=io.github.dev129.felineui; OUT="out/upgrade-api-$API"; mkdir -p "$OUT"
A() { timeout 90 adb "$@"; }
fail() { echo "UPGRADE TEST FAILED: $*"; echo "RESULT FAIL" > "$OUT/result.txt"; exit 1; }
prefs() { A shell "cat /data/data/$PKG/shared_prefs/feline.xml" 2>/dev/null | tr -d '\r'; }
ver() { A shell dumpsys package $PKG | tr -d '\r' | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1; }
first() { A shell dumpsys package $PKG | tr -d '\r' | sed -n 's/.*firstInstallTime=\(.*\)/\1/p' | head -1; }

A root >/dev/null 2>&1 || true; sleep 5; timeout 120 adb wait-for-device
[ "$(A shell id -u | tr -d '\r')" = "0" ] || fail "adb root is needed to read the app's settings"
A uninstall $PKG >/dev/null 2>&1 || true

echo "== 1. install the previous release"
A install -g "$OLD" | tee "$OUT/install-old.txt"; grep -q Success "$OUT/install-old.txt" || fail "old APK did not install"
A shell appops set $PKG SYSTEM_ALERT_WINDOW allow
old_code=$(ver); old_first=$(first); echo "old versionCode=$old_code"
echo "== 2. use it (self test saves settings), then close it"
A shell am start -W -n $PKG/.SelfTestActivity >/dev/null; sleep 12
A shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
A shell am force-stop $PKG; sleep 1
before=$(prefs); echo "$before" > "$OUT/prefs-before.xml"
[ -n "$before" ] || fail "old version saved no settings, nothing to compare"
grep -o '<[a-z]* name="[a-z_]*"' "$OUT/prefs-before.xml" | head -20

echo "== 3. install the new APK over it (adb install -r, no uninstall)"
A logcat -c
A install -r -g "$NEW" 2>&1 | tee "$OUT/install-new.txt"
grep -qE "INSTALL_FAILED|UPDATE_INCOMPATIBLE|signatures do not match|conflict" "$OUT/install-new.txt" && fail "package conflict on update"
grep -q Success "$OUT/install-new.txt" || fail "update did not install"
new_code=$(ver); echo "new versionCode=$new_code"
[ "$new_code" -gt "$old_code" ] || fail "versionCode did not go up ($old_code -> $new_code)"
[ "$(first)" = "$old_first" ] || fail "app was reinstalled, not updated (first install time changed)"
after=$(prefs); echo "$after" > "$OUT/prefs-after.xml"
[ "$before" = "$after" ] || fail "settings changed during the update"
echo "settings kept: OK"

echo "== 4. open the updated app"
A shell am start -W -n $PKG/.MainActivity; sleep 5
timeout 30 adb exec-out screencap -p > "$OUT/after-update.png"
A shell am start -W -n $PKG/.StudioActivity; sleep 4
timeout 30 adb exec-out screencap -p > "$OUT/after-update-studio.png"
if adb logcat -d -b crash 2>/dev/null | grep -q "$PKG" || adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$PKG"; then fail "crash after update"; fi
for k in breed look accent voice; do
  b=$(grep -o "name=\"$k\" value=\"[^\"]*\"" "$OUT/prefs-before.xml"); a=$(prefs | grep -o "name=\"$k\" value=\"[^\"]*\"")
  [ "$b" = "$a" ] || fail "setting $k lost after opening the app ($b -> $a)"
done
echo "RESULT PASS" | tee "$OUT/result.txt"
echo "upgrade $old_code -> $new_code on API $API: PASS"
