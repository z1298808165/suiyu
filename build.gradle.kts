plugins {
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.serialization) apply false
  alias(libs.plugins.application) apply false
  alias(libs.plugins.library) apply false
  alias(libs.plugins.compose) apply false
  alias(libs.plugins.spotless)
}

// 统一代码风格：Kotlin 用 ktfmt（Google 风格，2 空格缩进）。
// 提交前 `./gradlew spotlessApply` 自动格式化，`./gradlew spotlessCheck` 只检查。
val kotlinSourceFiles =
    files(
        fileTree("app/src") { include("**/*.kt") },
        fileTree("domain/src") { include("**/*.kt") },
        fileTree("storage/src") { include("**/*.kt") },
        fileTree("designsystem/src") { include("**/*.kt") },
    )

val kotlinGradleFiles =
    files(
        fileTree(".") {
          include(
              "*.gradle.kts",
              "app/*.gradle.kts",
              "domain/*.gradle.kts",
              "storage/*.gradle.kts",
              "designsystem/*.gradle.kts",
          )
          exclude("**/build/**", "**/.gradle/**")
        },
    )

spotless {
  lineEndings = com.diffplug.spotless.LineEnding.UNIX

  kotlin {
    target(kotlinSourceFiles)
    ktfmt()
    trimTrailingWhitespace()
    endWithNewline()
  }

  kotlinGradle {
    target(kotlinGradleFiles)
    ktfmt()
    trimTrailingWhitespace()
    endWithNewline()
  }
}
