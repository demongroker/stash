plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.jetbrains.kotlin.android)
  alias(libs.plugins.kotlin.compose.compiler)
  alias(libs.plugins.kotlinx.serialization)
  alias(libs.plugins.ksp)
}

android {
  namespace = "com.demongroker.stash"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.demongroker.stash"
    minSdk = 29
    targetSdk = 36
    versionCode = 20
    versionName = "0.3.10"

    vectorDrawables {
      useSupportLibrary = true
    }

    ndk {
      abiFilters += "arm64-v8a"
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
  }

  signingConfigs {
    create("release") {
      val ks = System.getenv("STASH_KEYSTORE").orEmpty()
      if (ks.isNotEmpty() && file(ks).exists()) {
        storeFile = file(ks)
        storePassword = System.getenv("STASH_STORE_PASSWORD")
        keyAlias = System.getenv("STASH_KEY_ALIAS")
        keyPassword = System.getenv("STASH_KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    release {
      val relSigning = signingConfigs.getByName("release")
      if (relSigning.storeFile != null) {
        signingConfig = relSigning
      }
      // v1 hard limit: APK < 20 MB. R8 + resource shrink keeps the shell well under it.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
      )
    }
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.material3)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.material.icons.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.media3.extractor)
  implementation(libs.androidx.media3.datasource)

  debugImplementation(libs.androidx.compose.ui.tooling)
  testImplementation(libs.junit)
}
