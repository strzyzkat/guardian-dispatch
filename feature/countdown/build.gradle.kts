plugins {
    id("guardian.android.library")
    id("guardian.compose")
}

android {
    namespace = "com.checkyoursenior.guardian.feature.countdown"
}

dependencies {
    api(project(":emergency:dispatch"))

    implementation(project(":core:designsystem"))

    implementation(libs.androidx.core.ktx)

    testImplementation(testFixtures(project(":core:common")))
}
