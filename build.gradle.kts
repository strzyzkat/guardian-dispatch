plugins {
    base
}

allprojects {
    val cleanTasks = tasks.matching { it.name == "clean" }
    tasks.matching { it.name != "clean" }.configureEach {
        mustRunAfter(cleanTasks)
    }
}
