import androidx.room.gradle.RoomExtension
import guardian.libs
import guardian.library
import org.gradle.kotlin.dsl.configure

plugins {
    id("com.google.devtools.ksp")
    id("androidx.room")
}

extensions.configure<RoomExtension> {
    schemaDirectory("${project.projectDir}/schemas")
}

dependencies {
    add("implementation", libs.library("androidx-room-runtime"))
    add("api", libs.library("androidx-room-ktx"))
    add("ksp", libs.library("androidx-room-compiler"))

    add("testImplementation", libs.library("androidx-room-testing"))
    add("testImplementation", libs.library("androidx-test-core"))
}
