plugins {
    id("guardian.android.library")
}

android {
    namespace = "com.checkyoursenior.guardian.data.health"
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:common"))

    api(libs.androidx.health.connect)

    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.kotlinx.coroutines.test)
}
