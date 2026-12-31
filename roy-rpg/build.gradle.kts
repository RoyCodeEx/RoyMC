plugins {
    java
}

group = "com.roy.royrpg"
version = "0.14.3"

dependencies {
    compileOnly(project(":roy-core"))
    // 0.14.0: RoyMob API(필드 보스 4종 · 전용 재료 4종) — compileOnly + softdepend(런타임 존재 확인)
    compileOnly(project(":roy-mob"))
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

// 공통 저장소(mavenCentral, PaperMC) · Java 25 툴체인 · UTF-8 인코딩은
// 루트 build.gradle.kts의 subprojects 블록에서 상속됩니다.

base {
    archivesName.set("RoyRPG")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveFileName.set("RoyRPG-${project.version}.jar")
}
