#!/usr/bin/env python3
"""Patch modul decoder_ffmpeg Media3 agar APE, WavPack, dan WMA bisa didekode."""
import re, sys, pathlib

root = pathlib.Path(sys.argv[1]) / "libraries/decoder_ffmpeg/src/main"
java = root / "java/androidx/media3/decoder/ffmpeg"

def sub(path, pattern, repl):
    text = path.read_text()
    text, n = re.subn(pattern, repl, text, count=1)
    if n != 1:
        sys.exit(f"Patch gagal: {path.name}: {pattern}")
    path.write_text(text)

sub(java / "FfmpegLibrary.java", r"String getCodecName\(String mimeType\)\s*\{", lambda m: m.group(0) + """
    switch (mimeType) {
      case "audio/x-ape": return "ape";
      case "audio/x-wavpack": return "wavpack";
      case "audio/x-wma1": return "wmav1";
      case "audio/x-wma2": return "wmav2";
      case "audio/x-wmapro": return "wmapro";
      case "audio/x-wmalossless": return "wmalossless";
      default: break;
    }""")

sub(java / "FfmpegAudioDecoder.java",
    r"byte\[\] getExtraData\(\s*String mimeType,\s*List<byte\[\]> initializationData\)\s*\{",
    lambda m: m.group(0) + """
    if (mimeType.equals("audio/x-ape") || mimeType.startsWith("audio/x-wm")) {
      return initializationData.get(0);
    }""")

jni = root / "jni/ffmpeg_jni.cc"
# APE/WMA: 16 byte pertama extraData = channels, bits, sampleRate, blockAlign, bitRate (LE).
sub(jni, r"(?m)^(\s*)if \(extraData\) \{", lambda m: """  int headerSize = 0;
  if (extraData && (codec->id == AV_CODEC_ID_APE || codec->id == AV_CODEC_ID_WMAV1 ||
                    codec->id == AV_CODEC_ID_WMAV2 || codec->id == AV_CODEC_ID_WMAPRO ||
                    codec->id == AV_CODEC_ID_WMALOSSLESS)) {
    uint8_t h[16];
    env->GetByteArrayRegion(extraData, 0, 16, (jbyte*)h);
    auto le32 = [&h](int i) {
      return (int)((uint32_t)h[i] | (uint32_t)h[i + 1] << 8 | (uint32_t)h[i + 2] << 16 |
                   (uint32_t)h[i + 3] << 24);
    };
    av_channel_layout_default(&context->ch_layout, h[0] | h[1] << 8);
    context->bits_per_coded_sample = h[2] | h[3] << 8;
    context->sample_rate = le32(4);
    context->block_align = le32(8);
    context->bit_rate = le32(12);
    headerSize = 16;
  }
""" + m.group(0))
sub(jni, r"jsize size = env->GetArrayLength\(extraData\);",
    "jsize size = env->GetArrayLength(extraData) - headerSize;")
sub(jni, r"env->GetByteArrayRegion\(extraData, 0, size,",
    "env->GetByteArrayRegion(extraData, headerSize, size,")
# Satu paket APE menghasilkan banyak frame: setelah buffer diperbesar, lanjutkan di offset lama.
sub(jni, r"outputBuffer = growBuffer\(outputSize\);\s*if \(!outputBuffer\) \{[^}]*\}",
    lambda m: m.group(0) + "\n      outputBuffer += outSize;")

with open(root / "jni/CMakeLists.txt", "a") as f:
    f.write('\ntarget_link_options(ffmpegJNI PRIVATE "-Wl,-z,max-page-size=16384")\n')
print("Patch OK")
