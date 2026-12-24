import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.browson.vilson"
    minSdk = 28
    targetSdk = 36
    val resolvedVersionCode = (providers.gradleProperty("appVersionCode").orNull
      ?: providers.environmentVariable("APP_VERSION_CODE").orNull)?.toIntOrNull()?.coerceAtLeast(2) ?: 2
    val resolvedVersionName = (providers.gradleProperty("appVersionName").orNull
      ?: providers.environmentVariable("APP_VERSION_NAME").orNull)?.takeIf { it.isNotBlank() } ?: "1.1.0"
    versionCode = resolvedVersionCode
    versionName = resolvedVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  val isReleaseTask = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
  val isAbiSplitsEnabled = providers.gradleProperty("enableAbiSplits").orNull?.toBooleanStrictOrNull()
    ?: isReleaseTask
  val useCompressedPackaging = providers.gradleProperty("enableLegacyPackaging").orNull?.toBooleanStrictOrNull()
    ?: isReleaseTask
  val debugAbi = providers.gradleProperty("debugAbi").orNull?.trim()?.takeIf { it.isNotEmpty() }

  splits {
    abi {
      isEnable = isAbiSplitsEnabled
      reset()
      include("armeabi-v7a", "arm64-v8a")
      isUniversalApk = true
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      isCrunchPngs = false
      isMinifyEnabled = false
      isShrinkResources = false
      if (debugAbi != null && !isAbiSplitsEnabled) {
        ndk {
          abiFilters += debugAbi
        }
      }
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  androidResources {
    localeFilters += listOf("en")
    noCompress += listOf("gzbin")
  }
  packaging {
    dex {
      // Compress DEX only for release APKs to keep debug packaging and installs fast.
      useLegacyPackaging = useCompressedPackaging
    }
    jniLibs {
      // Compress native libs only for release APKs to keep debug packaging and installs fast.
      useLegacyPackaging = useCompressedPackaging
    }
    resources {
      excludes += setOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/LICENSE*",
        "/META-INF/NOTICE*",
        "/META-INF/DEPENDENCIES",
        "/META-INF/INDEX.LIST",
        "/META-INF/*.kotlin_module",
        "/META-INF/proguard/*",
        "/META-INF/maven/**",
        "kotlin-tooling-metadata.json",
        "DebugProbesKt.bin"
      )
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "1280m"
        it.forkEvery = 10L
        it.maxParallelForks = if (System.getenv("CI").equals("true", ignoreCase = true)) {
          1
        } else {
          (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        }
        it.testLogging {
          events(TestLogEvent.FAILED, TestLogEvent.SKIPPED)
          exceptionFormat = TestExceptionFormat.SHORT
          showStandardStreams = false
        }
        it.jvmArgs(
          "--enable-native-access=ALL-UNNAMED",
          "--add-opens=java.base/java.lang=ALL-UNNAMED",
          "--add-opens=java.base/java.io=ALL-UNNAMED",
          "--add-opens=java.base/java.util=ALL-UNNAMED",
          "--add-opens=java.base/java.util.concurrent=ALL-UNNAMED",
          "--add-opens=java.base/java.lang.invoke=ALL-UNNAMED",
          "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
          "--add-opens=java.base/java.net=ALL-UNNAMED",
          "--add-opens=java.base/java.nio=ALL-UNNAMED",
          "--add-opens=java.base/java.security=ALL-UNNAMED",
          "--add-opens=java.base/java.text=ALL-UNNAMED",
          "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
          "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED"
        )
        val roboOffline = providers.systemProperty("robolectric.offline").orNull
        if (roboOffline != null) {
          it.systemProperty("robolectric.offline", roboOffline)
        }
        val roboDir = providers.systemProperty("robolectric.dependency.dir").orNull
        if (roboDir != null) {
          it.systemProperty("robolectric.dependency.dir", roboDir)
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  implementation(libs.androidx.webkit)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.zxing.core)
  implementation(libs.coil.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.okhttp)
  implementation(libs.androidx.work.runtime.ktx)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
