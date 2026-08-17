package guardian

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.library(alias: String) = findLibrary(alias).orElseThrow {
    IllegalStateException("Missing version-catalog library alias '$alias' in gradle/libs.versions.toml")
}

internal fun VersionCatalog.version(alias: String): String = findVersion(alias).orElseThrow {
    IllegalStateException("Missing version-catalog version alias '$alias' in gradle/libs.versions.toml")
}.requiredVersion
