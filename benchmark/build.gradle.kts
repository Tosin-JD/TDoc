plugins {
    // AGP is already on the buildscript classpath via :app, so apply it by id
    // here (a catalog alias would re-request a version and fail compatibility
    // checks). AGP 9 provides built-in Kotlin source compilation, so no
    // separate Kotlin Android plugin is needed.
    id("com.android.library")
}

android {
    namespace = "com.tosin.docprocessor.benchmark"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // Release-like variant: no minification so traces stay readable.
            isMinifyEnabled = false
        }
    }

    testBuildType = "release"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        jvmToolchain(17)
    }
}

// Library build types do not expose a `debuggable` DSL property. The generated
// androidTest APK does, and Macrobenchmark requires it to be non-debuggable.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        variant.androidTest?.debuggable = false
    }
}

dependencies {
    // The harness lives in main so the thin androidTest wrappers and the JVM
    // aggregation test can share exactly the same code.
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(libs.androidx.junit)
    implementation(libs.junit)
    implementation(libs.androidx.test.uiautomator)

    androidTestImplementation(libs.androidx.benchmark.macro.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)

    // Pure aggregation/fixture checks only; instrumented work is in androidTest.
    testImplementation(libs.junit)
}
