plugins {
    `java-library`
    `maven-publish`
    kotlin("jvm") version "2.4.10"
}

java {
    withSourcesJar()
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    // 최소 지원 버전으로 컴파일
    compileOnly("org.spigotmc:spigot-api:26.4.1-R0.1-SNAPSHOT")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "snowlib-api"
            from(components["java"])
        }
    }
}
