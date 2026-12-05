plugins { alias(libs.plugins.kotlin.jvm) }

dependencies { testImplementation(libs.junit) }

kotlin {
    jvmToolchain(21)
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

sourceSets.test { resources.srcDir(rootProject.file("app/src/test/resources/sleep-sessions/miband8-2024-01-16")) }
