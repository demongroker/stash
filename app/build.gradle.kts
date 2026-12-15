plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.jetbrains.kotlin.android)
  alias(libs.plugins.kotlin.compose.compiler)
  alias(libs.plugins.kotlinx.serialization)
}

android {
  namespace = "com.demongroker.stash"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.demongroker.stash"
    minSdk = 29
    targetSdk = 36
    versionCode = 1
    versionName = "0.1.0"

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
      isMinifyEnabled = false
      isShrinkResources = false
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

  debugImplementation(libs.androidx.compose.ui.tooling)
  testImplementation(libs.junit)
}
