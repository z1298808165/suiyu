plugins {
  alias(libs.plugins.library)
  alias(libs.plugins.ksp)
  alias(libs.plugins.serialization)
}

android {
  namespace = "com.suiyu.storage"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig { minSdk = 35 }
}

ksp { arg("room.schemaLocation", file("schemas").absolutePath) }

dependencies {
  api(project(":domain"))
  implementation("androidx.room:room-runtime:${libs.versions.room.get()}")
  ksp("androidx.room:room-compiler:${libs.versions.room.get()}")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  testImplementation(libs.junit)
  testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
  testImplementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
}
