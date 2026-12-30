#!/usr/bin/env bash
# Menghasilkan app/ci-libs/media3-ffmpeg.aar. Butuh ANDROID_HOME dan NDK terpasang.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$(mktemp -d)"
NDK="$ANDROID_HOME/ndk/27.0.12077973"

git clone --depth 1 --branch 1.9.3 https://github.com/androidx/media.git "$WORK/media"
MODULE="$WORK/media/libraries/decoder_ffmpeg/src/main"
git clone --depth 1 --branch release/6.0 https://github.com/FFmpeg/FFmpeg.git "$MODULE/jni/ffmpeg"

DECODERS=(aac aac_latm ac3 eac3 dca mlp truehd mp3 flac alac vorbis opus amrnb amrwb
  pcm_alaw pcm_mulaw dsd_lsbf dsd_lsbf_planar dsd_msbf dsd_msbf_planar
  ape wavpack wmav1 wmav2 wmapro wmalossless)

(cd "$MODULE/jni" && ./build_ffmpeg.sh "$MODULE" "$NDK" linux-x86_64 23 "${DECODERS[@]}")
python3 "$ROOT/ffmpeg/patch.py" "$WORK/media"
echo "sdk.dir=$ANDROID_HOME" > "$WORK/media/local.properties"
(cd "$WORK/media" && ./gradlew :lib-decoder-ffmpeg:assembleRelease --no-daemon --stacktrace)

mkdir -p "$ROOT/app/ci-libs"
AAR="$(find "$WORK/media" -name '*ffmpeg*release.aar' | head -n 1)"
test -n "$AAR"
cp "$AAR" "$ROOT/app/ci-libs/media3-ffmpeg.aar"
