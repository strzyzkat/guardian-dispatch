plugins {
    id("guardian.kotlin.jvm")
}

dependencies {
    api(project(":core:contract"))
    implementation(project(":core:common"))
}
