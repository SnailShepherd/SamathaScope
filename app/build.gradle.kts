plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.mordin.samathascope"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.mordin.samathascope"
    minSdk = 33
    targetSdk = 36
    versionCode = 13
    versionName = "0.90"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildTypes {
    // The app as a release build runs it (not debuggable, so ART compiles and inlines fully), for
    // measuring performance: signed with the debug key, installed beside the normal app, and
    // profileable from the shell (src/benchmark/AndroidManifest.xml). Instrumented tests run against
    // it with -Psamathascope.testBuildType=benchmark; see PerformanceProbeTest.
    create("benchmark") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      applicationIdSuffix = ".benchmark"
      matchingFallbacks += listOf("release")
    }
  }
  testBuildType = providers.gradleProperty("samathascope.testBuildType").getOrElse("debug")

  buildFeatures {
    compose = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.androidx.activity.compose)
  // 2D rigid-body physics for the stone tower (pure JVM, no native code).
  implementation(libs.dyn4j)
  // FileProvider for sharing recordings. Already on the classpath via activity; declared because it's used directly.
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  implementation(libs.kotlinx.coroutines.android)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.truth)

  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.core.ktx)
  androidTestImplementation(libs.androidx.test.espresso.core)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)

  debugImplementation(libs.androidx.compose.ui.test.manifest)
}
