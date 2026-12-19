plugins {
  alias(libs.plugins.library)
  alias(libs.plugins.compose)
}

android {
  namespace = "com.suiyu.design"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig { minSdk = 35 }
  buildFeatures { compose = true }
}

dependencies {
  api(libs.foundation)
  api(libs.miuix.ui)
  api(libs.miuix.symbol)
  api(libs.miuix.preference)
  api(libs.miuix.glass)
  api(libs.miuix.blur)
  testImplementation(libs.junit)
}
