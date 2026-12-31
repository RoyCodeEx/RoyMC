import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile

// RoyMC 모노레포 루트 빌드 스크립트
// settings.gradle.kts에 include된 모든 하위 모듈(roy-core, roy-rpg, roy-visual, roy-mob)에
// Java 25 툴체인 · UTF-8 인코딩 · 공통 저장소를 적용합니다.
// 모듈별 group/version/의존성/패키징 설정은 각 모듈의 build.gradle.kts에 둡니다.

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven(url = "https://repo.papermc.io/repository/maven-public/") {
            name = "papermc"
        }
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
    }
}
