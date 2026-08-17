plugins {
    id("guardian.android.library")
    id("guardian.room")
}

val schemaDirectory: Directory = layout.projectDirectory.dir("schemas")

android {
    namespace = "com.checkyoursenior.guardian.data.persistence"
}

val goldenTrace: RegularFile =
    rootProject.layout.projectDirectory.file("config/golden/minimal.imut")

tasks.withType<Test>().configureEach {
    dependsOn(tasks.matching { it.name == "copyRoomSchemas" })
    systemProperty("guardian.roomSchemaDir", schemaDirectory.asFile.absolutePath)
    inputs.dir(schemaDirectory).withPropertyName("roomSchemas")
    systemProperty("guardian.goldenTrace", goldenTrace.asFile.absolutePath)
    inputs.file(goldenTrace).withPropertyName("goldenTrace")
}

dependencies {
    api(project(":core:model"))

    api(project(":core:common"))

    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.androidx.security.crypto)
    implementation(libs.sqlcipher)

    testImplementation(libs.kotlinx.coroutines.test)
}
