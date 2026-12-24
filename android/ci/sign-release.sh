#!/usr/bin/env bash
# Signs a Feline UI for Android build with the permanent key, outside GitHub.
# The key is kept privately by the maintainer and is NEVER committed or uploaded.
#   KEYSTORE=/path/feline-release.p12 PASSFILE=/path/storepass.txt bash android/ci/sign-release.sh 3.1.1
# Takes <ver>/Feline-UI-Android-<ver>-unsigned-ci.apk from the branch android-release-files (put there
# by the "Android app" workflow), signs it, checks the certificate against android/signing-cert.sha256
# and pushes <ver>/Feline-UI-Android-<ver>.apk to the same branch. Then run the
# "Android release gate" workflow: it runs the upgrade test and is the only thing that publishes.
set -euo pipefail
VER="$1"; HERE=$(cd "$(dirname "$0")" && pwd); W=$(mktemp -d)
ORIGIN=$(git -C "$HERE" remote get-url origin)
J=https://repo1.maven.org/maven2/com/android/tools/build/apksig/2.3.0/apksig-2.3.0.jar
APKSIG_SHA1=6ef7a58375aa68fb492b58edd97607bee8ee5c5c   # apksig-2.3.0.jar, checked against Maven Central's .sha1
if [ -f "${APKSIG_JAR:-}" ]; then cp "$APKSIG_JAR" "$W/apksig.jar"; else
  for i in 1 2 3 4; do curl -fsSL -o "$W/apksig.jar" "$J" && break; sleep 20; done; fi
[ "$(sha1sum "$W/apksig.jar" | cut -d' ' -f1)" = "$APKSIG_SHA1" ] || { echo "apksig checksum mismatch"; exit 1; }
javac -d "$W" -cp "$W/apksig.jar" "$HERE/Sign.java"
git clone -q --depth 1 -b android-release-files "$ORIGIN" "$W/rf"
IN="$W/rf/$VER/Feline-UI-Android-$VER-unsigned-ci.apk"; OUT="$W/rf/$VER/Feline-UI-Android-$VER.apk"
[ -f "$IN" ] || { echo "no CI build for $VER in android-release-files"; exit 1; }
java --add-exports java.base/sun.security.x509=ALL-UNNAMED --add-exports java.base/sun.security.pkcs=ALL-UNNAMED \
     --add-exports java.base/sun.security.util=ALL-UNNAMED -cp "$W/apksig.jar:$W" Sign "$KEYSTORE" "$PASSFILE" "$IN" "$OUT" | tee "$W/sign.txt"
grep -q "cert_sha256=$(cat "$HERE/../signing-cert.sha256")" "$W/sign.txt" || { echo "wrong key"; exit 1; }
rm "$IN"; sha256sum "$OUT" | cut -d' ' -f1 > "$OUT.sha256"
cd "$W/rf" && git add -A && git commit -qm "Feline UI for Android $VER signed with the permanent key" && git push -q origin android-release-files
echo "signed: $(cat "$OUT.sha256")  $VER/$(basename "$OUT")"
