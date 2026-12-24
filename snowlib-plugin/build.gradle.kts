plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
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
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}
