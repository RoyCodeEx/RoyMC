plugins {
    java
}

group = "com.roy.roymob"
version = "0.3.0"

dependencies {
    // RoyCore(출석 대기 보관함 grantItemsSafely)는 선택 연동 — compileOnly + 런타임 존재 확인(softdepend)
    compileOnly(project(":roy-core"))
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

// 공통 저장소(mavenCentral, PaperMC) · Java 25 툴체인 · UTF-8 인코딩은
// 루트 build.gradle.kts의 subprojects 블록에서 상속됩니다.

base {
    archivesName.set("RoyMob")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveFileName.set("RoyMob-${project.version}.jar")
}
