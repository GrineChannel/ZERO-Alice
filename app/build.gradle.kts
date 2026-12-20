
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.zeroproject.alice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zeroproject.alice"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("alice") {
            storeFile = file("alice-release.p12")
            storeType = "PKCS12"
            storePassword = System.getenv("ALICE_STORE_PASSWORD")
            keyAlias = System.getenv("ALICE_KEY_ALIAS")
            keyPassword = System.getenv("ALICE_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("alice")
        }

        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("alice")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(
            org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        )
    }
}

dependencies {
    // Built independently from the pinned my_aiAlice revision in CI.
    implementation(files("libs/alice-core.aar"))

    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")

    // Local JVM tests for deterministic memory-search behavior.
    testImplementation("junit:junit:4.13.2")

    // Instrumented tests against Android SQLite.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
