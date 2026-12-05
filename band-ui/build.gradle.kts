plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.openband.ui"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig { minSdk = 24 }
    testOptions.unitTests.isIncludeAndroidResources = true
    buildFeatures { compose = true }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

dependencies {
    implementation(project(":band-api"))
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation("androidx.activity:activity-compose:${libs.versions.androidx.activity.get()}")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.animation:animation:1.9.4")
    implementation("androidx.compose.ui:ui-tooling-preview:1.9.4")
    debugImplementation("androidx.compose.ui:ui-tooling:1.9.4")
    testImplementation(libs.robolectric)
    testImplementation("androidx.compose.ui:ui-test-junit4:1.9.4")
    testImplementation("androidx.compose.ui:ui-test-manifest:1.9.4")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
