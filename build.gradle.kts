plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9.0+ 内置 Kotlin，无需 kotlin.android 插件
    alias(libs.plugins.kotlin.compose) apply false
}
