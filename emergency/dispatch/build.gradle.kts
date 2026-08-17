plugins {
    id("guardian.android.library")
}

android {
    namespace = "com.checkyoursenior.guardian.emergency"
}

dependencies {
    api(project(":core:contract"))

    api(libs.kotlinx.coroutines.core)

    api(project(":core:common"))

    testImplementation(testFixtures(project(":core:common")))
}
