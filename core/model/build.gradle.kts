plugins {
    id("guardian.kotlin.jvm")
    id("guardian.serialization")
}

dependencies {
    api(project(":core:contract"))
}

tasks.withType<Test>().configureEach {
    val powerModel = rootProject.layout.projectDirectory.file("config/power-model.json")
    systemProperty("guardian.powerModelPath", powerModel.asFile.absolutePath)
    inputs.file(powerModel).withPropertyName("powerModel")
}
