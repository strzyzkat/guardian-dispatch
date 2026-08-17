import guardian.libs
import guardian.library

plugins {
    id("org.jetbrains.kotlin.kapt")
    id("dagger.hilt.android.plugin")
}

dependencies {
    add("implementation", libs.library("hilt-android"))
    add("kapt", libs.library("hilt-compiler"))
}
