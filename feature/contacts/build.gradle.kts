plugins {
    id("guardian.android.library")
    id("guardian.compose")
}

android {
    namespace = "com.checkyoursenior.guardian.feature.contacts"
}

dependencies {
    api(project(":core:model"))

    implementation(project(":core:designsystem"))
}
