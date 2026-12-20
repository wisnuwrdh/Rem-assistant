import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.ecosystemku.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ecosystemku.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Keystore tetap (di-commit) supaya signature APK sama di setiap build/CI,
    // sehingga update bisa menimpa versi lama tanpa uninstall.
    signingConfigs {
        create("fixed") {
            storeFile = file("rem-assistant.jks")
            storeType = "pkcs12"
            storePassword = "remassistant"
            keyAlias = "rem"
            keyPassword = "remassistant"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            signingConfig = signingConfigs.getByName("fixed")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // Pastikan file Live2D .moc3 & audio .mp3/.ogg tidak dikompresi ulang
        noCompress += listOf("moc3", "mp3", "ogg", "json", "png")
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val sherpaOnnxAarFile = layout.projectDirectory.file("libs/sherpa-onnx-static-link-onnxruntime-1.12.20.aar").asFile
val sherpaOnnxAarSha256 = "c8a88a8390ea699b24c49a31c56e8b2e3515c5cd5a2a49f8555a3b3fd68d253a"

fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }
    return digest.digest().joinToString("") { b -> "%02x".format(b) }
}

val ensureSherpaOnnxAar by tasks.registering {
    val targetFile = sherpaOnnxAarFile
    outputs.file(targetFile)
    onlyIf {
        !targetFile.exists() ||
            targetFile.length() < 1_000_000L ||
            sha256Hex(targetFile) != sherpaOnnxAarSha256
    }
    doLast {
        targetFile.parentFile.mkdirs()
        val tmpFile = file("${targetFile.absolutePath}.tmp")
        val aarUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.20/sherpa-onnx-static-link-onnxruntime-1.12.20.aar"
        logger.lifecycle("Downloading sherpa-onnx v1.12.20 AAR from $aarUrl ...")
        val conn = (URI(aarUrl).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 30_000
            readTimeout = 120_000
        }
        try {
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } finally {
            conn.disconnect()
        }
        if (tmpFile.length() < 1_000_000L) {
            tmpFile.delete()
            throw GradleException("Downloaded sherpa-onnx AAR is unexpectedly small (${tmpFile.length()} bytes).")
        }
        val actualSha = sha256Hex(tmpFile)
        if (actualSha != sherpaOnnxAarSha256) {
            tmpFile.delete()
            throw GradleException("SHA-256 mismatch for sherpa-onnx AAR: expected $sherpaOnnxAarSha256, got $actualSha")
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.webkit)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.play.services.auth)

    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.biometric)
    implementation(libs.bcprov)
    implementation(libs.pdfbox.android) {
        exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
    }
    implementation(files(sherpaOnnxAarFile) { builtBy(ensureSherpaOnnxAar) })

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

tasks.matching {
    it.name == "preBuild" ||
        it.name.startsWith("ksp") ||
        (it.name.startsWith("compile") && it.name.endsWith("Kotlin"))
}.configureEach {
    dependsOn(ensureSherpaOnnxAar)
}

