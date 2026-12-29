import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar

plugins {
    `java-library`
    id("com.vanniktech.maven.publish")
}

// 서버 없이 켤 라이브러리 본체. 따로 배포하지 않는 모듈이라 이 JAR에 함께 담음
val embedded = configurations.create("embedded") {
    isTransitive = false
    isCanBeConsumed = false
}

repositories {
    maven("https://repo.opencollab.dev/main/") { content { includeGroup("org.geysermc.cumulus") } }
}

dependencies {
    api(project(":snowlib-api"))
    api("org.mockbukkit.mockbukkit:mockbukkit-v1.21:4.116.3")
    api("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT") // MockBukkit이 흉내 내는 버전
    runtimeOnly("org.xerial:sqlite-jdbc:3.50.3.0") // 서버에는 들어 있음
    listOf(":snowlib-core", ":snowlib-pack", ":snowlib-plugin", ":mappings:platform:paper", ":mappings:version:v1_21_R7").forEach {
        embedded(project(it, "runtimeElements"))
    }
    compileOnly(files(embedded))
    testImplementation(files(tasks.jar)) // 사용자가 받는 것과 같은 JAR로 시험
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.3")
    testImplementation("com.github.fppt:jedis-mock:1.1.22") // 자바로 만든 가짜 Redis
    testImplementation("org.geysermc.cumulus:cumulus:1.1.2") // Floodgate에 들어 있음
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.0.3")
}

tasks {
    jar {
        dependsOn(embedded)
        from({ embedded.map { zipTree(it) } }) {
            exclude("META-INF/**", "plugin.yml", "editor/**", "example-pack/**")
        }
        duplicatesStrategy = DuplicatesStrategy.FAIL
    }
    test {
        useJUnitPlatform()
        classpath = classpath.minus(sourceSets.main.get().output) // JAR의 클래스와 겹치지 않게
    }
}

mavenPublishing {
    configure(JavaLibrary(javadocJar = JavadocJar.Javadoc(), sourcesJar = true))
    publishToMavenCentral()
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    pom {
        name.set("SnowLibrary Test")
        description.set("서버를 켜지 않고 SnowLibrary 플러그인을 시험하는 도구")
        url.set("https://github.com/snow1026/SnowLib")
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("snow1026")
                name.set("snow1026")
                url.set("https://github.com/snow1026")
            }
        }
        scm {
            url.set("https://github.com/snow1026/SnowLib")
            connection.set("scm:git:https://github.com/snow1026/SnowLib.git")
            developerConnection.set("scm:git:ssh://git@github.com/snow1026/SnowLib.git")
        }
    }
}
