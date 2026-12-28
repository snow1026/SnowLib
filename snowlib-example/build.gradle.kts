// SnowLibrary를 쓰는 플러그인의 예시. 실제 사용자처럼 snowlib-api만 참조함
dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")

    testImplementation(project(":snowlib-test")) // 서버를 켜지 않고 시험
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.0.3")
}

tasks {
    test { useJUnitPlatform() }
    jar {
        archiveBaseName.set("SnowExample")
        destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}
