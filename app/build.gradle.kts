import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
  if (versionPropsFile.isFile) {
    versionPropsFile.inputStream().use { load(it) }
  }
}

fun resolveAppVersion(): Triple<Int, Int, Int> {
  val envVersion = System.getenv("KIRADROP_VERSION")?.trim().orEmpty()
  if (envVersion.isNotEmpty()) {
    val parts = envVersion.removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+").split(".")
    val maj = parts.getOrNull(0)?.filter(Char::isDigit)?.toIntOrNull()?.takeIf { it > 0 } ?: 2
    val min = parts.getOrNull(1)?.filter(Char::isDigit)?.toIntOrNull() ?: 0
    val pat = parts.getOrNull(2)?.filter(Char::isDigit)?.toIntOrNull() ?: 0
    return Triple(maj, min, pat)
  }
  val ref = System.getenv("GITHUB_REF").orEmpty()
  if (ref.startsWith("refs/tags/")) {
    val tag = ref.removePrefix("refs/tags/").removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
    val parts = tag.split(".")
    val maj = parts.getOrNull(0)?.filter(Char::isDigit)?.toIntOrNull()
    val min = parts.getOrNull(1)?.filter(Char::isDigit)?.toIntOrNull()
    val pat = parts.getOrNull(2)?.filter(Char::isDigit)?.toIntOrNull()
    if (maj != null && maj > 0) return Triple(maj, min ?: 0, pat ?: 0)
  }
  val fileMaj = versionProps.getProperty("VERSION_MAJOR")?.trim()?.toIntOrNull() ?: 2
  val fileMin = versionProps.getProperty("VERSION_MINOR")?.trim()?.toIntOrNull() ?: 0
  val filePat = versionProps.getProperty("VERSION_PATCH")?.trim()?.toIntOrNull() ?: 0
  val runNum = System.getenv("GITHUB_RUN_NUMBER")?.trim()?.toIntOrNull() ?: 0
  val resolvedPat = maxOf(filePat, runNum)
  return Triple(fileMaj, fileMin, resolvedPat)
}

val (appVerMajor, appVerMinor, appVerPatch) = resolveAppVersion()
val resolvedVersionName = "$appVerMajor.$appVerMinor.$appVerPatch"
val resolvedVersionCode = (appVerMajor * 1_000_000) + (appVerMinor * 10_000) + appVerPatch.coerceAtLeast(1)

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.emptysol.kiradrop"
    minSdk = 24
    targetSdk = 37
    versionCode = resolvedVersionCode
    versionName = resolvedVersionName

    ndk {
      abiFilters += listOf("arm64-v8a")
    }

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
      isMinifyEnabled = false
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.zxing.core)
  implementation(libs.androidx.work.runtime.ktx)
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
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.stream.webrtc.android)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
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
}
