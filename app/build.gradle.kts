plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.tosin.docprocessor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tosin.docprocessor"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    kotlin {
        jvmToolchain(17)
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
        }
    }
    buildFeatures {
        compose = true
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
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation.layout)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Real org.json for unit tests: android.jar stubs throw "not mocked".
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Hilt Dependencies (using KSP instead of kapt)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

    // jsoup: pure-Java HTML5 parser for .html/.htm import (WF-A7). No Android or
    // network dependencies, so unit tests run it unmodified on the JVM.
    implementation(libs.jsoup)

}

tasks.register("checkFileLineCounts") {
    group = "verification"
    description = "Fails when a tracked source or documentation file in scope exceeds 300 lines."
    doLast {
        val sources = fileTree("src") { include("**/*.kt") }
        val docs = fileTree(rootDir) {
            // Planning files TODO1.md/TODOO2.md are intentionally out of scope.
            include(
                "README.md",
                "parser_progress.md",
                "render_progress.md",
                "docs/**/*.md",
                "zz_plan/**/*.md"
            )
            exclude("**/build/**", ".gradle/**")
        }
        val oversized = (sources + docs)
            .filter { it.isFile && it.readLines().size > 300 }
            .map { "${it.relativeTo(rootDir).path}: ${it.readLines().size}" }
        require(oversized.isEmpty()) {
            "Files over 300 lines:\n" + oversized.joinToString(separator = "\n")
        }
    }
}
