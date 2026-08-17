plugins {
    id("guardian.android.application")
    id("guardian.hilt")
    id("guardian.compose")
}

val requiresGms = "com.checkyoursenior.guardian.test.RequiresGms"
val requiresFullSystemImage = "com.checkyoursenior.guardian.test.RequiresFullSystemImage"
val referenceTimingLane = "com.checkyoursenior.guardian.test.ReferenceTimingLane"

val referenceLaneRequested = gradle.startParameter.taskNames.any {
    it.contains("pixel6api34atd") || it.contains("ciGroup")
}

val fullImageLaneRequested = gradle.startParameter.taskNames.any { it.contains("pixel6api34google") }

require(!(referenceLaneRequested && fullImageLaneRequested)) {
    "Run the ATD/ci lane and the google lane as separate Gradle invocations: one invocation " +
        "naming both applies a single lane's filter to both, and the excluded tests would then " +
        "run on neither device."
}

android {
    namespace = "com.checkyoursenior.guardian"

    defaultConfig {
        applicationId = "com.checkyoursenior.guardian"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    testOptions {
        managedDevices {
            localDevices {
                create("pixel6api34atd") {
                    device = "Pixel 6"
                    apiLevel = 34
                    systemImageSource = "aosp-atd"
                }
                create("pixel6api34google") {
                    device = "Pixel 6"
                    apiLevel = 34
                    systemImageSource = "google_apis"
                }
            }
            groups {
                create("ci") {
                    targetDevices.add(localDevices["pixel6api34atd"])
                }
            }
        }
    }

    val excluded = when {
        referenceLaneRequested -> listOf(requiresGms, requiresFullSystemImage)
        fullImageLaneRequested -> listOf(referenceTimingLane)
        else -> emptyList()
    }
    if (excluded.isNotEmpty()) {
        defaultConfig.testInstrumentationRunnerArguments["notAnnotation"] = excluded.joinToString(",")
    }
}

val instrumentationFilter = tasks.register("instrumentationFilter") {
    group = "verification"
    description = "Print the instrumentation runner arguments for each variant's device tests."
}

androidComponents {
    onVariants { variant ->
        variant.deviceTests.forEach { (name, deviceTest) ->
            val arguments = deviceTest.instrumentationRunnerArguments
            instrumentationFilter.configure {
                doLast { logger.lifecycle("${variant.name}/$name runner arguments: ${arguments.get()}") }
            }
        }
    }
}

dependencies {
    implementation(project(":service:monitor"))

    implementation(project(":feature:countdown"))

    implementation(project(":feature:onboarding"))

    implementation(project(":data:health"))

    implementation(project(":feature:home"))

    implementation(project(":feature:contacts"))

    implementation(project(":feature:settings"))

    implementation(project(":feature:incidents"))

    implementation(project(":feature:diagnostics"))

    implementation(project(":core:designsystem"))

    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)

    debugImplementation(project(":sensing:injection"))

    testImplementation(libs.androidx.work.testing)

    androidTestImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(testFixtures(project(":engine:detection")))
    androidTestImplementation(project(":data:persistence"))
    kaptAndroidTest(libs.hilt.compiler)
}
