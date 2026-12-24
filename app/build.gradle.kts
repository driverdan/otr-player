import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// The release key lives outside the repository. See README.md.
val signingFile = file(
    System.getenv("OTR_PLAYER_SIGNING") ?: "${System.getProperty("user.home")}/.config/otr-player/keystore.properties"
)
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

// Names the installed copy of the catalog, so a changed catalog replaces it.
val catalogHash = MessageDigest.getInstance("SHA-256")
    .digest(file("src/main/assets/catalog.db").readBytes())
    .joinToString("") { "%02x".format(it) }

android {
    namespace = "app.otrplayer"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "app.otrplayer"
        minSdk = 26
        // Android 15 stops data-sync services after 6 hours for apps that target 35. See design.md.
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
        buildConfigField("String", "CATALOG_HASH", "\"$catalogHash\"")
        testInstrumentationRunner = "app.otrplayer.TestRunner"
    }

    signingConfigs {
        if (signing.isNotEmpty()) {
            create("release") {
                storeFile = signingFile.resolveSibling(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "OTR Player (debug)")
        }
        release {
            resValue("string", "app_name", "OTR Player")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        // Media3 marks its download and cache classes unstable; the app uses them knowingly.
        disable += "UnsafeOptInUsageError"
        // Reports calls that do assign a value.
        disable += "ProduceStateDoesNotAssignValue"
        // An app installed directly has no Play target requirement.
        disable += listOf("OldTargetApi", "ExpiredTargetSdkVersion", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.workmanager)
    implementation(libs.media3.session)
    implementation(libs.work)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.coroutines.android)
    implementation(libs.coroutines.guava)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.coroutines.test)
    debugImplementation(libs.compose.test.manifest)
}
