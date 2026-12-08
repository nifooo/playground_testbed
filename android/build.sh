#!/usr/bin/env bash
# Baut die Android-App (APK) aus ../programmierspiel/index.html.
# Benötigt (Ubuntu): apt-get install aapt apksigner android-sdk-platform-23 dalvik-exchange zipalign openjdk-17-jdk
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/gen" dist

# Spiel in die App kopieren; Webfont durch lokale Datei ersetzen (offline lauffähig)
python3 - <<'PY'
import re
html = open('../programmierspiel/index.html', encoding='utf-8').read()
html = re.sub(r'<link rel="preconnect"[^>]*>\n?', '', html)
html = re.sub(r'<link href="https://fonts.googleapis.com[^>]*>',
  '<style>@font-face{font-family:"Baloo 2";font-weight:400 800;src:url(baloo2.woff2) format("woff2")}</style>', html)
open('assets/index.html', 'w', encoding='utf-8').write(html)
PY
# Bild für den Juhu-Screen (privat, nicht im Repository)
cp ../programmierspiel/maedchen.jpg assets/ 2>/dev/null || echo 'Hinweis: programmierspiel/maedchen.jpg fehlt'

[ -f res/mipmap-mdpi/ic_launcher.png ] || node make-icons.js

aapt package -f -m -J "$OUT/gen" -M AndroidManifest.xml -S res -I "$ANDROID_JAR"
javac -nowarn -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" \
  -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java') 2>&1 | grep -v 'warning: \[options\]' || true
dalvik-exchange --dex --output="$OUT/classes.dex" "$OUT/classes"
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$ANDROID_JAR" -F "$OUT/unsigned.apk"
(cd "$OUT" && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

KS=einhorn.keystore
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass einhorn -keypass einhorn -alias einhorn \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Einhorn-Weg" 2>/dev/null
apksigner sign --ks "$KS" --ks-pass pass:einhorn --key-pass pass:einhorn --out dist/einhorn-weg.apk "$OUT/aligned.apk"
apksigner verify dist/einhorn-weg.apk && ls -la dist/einhorn-weg.apk
