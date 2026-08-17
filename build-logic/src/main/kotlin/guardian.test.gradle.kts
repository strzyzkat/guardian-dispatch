import guardian.libs
import guardian.library

plugins {
    id("org.gradle.java")
}

dependencies {
    add("testImplementation", libs.library("junit-jupiter"))
    add("testImplementation", libs.library("kotlin-test"))
    add("testRuntimeOnly", libs.library("junit-platform-launcher"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("user.language", "en")
    systemProperty("user.country", "US")
    systemProperty("user.timezone", "UTC")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
        showStandardStreams = providers.gradleProperty("stdout").isPresent
    }
}
