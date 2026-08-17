plugins {
    id("guardian.android.library")
    id("guardian.compose")
}

android {
    namespace = "com.checkyoursenior.guardian.feature.incidents"
}

dependencies {
    api(project(":service:monitor"))

    api(project(":core:model"))

    implementation(project(":core:designsystem"))
}
