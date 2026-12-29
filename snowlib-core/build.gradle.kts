repositories {
    // 연동하는 플러그인의 API. 있을 때만 쓰므로 JAR에 넣지 않음
    maven("https://maven.enginehub.org/repo/") { content { includeGroupByRegex("com\\.sk89q\\..*") } }
    maven("https://repo.opencollab.dev/main/") { content { includeGroup("org.geysermc.cumulus") } }
}

dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly(project(":snowlib-pack"))
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
    compileOnly("org.jspecify:jspecify:1.0.0")
    for (name in listOf("com.sk89q.worldguard:worldguard-core:7.0.13", "com.sk89q.worldguard:worldguard-bukkit:7.0.13", "com.sk89q.worldedit:worldedit-core:7.3.10", "com.sk89q.worldedit:worldedit-bukkit:7.3.10",
        "org.geysermc.cumulus:cumulus:1.1.2")) {
        compileOnly(name) { isTransitive = false }
    }

    testImplementation(project(":snowlib-api"))
    testImplementation("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
