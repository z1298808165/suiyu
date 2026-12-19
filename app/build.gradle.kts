plugins {
  alias(libs.plugins.application)
  alias(libs.plugins.compose)
  alias(libs.plugins.serialization)
}

// 版本号：versionName 为 X.Y.Z，versionCode 默认按 主*10000 + 次*100 + 修订 换算，可用 -P 覆盖。
val appVersionName: String = providers.gradleProperty("suiyu.versionName").get()
val versionMatch =
    Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(appVersionName)
        ?: error("suiyu.versionName 必须是 X.Y.Z 形式，当前为 $appVersionName")
val derivedVersionCode =
    versionMatch.groupValues[1].toInt() * 10000 +
        versionMatch.groupValues[2].toInt() * 100 +
        versionMatch.groupValues[3].toInt()
val appVersionCode: Int =
    providers.gradleProperty("suiyu.versionCode").orNull?.toIntOrNull() ?: derivedVersionCode

// Release 签名：仅当环境变量提供完整密钥库信息时启用，本地缺省构建保持未签名。
val signingKeystore: String? =
    providers.environmentVariable("SUIYU_KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }
val signingStorePassword: String? =
    providers.environmentVariable("SUIYU_KEYSTORE_PASSWORD").orNull?.takeIf { it.isNotBlank() }
val signingKeyAlias: String? =
    providers.environmentVariable("SUIYU_KEY_ALIAS").orNull?.takeIf { it.isNotBlank() }
val signingKeyPassword: String? =
    providers.environmentVariable("SUIYU_KEY_PASSWORD").orNull?.takeIf { it.isNotBlank() }
val signingParts = listOf(signingKeystore, signingStorePassword, signingKeyAlias)

if (signingParts.any { it != null } && signingParts.any { it == null }) {
  error("Release 签名环境变量不完整：需要同时设置 SUIYU_KEYSTORE_PATH、SUIYU_KEYSTORE_PASSWORD、SUIYU_KEY_ALIAS")
}

val releaseSigning = signingKeystore != null

android {
  namespace = "com.suiyu"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig {
    applicationId = "com.suiyu"
    minSdk = 35
    targetSdk = 37
    versionCode = appVersionCode
    versionName = appVersionName
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }
  signingConfigs {
    if (releaseSigning) {
      create("release") {
        val keystore = requireNotNull(signingKeystore)
        require(file(keystore).isFile) { "找不到签名密钥库：$keystore" }
        storeFile = file(keystore)
        storePassword = requireNotNull(signingStorePassword)
        keyAlias = requireNotNull(signingKeyAlias)
        keyPassword = signingKeyPassword ?: requireNotNull(signingStorePassword)
      }
    }
  }
  buildTypes {
    debug { applicationIdSuffix = ".debug" }
    release { signingConfig = signingConfigs.findByName("release") }
    create("benchmark") {
      initWith(getByName("release"))
      signingConfig = signingConfigs.getByName("debug")
      applicationIdSuffix = ".benchmark"
      matchingFallbacks += "release"
      manifestPlaceholders["appLabel"] = "岁予 性能测试"
    }
    create("qa") {
      initWith(getByName("debug"))
      applicationIdSuffix = ".qa"
      matchingFallbacks += "debug"
      manifestPlaceholders["appLabel"] = "岁予 QA"
    }
  }
  defaultConfig.manifestPlaceholders["appLabel"] = "岁予"
  packaging {
    jniLibs {
      // 预编译的 .so 已由上游裁剪；跳过 strip，避免缺少 NDK 的构建机输出无法裁剪的警告。
      keepDebugSymbols += "**/*.so"
    }
  }
  testBuildType = "qa"
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  defaultConfig.buildConfigField("String", "MIUIX_VERSION", "\"${libs.versions.miuix.get()}\"")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) } }

dependencies {
  implementation(project(":storage"))
  implementation("androidx.work:work-runtime:2.12.0")
  implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
  implementation("androidx.documentfile:documentfile:1.1.0")
  androidTestImplementation("androidx.test:runner:1.7.0")
  androidTestImplementation("androidx.test.ext:junit:1.3.0")
  androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.13.0")
  testImplementation(libs.junit)
  implementation(project(":designsystem"))
  implementation(libs.activity)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.foundation)
  implementation(libs.miuix.nav)
}
