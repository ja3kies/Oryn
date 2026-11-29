plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    id("com.github.skydoves.compose.hotswan.compiler") version "2.3.0" apply false
    alias(libs.plugins.ksp) apply false
}
