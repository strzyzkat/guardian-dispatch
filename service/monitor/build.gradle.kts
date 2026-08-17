plugins {
    id("guardian.android.library")
    id("guardian.hilt")
}

android {
    namespace = "com.checkyoursenior.guardian.service"
}

dependencies {
    api(project(":core:contract"))
    api(libs.kotlinx.coroutines.core)
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":engine:detection"))
    implementation(project(":sensing:android"))
    api(project(":emergency:dispatch"))
    implementation(project(":data:location"))
    implementation(project(":data:health"))
    implementation(project(":data:persistence"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.androidx.work.testing)
    testImplementation(testFixtures(project(":core:common")))
}
