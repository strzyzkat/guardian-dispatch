plugins {
    id("guardian.kotlin.jvm")
    `java-test-fixtures`
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:common"))

    testFixturesApi(project(":core:contract"))
    testFixturesImplementation(project(":core:common"))
    testImplementation(testFixtures(project(":core:common")))
    testImplementation(libs.kotlin.reflect)
}
