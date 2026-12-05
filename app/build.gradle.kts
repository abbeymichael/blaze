import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.androidx.room)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

kotlin {
  androidTarget {
    compilerOptions {
      jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
  }

  listOf(
    iosArm64(),
    iosSimulatorArm64()
  ).forEach { iosTarget ->
    iosTarget.binaries.framework {
      baseName = "ComposeApp"
      isStatic = true
    }
  }

  sourceSets {
    commonMain.dependencies {
      implementation(compose.runtime)
      implementation(compose.foundation)
      implementation(compose.material3)
      implementation(compose.materialIconsExtended)
      implementation(compose.ui)
      implementation(compose.components.resources)
      implementation(compose.components.uiToolingPreview)

      implementation(libs.androidx.lifecycle.viewmodel.compose)
      implementation(libs.androidx.lifecycle.runtime.compose)

      implementation(libs.ktor.client.core)
      implementation(libs.ktor.client.content.negotiation)
      implementation(libs.ktor.serialization.kotlinx.json)
      implementation(libs.kotlinx.serialization.json)

      implementation(libs.androidx.room.runtime)
      implementation(libs.androidx.sqlite.bundled)

      implementation(libs.androidx.datastore.preferences.core)
      implementation(libs.okio)

      implementation(libs.coil3.compose)
      implementation(libs.coil3.network.ktor)

      implementation(libs.kotlinx.coroutines.core)
    }

    androidMain.dependencies {
      implementation(libs.ktor.client.okhttp)
      implementation(libs.kotlinx.coroutines.android)

      implementation(libs.androidx.activity.compose)
      implementation(libs.androidx.camera.camera2)
      implementation(libs.androidx.camera.core)
      implementation(libs.androidx.camera.lifecycle)
      implementation(libs.androidx.camera.mlkit.vision)
      implementation(libs.androidx.camera.view)
      implementation(libs.mlkit.face.detection)
      implementation(project.dependencies.platform(libs.firebase.bom))
      implementation(libs.firebase.auth)
      implementation(libs.firebase.database)
      implementation(libs.firebase.messaging)
      implementation(libs.okhttp)
      implementation(libs.logging.interceptor)
      implementation(libs.retrofit)
      implementation(libs.converter.moshi)
      implementation(libs.moshi.kotlin)
      implementation(libs.androidx.core.ktx)
      implementation(libs.androidx.room.ktx)
      implementation(libs.androidx.datastore.preferences)
    }

    iosMain.dependencies {
      implementation(libs.ktor.client.darwin)
    }

    commonTest.dependencies {
      implementation(libs.kotlin.test)
      implementation(libs.kotlinx.coroutines.test)
    }

    androidUnitTest.dependencies {
      implementation(libs.androidx.compose.ui.test.junit4)
      implementation(libs.androidx.core)
      implementation(libs.androidx.junit)
      implementation(libs.junit)
      implementation(libs.robolectric)
    }
  }
}

android {
  namespace = "com.blaze.app"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.blaze.app"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  sourceSets {
    getByName("main") {
      java.setSrcDirs(emptyList<String>())
      manifest.srcFile("src/main/AndroidManifest.xml")
      res.srcDirs("src/main/res")
    }
    getByName("test") {
      java.setSrcDirs(emptyList<String>())
    }
  }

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
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      val customDebugKeystore = file("${rootDir}/debug.keystore")
      signingConfig = if (customDebugKeystore.exists()) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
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

room {
  schemaDirectory("$projectDir/schemas")
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  add("kspAndroid", libs.androidx.room.compiler)
  add("kspIosArm64", libs.androidx.room.compiler)
  add("kspIosSimulatorArm64", libs.androidx.room.compiler)
}
