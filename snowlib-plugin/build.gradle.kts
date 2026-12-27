plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.2.0"
}

// Java 25용 버전 모듈도 JAR에 담을 수 있게 함. 이 모듈 자체는 Java 21 바이트코드로 컴파일됨
listOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath").forEach {
    configurations.named(it) {
        attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

dependencies {
    implementation(project(":snowlib-api")) // Kotlin 표준 라이브러리도 함께 포함됨
    implementation(project(":snowlib-pack"))
    implementation(project(":snowlib-core"))
    implementation(project(":mappings:platform:paper"))
    implementation(project(":mappings:platform:paper-dialog"))
    implementation(project(":mappings:platform:folia"))
    implementation(project(":mappings:platform:spigot"))
    findProject(":mappings:version")?.subprojects.orEmpty().forEach { implementation(project(it.path)) }
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
}

tasks {
    shadowJar {
        archiveBaseName.set("SnowLibrary")
        archiveClassifier.set("")
        destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
        manifest {
            // 버전 모듈이 Mojang 이름으로 컴파일되므로 Paper가 Spigot 이름으로 보고 다시 매핑하지 않게 함
            attributes("paperweight-mappings-namespace" to "mojang")
        }
        duplicatesStrategy = DuplicatesStrategy.INCLUDE // 없으면 아래 병합 전에 첫 파일만 남음
        mergeServiceFiles("META-INF/snowlib") // 버전 모듈들의 nms-versions를 하나로 합침
    }
    build { dependsOn(shadowJar) }

    // ./gradlew runServer -Pmc=1.21.4: 방금 빌드한 플러그인을 넣어 Paper 테스트 서버를 켬
    runServer {
        val mc = providers.gradleProperty("mc").getOrElse("26.3")
        require(Regex("\\d+\\.\\d+(\\.\\d+)?").matches(mc)) { "-Pmc에는 1.21.4 같은 Minecraft 버전을 적으세요: $mc" }
        minecraftVersion(mc)
        runDirectory.set(rootProject.layout.projectDirectory.dir(".server/$mc")) // 버전마다 월드와 설정을 따로 보관
        javaLauncher.set(project.javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(if (mc.startsWith("1.")) 21 else 25))
        })
        jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
        // JAR 안의 폴더는 목록을 읽을 수 없으므로 예시 팩의 파일 이름을 적어 둠
        doLast {
            val root = destinationDir.resolve("example-pack")
            val index = root.resolve("index.txt")
            index.writeText(root.walkTopDown().filter { it.isFile && it != index }
                .map { it.relativeTo(root).invariantSeparatorsPath }.sorted().joinToString("\n"))
        }
    }
}
