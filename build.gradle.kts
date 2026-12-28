plugins {
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
    kotlin("jvm") version "2.4.10" apply false
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
}

subprojects {
    if (childProjects.isNotEmpty()) return@subprojects

    apply(plugin = "java-library")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(21) // 공통 모듈은 Java 21 바이트코드 (26.x 모듈만 25로 덮어씀)
    }
}

tasks.register("newVersion") {
    notCompatibleWithConfigurationCache("실행 중에 프로젝트 속성과 파일에 접근함")
    group = "snowlib"
    description = "기존 버전 모듈을 복사해 새 모듈 생성"
    doLast {
        fun required(name: String) = findProperty(name) as String? ?: error("-P$name=... 가 필요합니다.")
        val newId = required("id")
        val fromId = required("from")
        val since = required("since")
        val bundle = required("bundle")
        val javaRelease = findProperty("java") as String?

        val root = file("mappings/version")
        val source = root.resolve(fromId)
        check(source.isDirectory) { "$fromId 모듈이 없습니다." }
        val target = root.resolve(newId)
        check(!target.exists()) { "$newId 모듈이 이미 있습니다." }

        fun rename(text: String) =
            text.replace(fromId, newId).replace(fromId.lowercase(), newId.lowercase())
        val bundlePattern = Regex("paperDevBundle\\(\"[^\"]+\"\\)")

        source.walkTopDown()
            .filter { it.isFile && "${File.separator}build${File.separator}" !in it.path }
            .forEach { file ->
                val out = target.resolve(rename(file.relativeTo(source).path))
                out.parentFile.mkdirs()
                var text = rename(file.readText())
                if (file.name == "build.gradle.kts") {
                    text = bundlePattern.replace(text, "paperDevBundle(\"$bundle\")")
                }
                if (file.name == "nms-versions") {
                    val parts = text.trim().split(Regex("\\s+"))
                    text = "${parts[0]} $since ${javaRelease ?: parts[2]}\n"
                }
                out.writeText(text)
            }
        println("생성됨: ${target.relativeTo(rootDir)}  (빌드 후 달라진 API만 수정하세요)")
    }
}
