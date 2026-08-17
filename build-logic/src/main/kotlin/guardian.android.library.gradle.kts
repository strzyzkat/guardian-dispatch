import com.android.build.gradle.LibraryExtension
import guardian.libs
import guardian.library
import guardian.version
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

extensions.configure<LibraryExtension> {
    compileSdk = libs.version("compileSdk").toInt()

    defaultConfig {
        minSdk = libs.version("minSdk").toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.version("jdk"))
        targetCompatibility = JavaVersion.toVersion(libs.version("jdk"))
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        htmlReport = true
        xmlReport = true
        sarifReport = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    jvmToolchain(libs.version("jdk").toInt())
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(libs.version("jdk")))
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    add("testImplementation", libs.library("junit4"))
    add("testImplementation", libs.library("robolectric"))
    add("testImplementation", libs.library("kotlinx-coroutines-test"))
}
