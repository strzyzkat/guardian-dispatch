plugins {
    id("guardian.android.library")
}

android {
    namespace = "com.checkyoursenior.guardian.data.location"
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:common"))

    implementation(libs.play.services.location)

    testImplementation(testFixtures(project(":core:common")))
}
