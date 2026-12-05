#!/usr/bin/env bash
set -euo pipefail
tools="$ANDROID_HOME/build-tools/35.0.0"
work="$(mktemp -d)"
keytool -genkeypair -noprompt -keystore "$work/smoke.p12" -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Prueba de arranque"
"$tools/apksigner" sign --ks "$work/smoke.p12" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --out "$work/release.apk" app/build/outputs/apk/release/app-release-unsigned.apk
adb install -r "$work/release.apk"
adb shell am start -W -n co.cuentasclaras.app/.MainActivity
for attempt in {1..10}; do
  adb shell uiautomator dump /sdcard/cc-window.xml >/dev/null
  if adb shell cat /sdcard/cc-window.xml | grep -F 'Semestre 1' >/dev/null; then
    echo "La variante release abrió el semestre en la pantalla nativa."
    adb shell cat /sdcard/cc-window.xml > "$work/home.xml"
    point=$(python3 - "$work/home.xml" <<'PY'
import re, sys, xml.etree.ElementTree as xml
node = next(n for n in xml.parse(sys.argv[1]).iter("node") if n.get("content-desc") == "Ajustes generales")
x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
print((x1+x2)//2, (y1+y2)//2)
PY
)
    adb shell input tap $point
    adb shell uiautomator dump /sdcard/cc-window.xml >/dev/null
    adb shell cat /sdcard/cc-window.xml | grep -F 'Copias de seguridad' >/dev/null
    exit 0
  fi
  sleep 1
done
adb logcat -b crash -d
exit 1
