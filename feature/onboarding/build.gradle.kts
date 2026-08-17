plugins {
    id("guardian.android.library")
    id("guardian.compose")
}

android {
    namespace = "com.checkyoursenior.guardian.feature.onboarding"
}

dependencies {
    api(project(":core:model"))

    implementation(project(":core:designsystem"))
}
