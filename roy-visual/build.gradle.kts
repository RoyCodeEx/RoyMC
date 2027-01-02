plugins {
    java
}

group = "com.roy.royvisual"
version = "0.2.2"

dependencies {
    compileOnly(project(":roy-core"))
    compileOnly(project(":roy-rpg"))
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

base {
    archivesName.set("RoyVisual")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}
