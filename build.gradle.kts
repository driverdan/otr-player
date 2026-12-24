plugins {
    alias(libs.plugins.android.application) apply false
    // Not applied: the Android plugin compiles Kotlin itself. This sets which Kotlin version it uses.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
