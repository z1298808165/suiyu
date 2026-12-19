plugins {
  alias(libs.plugins.library)
  alias(libs.plugins.serialization)
}

android {
  namespace = "com.suiyu.domain"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig { minSdk = 35 }
}

dependencies {
  implementation("cn.6tail:lunar:1.7.9")
  api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
  testImplementation(libs.junit)
}
