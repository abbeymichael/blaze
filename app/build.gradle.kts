plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.androidx.room)
}

val enableIosTargets =
  org.gradle.internal.os.OperatingSystem.current().isMacOsX ||
    (findProperty("enableIos")?.toString()?.toBoolean() == true)

kotlin {
  android {
    namespace = "com.blaze.app"
    compileSdk = 36
    minSdk = 24

    compilerOptions {
      jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }

    androidResources {
      enable = true
    }

    withHostTest {
      isIncludeAndroidResources = true
    }
  }

  if (enableIosTargets) {
    listOf(
      iosArm64(),
      iosSimulatorArm64()
    ).forEach { iosTarget ->
      iosTarget.binaries.framework {
        baseName = "ComposeApp"
        isStatic = true
      }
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

    androidMain {
      resources.srcDir(
        tasks.register<Sync>("syncAndroidMainComposeResources") {
          dependsOn("prepareComposeResourcesTaskForCommonMain")
          from(layout.buildDirectory.dir("generated/compose/resourceGenerator/preparedResources/commonMain/composeResources"))
          into(layout.buildDirectory.dir("generated/compose/androidResources/composeResources/blaze.app.generated.resources"))
        }.map { layout.buildDirectory.dir("generated/compose/androidResources") }
      )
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
      implementation(libs.androidx.core.ktx)
      implementation(libs.androidx.room.ktx)
      implementation(libs.androidx.datastore.preferences)
    }

    if (enableIosTargets) {
      iosMain.dependencies {
        implementation(libs.ktor.client.darwin)
      }
    }

    commonTest.dependencies {
      implementation(libs.kotlin.test)
      implementation(libs.kotlinx.coroutines.test)
    }

    getByName("androidHostTest").dependencies {
      implementation(libs.androidx.compose.ui.test.junit4)
      implementation(libs.androidx.core)
      implementation(libs.androidx.junit)
      implementation(libs.junit)
      implementation(libs.robolectric)
    }
  }
}

room {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  add("kspAndroid", libs.androidx.room.compiler)
  if (enableIosTargets) {
    add("kspIosArm64", libs.androidx.room.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room.compiler)
  }
}
