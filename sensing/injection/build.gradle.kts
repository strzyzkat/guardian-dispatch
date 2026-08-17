plugins {
    id("guardian.android.library")
}

android {
    namespace = "com.checkyoursenior.guardian.sensing.injection"
}

dependencies {
    api(project(":core:contract"))
}
