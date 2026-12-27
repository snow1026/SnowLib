// SnowLibrary를 쓰는 플러그인의 예시. 실제 사용자처럼 snowlib-api만 참조함
dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
}

tasks {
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
