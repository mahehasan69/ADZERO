plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val adzeroKeystorePath = System.getenv("ADZERO_KEYSTORE_PATH")
val adzeroKeystorePassword = System.getenv("ADZERO_KEYSTORE_PASSWORD")
val adzeroKeyAlias = System.getenv("ADZERO_KEY_ALIAS")
val adzeroKeyPassword = System.getenv("ADZERO_KEY_PASSWORD")
val hasAdzeroSigning = listOf(
    adzeroKeystorePath,
    adzeroKeystorePassword,
    adzeroKeyAlias,
    adzeroKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.adzero.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.adzero.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasAdzeroSigning) {
            create("adzeroStable") {
                storeFile = file(adzeroKeystorePath!!)
                storePassword = adzeroKeystorePassword
                keyAlias = adzeroKeyAlias
                keyPassword = adzeroKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            if (hasAdzeroSigning) {
                signingConfig = signingConfigs.getByName("adzeroStable")
            }
        }
        release {
            isMinifyEnabled = false
            if (hasAdzeroSigning) {
                signingConfig = signingConfigs.getByName("adzeroStable")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
}
