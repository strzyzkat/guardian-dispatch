import com.android.build.api.dsl.ApplicationExtension
import com.android.build.gradle.LibraryExtension
import guardian.libs
import guardian.library
import org.gradle.kotlin.dsl.configure

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

pluginManager.withPlugin("com.android.library") {
    extensions.configure<LibraryExtension> {
        buildFeatures.compose = true
    }
}

pluginManager.withPlugin("com.android.application") {
    extensions.configure<ApplicationExtension> {
        buildFeatures.compose = true
    }
}

dependencies {
    val bom = platform(libs.library("compose-bom"))
    add("implementation", bom)
    add("implementation", libs.library("compose-ui"))
    add("implementation", libs.library("compose-material3"))
    add("implementation", libs.library("androidx-activity-compose"))
    add("implementation", libs.library("androidx-lifecycle-runtime-compose"))

    add("testImplementation", bom)
    add("testImplementation", libs.library("compose-ui-test-junit4"))
    add("debugImplementation", libs.library("compose-ui-test-manifest"))
}

tasks.withType<Test>().configureEach {
    if (name.contains("Release")) {
        filter {
            excludeTestsMatching("*ScreenTest")
            excludeTestsMatching("*ThemeTest")
            isFailOnNoMatchingTests = false
        }
    }
}
