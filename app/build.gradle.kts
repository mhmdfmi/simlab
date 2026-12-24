import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.time.Duration

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  // alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.simlabtkj.wzqpfx"
    minSdk = 26
    targetSdk = 36
    versionCode = 30
    versionName = "3.6.8"
    multiDexEnabled = true

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    val envVercelUrl = (System.getenv("VERCEL_BACKEND_URL") ?: "")
      .trim()
      .trimEnd('/')
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
    buildConfigField("String", "DEFAULT_VERCEL_BACKEND_URL", "\"$envVercelUrl\"")

    val envReleaseCertSha256 = (System.getenv("RELEASE_CERT_SHA256") ?: "")
      .trim()
      .replace(":", "")
      .lowercase()
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
    buildConfigField("String", "RELEASE_CERT_SHA256", "\"$envReleaseCertSha256\"")

    val dotenvValues = mutableMapOf<String, String>()
    val dotenvFile = rootProject.file(".env")
    if (dotenvFile.exists()) {
      dotenvFile.readLines().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isNotEmpty() && !line.startsWith("#") && line.contains("=")) {
          val eqIndex = line.indexOf('=')
          val key = line.substring(0, eqIndex).trim()
          val value = line.substring(eqIndex + 1).trim().trim('"', '\'')
          if (key.isNotEmpty() && value.isNotEmpty()) {
            dotenvValues[key] = value
          }
        }
      }
    }

    fun resolvePublicConfig(vararg keys: String): String {
      for (key in keys) {
        val fromEnv = System.getenv(key)?.trim().orEmpty()
        if (fromEnv.isNotEmpty()) return fromEnv
        val fromDotEnv = dotenvValues[key]?.trim().orEmpty()
        if (fromDotEnv.isNotEmpty()) return fromDotEnv
      }
      return ""
    }

    fun escapeBuildConfigString(value: String): String =
      value.replace("\\", "\\\\").replace("\"", "\\\"")

    val rawRepoUrl = resolvePublicConfig(
      "GITHUB_REPO_URL",
      "GITHUB_REPOSITORY_URL",
      "REPOSITORY_URL",
      "GITHUB_REPOSITORY"
    ).ifBlank { "https://github.com/mhmdfmi/simlab" }
    val normalizedSlug = rawRepoUrl
      .removePrefix("https://github.com/")
      .removePrefix("http://github.com/")
      .removePrefix("github.com/")
      .trim('/')
      .removeSuffix(".git")
    val slugParts = normalizedSlug.split("/").filter { it.isNotBlank() }
    val parsedOwner = slugParts.getOrNull(0).orEmpty()
    val parsedRepo = slugParts.getOrNull(1).orEmpty()

    val resolvedGithubOwner = resolvePublicConfig("GITHUB_OWNER", "REPOSITORY_OWNER")
      .ifBlank { parsedOwner }
      .ifBlank { "mhmdfmi" }
    val resolvedGithubRepo = resolvePublicConfig("GITHUB_REPO", "REPOSITORY_NAME")
      .ifBlank { parsedRepo }
      .ifBlank { "simlab" }
    val resolvedGithubRepoUrl = if (rawRepoUrl.startsWith("http://") || rawRepoUrl.startsWith("https://")) {
      rawRepoUrl.trimEnd('/')
    } else {
      "https://github.com/$resolvedGithubOwner/$resolvedGithubRepo"
    }

    buildConfigField("String", "GITHUB_OWNER", "\"${escapeBuildConfigString(resolvedGithubOwner)}\"")
    buildConfigField("String", "GITHUB_REPO", "\"${escapeBuildConfigString(resolvedGithubRepo)}\"")
    buildConfigField("String", "GITHUB_REPO_URL", "\"${escapeBuildConfigString(resolvedGithubRepoUrl)}\"")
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
    isCoreLibraryDesugaringEnabled = true
  }
  packaging {
    resources {
      excludes += setOf(
        "META-INF/DEPENDENCIES",
        "META-INF/LICENSE",
        "META-INF/LICENSE.txt",
        "META-INF/license.txt",
        "META-INF/NOTICE",
        "META-INF/NOTICE.txt",
        "META-INF/notice.txt",
        "META-INF/INDEX.LIST",
        "META-INF/ASL2.0",
        "META-INF/LGPL2.1",
        "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
        "META-INF/services/org.apache.poi.sl.draw.ImageRenderer",
        "META-INF/services/org.apache.poi.sl.usermodel.MetroShapeProvider",
        "META-INF/services/org.apache.poi.sl.usermodel.SlideShowProvider"
      )
    }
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
  ignoreList.addAll(
    listOf(
      "FIREBASE_APPCHECK_DEBUG_TOKEN",
      "FIREBASE_SERVICE_ACCOUNT_JSON",
      "FIREBASE_CLIENT_EMAIL",
      "FIREBASE_PRIVATE_KEY",
      "FIREBASE_PROJECT_ID",
      "VERCEL_TOKEN",
      "VERCEL_PROJECT_ID",
      "VERCEL_USER_ID",
      "VERCEL_ORG_ID",
      "VERCEL_BACKEND_URL",
      "RELEASE_KEYSTORE_BASE64",
      "STORE_PASSWORD",
      "KEY_PASSWORD",
      "RELEASE_KEY_ALIAS",
      "GOOGLE_SERVICES_JSON",
      "GOOGLE_SERVICES_JSON_BASE64",
      "DEBUG_KEYSTORE_BASE64",
      "RELEASE_CERT_SHA256",
      "FIREBASE_WEB_API_KEY",
      "CRON_SECRET",
      "GITHUB_OWNER",
      "GITHUB_REPO",
      "GITHUB_REPO_URL",
      "GITHUB_REPOSITORY",
      "GITHUB_REPOSITORY_URL",
      "REPOSITORY_OWNER",
      "REPOSITORY_NAME",
      "REPOSITORY_URL"
    )
  )
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.camera.mlkit.vision)
  implementation(libs.mlkit.barcode.scanning)
  coreLibraryDesugaring(libs.desugar.jdk.libs)
  implementation(libs.pdfbox.android)
  implementation(libs.poi.ooxml) {
    exclude(group = "javax.xml.stream", module = "stax-api")
    exclude(group = "xml-apis", module = "xml-apis")
    exclude(group = "org.apache.logging.log4j", module = "log4j-core")
  }
  implementation(libs.aalto.xml)
  implementation(libs.zxing.core)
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
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.work.runtime.ktx)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Firestore dependency:
  implementation(libs.firebase.firestore)

  // Firebase Auth and Google Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.playintegrity)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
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
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

tasks.withType<Test> {
  failFast = true
  timeout.set(Duration.ofMinutes(2))
  testLogging {
    events("passed", "failed", "skipped")
  }
}
