import guardian.libs
import guardian.library

plugins {
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    add("api", libs.library("kotlinx-serialization-json"))
}
