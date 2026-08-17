import groovy.json.JsonSlurper

plugins {
    id("guardian.kotlin.jvm")
}

dependencies {
    testImplementation(libs.kotlin.reflect)
}

val generateEngineTuning by tasks.registering {
    group = "build"
    description = "Generates EngineTuning.kt from config/engine-tuning.json"

    val tuning = rootProject.layout.projectDirectory.file("config/engine-tuning.json").asFile
    val outDir = layout.buildDirectory.dir("generated/tuning/kotlin").get().asFile
    val pkg = "com.checkyoursenior.contract"

    inputs.file(tuning).withPropertyName("engineTuning")
    outputs.dir(outDir).withPropertyName("generatedSources")

    doLast {
        @Suppress("UNCHECKED_CAST")
        val root = JsonSlurper().parse(tuning) as Map<String, Any>

        fun consts(node: Map<String, Any>, indent: String): String = buildString {
            listOf(
                "floats" to ("Float" to "f"),
                "longs" to ("Long" to "L"),
                "ints" to ("Int" to ""),
                "booleans" to ("Boolean" to ""),
            ).forEach { (key, spec) ->
                @Suppress("UNCHECKED_CAST")
                (node[key] as? Map<String, Any>)?.forEach { (name, value) ->
                    append("$indent    const val $name: ${spec.first} = $value${spec.second}\n")
                }
            }
        }

        val body = buildString {
            append(consts(root, ""))
            @Suppress("UNCHECKED_CAST")
            (root["profiles"] as? Map<String, Any>)?.forEach { (profile, node) ->
                append("\n    internal object $profile {\n")
                @Suppress("UNCHECKED_CAST")
                append(consts(node as Map<String, Any>, "    "))
                append("    }\n")
            }
        }

        File(outDir, "EngineTuning.kt").apply { parentFile.mkdirs() }.writeText(
            "package $pkg\n\n" +
                "// Generated from config/engine-tuning.json. Do not edit.\n" +
                "internal object EngineTuning {\n" + body + "}\n",
        )
    }
}

kotlin.sourceSets.named("main") { kotlin.srcDir(generateEngineTuning) }