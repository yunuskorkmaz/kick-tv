import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.ksp)
}

// The release tag is the single source of truth for the version, and
// versionCode is derived from it so the two can never drift apart. Android
// refuses an update whose versionCode did not increase, and the in-app
// updater compares the same major.minor.patch against the GitHub release.
//
// The publishing job passes the tag through -PappVersionName=1.2.0; the
// literal below is what local builds use.
val appVersionName = (findProperty("appVersionName") as String?)?.removePrefix("v") ?: "1.0.0"
val appVersionCode = appVersionName.split(".").let { (major, minor, patch) ->
    major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}
fun keystoreValue(name: String): String? =
    System.getenv("KICKTV_${name.uppercase()}") ?: keystoreProperties.getProperty(name)

// Fine-grained PAT, Contents: Read on this repo only. Never committed —
// local.properties, -PgithubUpdateToken, or RELEASE_READ_TOKEN. Empty
// means the in-app updater fail-softs (private Releases return 404).
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}
val githubUpdateToken = (
    (findProperty("githubUpdateToken") as String?)
        ?: System.getenv("RELEASE_READ_TOKEN")
        ?: localProperties.getProperty("githubUpdateToken")
        ?: ""
    ).trim()

android {
    namespace = "com.codeoxy.kicktv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.codeoxy.kicktv"
        minSdk = 23
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField(
            "String",
            "GITHUB_UPDATE_TOKEN",
            "\"${githubUpdateToken.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
    }

    val releaseStoreFile = keystoreValue("storeFile")?.let { rootProject.file(it) }
    val canSignRelease = releaseStoreFile?.isFile == true &&
        !keystoreValue("storePassword").isNullOrBlank() &&
        !keystoreValue("keyAlias").isNullOrBlank() &&
        !keystoreValue("keyPassword").isNullOrBlank()

    if (canSignRelease) {
        signingConfigs {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreValue("storePassword")
                keyAlias = keystoreValue("keyAlias")
                keyPassword = keystoreValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (canSignRelease) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        // Needed for BuildConfig.DEBUG, which gates the HTTP logging interceptor.
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // AGP 8.7 + Kotlin 2.0 crash lintVital on this project (missing
    // KaDefaultLifetimeTokenProvider / NullSafeMutableLiveData detector).
    // Sideload releases must still assemble; lint stays available as
    // `./gradlew lint`.
    lint {
        checkReleaseBuilds = false
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:${libs.versions.composeBom.get()}"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)
    // Core, not extended: the rail needs five icons, and the extended artifact
    // ships thousands of vector classes to provide them.
    implementation("androidx.compose.material:material-icons-core")
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)

    implementation(libs.paging.runtime)
    implementation(libs.paging.compose)

    implementation(libs.datastore.preferences)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    // Applies the baseline profile compiled into the APK on first run.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Where `:app:generateBaselineProfile` gets its journeys from.
    baselineProfile(project(":benchmark"))

    implementation("androidx.navigation:navigation-compose:2.8.4")

    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.paging.testing)
}
