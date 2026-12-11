import java.time.LocalDate
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.derrex.gameturbo"
    minSdk = 24
    targetSdk = 36
    versionCode = 18
    versionName = "1.53.1"
    buildConfigField("String", "BUILD_DATE", "\"${LocalDate.now()}\"")
    val defaultUpdateUrl =
      (System.getenv("DRX_UPDATE_MANIFEST_URL")
        ?: System.getenv("DRX_UPDATE_BASE_URL")?.let { "${it.trimEnd('/')}/update-manifest.json" }
        ?: "")
        .trim()
        .replace("\"", "\\\"")
    buildConfigField("String", "DEFAULT_UPDATE_MANIFEST_URL", "\"$defaultUpdateUrl\"")

    val dotEnvProps = Properties().apply {
      val envFile = rootProject.file(".env")
      if (envFile.exists()) {
        runCatching { envFile.inputStream().use { stream -> load(stream) } }
      }
    }
    fun resolveOptionalSecret(vararg names: String): String =
      names.firstNotNullOfOrNull { key ->
        System.getenv(key)?.takeIf { it.isNotBlank() }
          ?: dotEnvProps.getProperty(key)?.takeIf { it.isNotBlank() }
          ?: project.findProperty(key)?.toString()?.takeIf { it.isNotBlank() }
      }.orEmpty()
        .trim()
        .replace("\"", "\\\"")
    buildConfigField("String", "YOUTUBE_API_KEY", "\"${resolveOptionalSecret("YOUTUBE_API_KEY", "YT_API_KEY")}\"")
    buildConfigField("String", "YOUTUBE_CHANNEL_ID", "\"${resolveOptionalSecret("YOUTUBE_CHANNEL_ID", "YOUTUBE_USER_ID", "CHANNEL_ID", "USER_ID")}\"")
    buildConfigField("String", "SOCIAL_PROXY_BASE_URL", "\"${resolveOptionalSecret("SOCIAL_PROXY_BASE_URL")}\"")
    buildConfigField("String", "TIKTOK_RESEARCH_ACCESS_TOKEN", "\"${resolveOptionalSecret("TIKTOK_RESEARCH_ACCESS_TOKEN", "TIKTOK_ACCESS_TOKEN", "TIKTOK_TOKEN")}\"")
    buildConfigField("String", "TIKTOK_CLIENT_KEY", "\"${resolveOptionalSecret("TIKTOK_CLIENT_KEY")}\"")
    buildConfigField("String", "TIKTOK_CLIENT_SECRET", "\"${resolveOptionalSecret("TIKTOK_CLIENT_SECRET")}\"")
    buildConfigField("String", "DRX_CONTROL_API_BASE_URL", "\"${resolveOptionalSecret("DRX_CONTROL_API_BASE_URL")}\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  bundle {
    language { enableSplit = true }
    density { enableSplit = true }
    abi { enableSplit = true }
  }
  packaging {
    resources {
      excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "1536m"
        it.forkEvery = 5L
        val localRobDir =
          file(
            "${System.getProperty("user.home")}/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7"
          )
        val fallbackRobDir =
          file(
            "/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7"
          )
        val robDir =
          when {
            file("$localRobDir/android-all-instrumented-16-robolectric-13921718-i7.jar").exists() -> localRobDir
            file("$fallbackRobDir/android-all-instrumented-16-robolectric-13921718-i7.jar").exists() -> fallbackRobDir
            else -> null
          }
        if (robDir != null) {
          it.systemProperty("robolectric.offline", "true")
          it.systemProperty("robolectric.dependency.dir", robDir.absolutePath)
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  lint {
    disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("YOUTUBE_API_KEY")
  ignoreList.add("YOUTUBE_CHANNEL_ID")
  ignoreList.add("SOCIAL_PROXY_BASE_URL")
  ignoreList.add("TIKTOK_RESEARCH_ACCESS_TOKEN")
  ignoreList.add("TIKTOK_CLIENT_KEY")
  ignoreList.add("TIKTOK_CLIENT_SECRET")
  ignoreList.add("DRX_CONTROL_API_BASE_URL")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
  constraints {
    implementation("androidx.fragment:fragment:1.5.7") {
      because("Align compile classpath with runtime classpath 1.5.7 for ActivityResultContracts lint check")
    }
  }
}
