import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `java-library`
    kotlin("jvm")
    id("com.vanniktech.maven.publish") version "0.37.0"
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-Xjdk-release=21")
    }
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT")
    compileOnly("org.jspecify:jspecify:1.0.0")
}

mavenPublishing {
    configure(KotlinJvm(javadocJar = JavadocJar.Javadoc(), sourcesJar = true))
    publishToMavenCentral()
    // Maven Central은 서명이 필수. 키가 없어도 publishToMavenLocal은 쓸 수 있게 함
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    pom {
        name.set("SnowLibrary API")
        description.set("Paper, Spigot, Folia 플러그인을 위한 명령어, 설정, GUI, 아이템, 리소스팩 API")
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
