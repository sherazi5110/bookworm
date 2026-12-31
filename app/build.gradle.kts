import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The tests run on this computer, so they need the RAR reader built for it: with the C compiler that is here (set CC for another).
val hostRar = tasks.register<Exec>("hostRar") {
    val source = file("src/main/cpp"); val out = layout.buildDirectory.file("host/" + System.mapLibraryName("bookworm-rar")).get().asFile; val java = File(System.getProperty("java.home"), "include")
    val os = System.getProperty("os.name").lowercase().let { if ("mac" in it) "darwin" else if ("win" in it) "win32" else "linux" }
    inputs.dir(source); outputs.file(out)
    doFirst { out.parentFile.mkdirs() }
    commandLine(System.getenv("CC") ?: "cc", "-shared", "-fPIC", "-O2", "-I$java", "-I$java/$os", "-o", out.path, "$source/unrar_jni.c")
}

android {
    namespace = "app.bookworm"
    compileSdk = 36
    ndkVersion = "29.0.14206865"
    defaultConfig {
        applicationId = "app.bookworm"
        minSdk = 29
        targetSdk = 36
        versionCode = 17
        versionName = "0.2.2"
        ndk { abiFilters += "arm64-v8a" }
        // Where notes about problems go, for readers who allow it: "learn.url" in local.properties. Without it the app never asks and sends nothing.
        val own = Properties().apply { rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) } }
        resValue("string", "learn_url", own.getProperty("learn.url", "").trimEnd('/'))
    }
    // Our own key makes each new build install over the last one. It is not in the public project; without it, Android's debug key signs.
    signingConfigs {
        if (file("test-key.jks").exists()) create("test") { storeFile = file("test-key.jks"); storePassword = "bookworm"; keyAlias = "test"; keyPassword = "bookworm" }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.findByName("test") ?: signingConfigs.getByName("debug") }
        release {
            signingConfig = signingConfigs.findByName("test") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // opens comics in RAR files
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    androidResources { noCompress += "bin" }
    buildFeatures { compose = true; resValues = true }
    // the voice engine is large: packed inside the app file, unpacked when it is installed
    packaging { jniLibs.useLegacyPackaging = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            it.maxParallelForks = 3
            // the RAR reader, built for this computer
            it.dependsOn(hostRar)
            it.jvmArgs("-Djava.library.path=" + listOfNotNull(hostRar.get().outputs.files.singleFile.parent, System.getenv("VOICE_JNI")).joinToString(File.pathSeparator))
            System.getenv("VOICE_JNI")?.let { d -> it.systemProperty("packs", System.getenv("VOICE_PACKS")); it.testLogging.showStandardStreams = true }
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.systemProperty("robolectric.dependency.repo.id", "mirror")
            System.getenv("SCRIBE")?.let { d -> it.systemProperty("scribe", d) }
            System.getenv("SHOTS")?.let { dir -> it.systemProperty("shots", dir) }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(files("libs/sherpa-onnx-1.13.8.aar", "libs/tesseract4android-4.9.0.aar", "libs/pdfbox-android-2.0.27.0.aar", "libs/onnxruntime-java-1.28.2.aar"))
    // comics in 7Z files; those in RAR files are opened by src/main/cpp
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.10")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.28.0")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test.ext:junit:1.3.0")
}
