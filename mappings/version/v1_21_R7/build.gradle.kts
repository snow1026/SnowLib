import io.papermc.paperweight.userdev.ReobfArtifactConfiguration

plugins {
    id("io.papermc.paperweight.userdev")
}

// nms-versions 한 줄: <Provider 클래스> <시작 버전> <Java>
val (_, since, release) = file("src/main/resources/META-INF/snowlib/nms-versions")
    .readText().trim().split(Regex("\\s+"))

dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly(project(":snowlib-core"))
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(release.toInt()))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(release.toInt())
}

if (since.startsWith("1.")) {
    paperweight.reobfArtifactConfiguration = ReobfArtifactConfiguration.MOJANG_PRODUCTION
}
