# The voice engine and the text recogniser are called from native code by these names.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
# Reading PDF text: only locked files would need these, and those are read as pictures instead.
-dontwarn org.bouncycastle.**
-dontwarn com.gemalto.jp2.**
-keep class com.tom_roush.pdfbox.pdmodel.font.encoding.** { *; }
# Opening RAR and 7Z comics: kinds of packing that comics do not use, and a logger that is not there.
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn org.slf4j.**
# The code is open, so names stay as they are: a report of a crash can be read by anyone.
-dontobfuscate
