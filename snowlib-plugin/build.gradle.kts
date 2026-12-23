plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

dependencies {
    implementation(project(":snowlib-api"))
    implementation(project(":snowlib-core"))
    implementation(project(":mappings:platform:folia"))
    implementation(project(":mappings:platform:paper"))
    implementation(project(":mappings:platform:spigot"))
    compileOnly("org.spigotmc:spigot-api:26.4.1-R0.1-SNAPSHOT")
}

tasks {
    shadowJar {
        archiveBaseName.set("SnowLibrary")
        archiveClassifier.set("")
        destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    }
    build { dependsOn(shadowJar) }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
}
