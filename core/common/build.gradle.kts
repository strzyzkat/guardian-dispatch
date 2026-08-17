plugins {
    id("guardian.kotlin.jvm")
    `java-test-fixtures`
}

dependencies {
    testFixturesApi(project(":core:contract"))
}
