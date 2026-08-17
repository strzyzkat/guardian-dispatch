plugins {
    id("guardian.android.library")
}

android {
    namespace = "com.checkyoursenior.guardian.sensing"
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:common"))
}
