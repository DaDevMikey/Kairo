import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.damanmikey.kairo.powerpack"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.damanmikey.kairo.powerpack"
    minSdk = 26
    targetSdk = 36
    versionCode = 3
    versionName = "1.6.5"
  }

  signingConfigs {
    create("release") {
      val propsFile = rootProject.file("keystore.properties")
      if (propsFile.isFile) {
        val props = Properties().apply { propsFile.inputStream().use { load(it) } }
        val storePath = props.getProperty("storeFile")?.trim()
        if (!storePath.isNullOrEmpty()) {
          storeFile = rootProject.file(storePath)
          storePassword = props.getProperty("storePassword")
          keyAlias = props.getProperty("keyAlias")
          keyPassword = props.getProperty("keyPassword")
        }
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      val releaseConfig = signingConfigs.getByName("release")
      val hasReleaseKeystore = rootProject.file("keystore.properties").isFile &&
        releaseConfig.storeFile?.isFile == true
      signingConfig = if (hasReleaseKeystore) {
        releaseConfig
      } else {
        signingConfigs.getByName("debug")
      }
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation("dev.rikka.shizuku:api:13.1.5")
  implementation("dev.rikka.shizuku:provider:13.1.5")

  debugImplementation(libs.androidx.compose.ui.tooling)

  testImplementation(libs.junit)
}
