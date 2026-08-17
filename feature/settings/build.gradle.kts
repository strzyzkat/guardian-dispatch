plugins {
    id("guardian.android.library")
    id("guardian.compose")
}

android {
    namespace = "com.checkyoursenior.guardian.feature.settings"
}

dependencies {
    api(project(":service:monitor"))

    implementation(project(":core:designsystem"))
}
