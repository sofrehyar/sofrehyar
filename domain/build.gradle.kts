plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The real bundled catalog is tested here, so content errors fail the build.
sourceSets["test"].resources.srcDir(rootProject.file("content"))

dependencies {
    api(project(":core:common"))
    api(libs.coroutines.core)
    testFixturesApi(libs.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}
