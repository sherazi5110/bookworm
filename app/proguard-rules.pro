# The voice engine and the text recogniser are called from native code by these names.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
# Reading PDF text: only locked files would need these, and those are read as pictures instead.
-dontwarn org.bouncycastle.**
-dontwarn com.gemalto.jp2.**
-keep class com.tom_roush.pdfbox.pdmodel.font.encoding.** { *; }
