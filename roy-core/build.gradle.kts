plugins {
    java
}

group = "com.roy.roycore"
version = "1.7.3"

// 공통 저장소(mavenCentral, PaperMC) · Java 25 툴체인 · UTF-8 인코딩은
// 루트 build.gradle.kts의 subprojects 블록에서 상속됩니다.

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("org.xerial:sqlite-jdbc:3.55.0.0")
}

base {
    archivesName.set("RoyCore")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveFileName.set("RoyCore-${project.version}.jar")
}
