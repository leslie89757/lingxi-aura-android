#!/usr/bin/env bash
set -euo pipefail

PROJ_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -n "${JDK_HOME:-}" ]; then
  JDK="$JDK_HOME"
elif [ -n "${JAVA_HOME:-}" ]; then
  JDK="$JAVA_HOME"
elif [ -x "/usr/libexec/java_home" ] && /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
  JDK="$(/usr/libexec/java_home -v 17)"
elif [ -d "$HOME/envSetting/tools/jdk17/amazon-corretto-17.jdk/Contents/Home" ]; then
  JDK="$HOME/envSetting/tools/jdk17/amazon-corretto-17.jdk/Contents/Home"
else
  echo "ERROR: Please set JAVA_HOME or JDK_HOME to JDK 17+" >&2
  exit 1
fi
export JAVA_HOME="$JDK"
export PATH="$JDK/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
BT="${BUILD_TOOLS_DIR:-$SDK/build-tools/35.0.0}"
PLATFORM="${ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
LLAMA_DIR="${LLAMA_DIR:-$PROJ_DIR/third_party/llama-android}"
if [ ! -f "$LLAMA_DIR/bin/llama-server" ]; then
  echo "ERROR: llama-server Android arm64 binaries not found at: $LLAMA_DIR" >&2
  echo "Download official llama-b*-bin-android-arm64-snapdragon.tar.gz from https://github.com/ggml-org/llama.cpp/releases and set LLAMA_DIR=/path/to/extracted/dir" >&2
  exit 1
fi

BUILD="$PROJ_DIR/build"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/dex" "$BUILD/apk/lib/arm64-v8a" "$BUILD/res_flat"

# 1. Generate clean 192x192 PNG launcher icon if missing
mkdir -p "$PROJ_DIR/res/mipmap-xxxhdpi"
python3 - "$PROJ_DIR/res/mipmap-xxxhdpi/ic_launcher.png" << 'PY'
import sys, struct, zlib
w, h = 192, 192
rows = []
for y in range(h):
    row = bytearray([0])
    for x in range(w):
        dx, dy = x - w/2, y - h/2
        dist = (dx*dx + dy*dy) ** 0.5
        # Dark rounded gradient background with glowing blue ring & core
        r = int(15 + 20 * (y / h))
        g = int(23 + 35 * (y / h))
        b = int(42 + 70 * (y / h))
        if 42 <= dist <= 56:
            r, g, b = 59, 130, 246
        elif dist < 24:
            r, g, b = 96, 165, 250
        row.extend([r, g, b, 255])
    rows.append(bytes(row))
raw = b"".join(rows)
def chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
PY

# 2. Compile resources & link base APK with aapt2
"$BT/aapt2" compile --dir "$PROJ_DIR/res" -o "$BUILD/res.zip"
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$PROJ_DIR/AndroidManifest.xml" \
  -A "$PROJ_DIR/assets" \
  --java "$BUILD/gen" \
  -o "$BUILD/base.apk" \
  "$BUILD/res.zip"

# 3. Compile Java sources -> DEX
"$JDK/bin/javac" --release 11 -cp "$PLATFORM" -d "$BUILD/obj" \
  $(find "$PROJ_DIR/src" -name '*.java') \
  "$BUILD/gen/com/guzq/minicpm/R.java"

"$BT/d8" --min-api 28 --lib "$PLATFORM" --output "$BUILD/dex" \
  $(find "$BUILD/obj" -name '*.class')

# 4. Stage native libs (llama-server executable renamed to libllama_server.so)
cp "$LLAMA_DIR/bin/llama-server" "$BUILD/apk/lib/arm64-v8a/libllama_server.so"
for lib in \
  libllama-server-impl.so \
  libllama-common.so \
  libmtmd.so \
  libllama.so \
  libggml.so \
  libggml-cpu.so \
  libggml-rpc.so \
  libggml-opencl.so \
  libggml-hexagon.so \
  libggml-base.so; do
  cp "$LLAMA_DIR/lib/$lib" "$BUILD/apk/lib/arm64-v8a/$lib"
done

# 5. Merge classes.dex + lib/ into APK, align & sign
cp "$BUILD/base.apk" "$BUILD/unaligned.apk"
(cd "$BUILD/dex" && zip -q -u "$BUILD/unaligned.apk" classes.dex)
(cd "$BUILD/apk" && zip -q -0 -r "$BUILD/unaligned.apk" lib)

"$BT/zipalign" -f 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

KEYSTORE="$PROJ_DIR/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  "$JDK/bin/keytool" -genkeypair -v -keystore "$KEYSTORE" \
    -storepass android -alias androiddebugkey -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MiniCPM,O=Guzq,C=CN" >/dev/null 2>&1
fi

OUT_APK="$PROJ_DIR/MiniCPM-Offline-v1.0.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT_APK" "$BUILD/aligned.apk"

ls -lh "$OUT_APK"
echo "BUILD_OK: $OUT_APK"
