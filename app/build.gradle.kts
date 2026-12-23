import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing. The key and its password never enter the repository: a git-ignored
// signing.properties beside settings.gradle.kts names the keystore, the file holding its password
// and the key alias. Without that file a release build is simply left unsigned.
val signingProps = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseKeystore = signingProps.getProperty("storeFile")?.let { file(it) }?.takeIf { it.exists() }
val releasePassword = signingProps.getProperty("passwordFile")?.let { file(it) }
    ?.takeIf { it.exists() }?.readText()?.trim()

android {
    namespace = "com.example.seniorenbeheerder"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.seniorenbeheerder"
        minSdk = 23
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
        manifestPlaceholders["beheerderAppLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (releaseKeystore != null && releasePassword != null) {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseKeystore != null && releasePassword != null) signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            manifestPlaceholders["beheerderAppLabel"] = "@string/app_name_debug"
            resValue("string", "app_name_debug", "Cuidar (prueba)")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        resValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation("org.osmdroid:osmdroid-android:6.1.18")
    // The relay. One WebSocket, opened while a caregiver is looking at the screen.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation(libs.junit)
    // The real org.json, so the protocol tests exercise the parser rather than android.jar stubs.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
tasks.withType<Test>().configureEach {
    val fixturePath = providers.gradleProperty("ecosystemReplyFixtures").orNull
    if (fixturePath == null) {
        filter.excludeTestsMatching("*.SharedLegacyContractTest")
    } else {
        val fixtures = rootProject.file(fixturePath)
        inputs.file(fixtures)
        systemProperty("ecosystemReplyFixtures", fixtures.absolutePath)
    }
}
