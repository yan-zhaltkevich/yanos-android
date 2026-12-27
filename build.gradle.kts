// YanOS for Android. AGP 9 compiles Kotlin itself; the Kotlin plugin is only declared here to choose the compiler
// version (Firebase Auth and Google ID are built with Kotlin 2.4, which older compilers can't read).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
