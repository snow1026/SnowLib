// Bukkit에 의존하지 않는 리소스팩 변환 엔진. gson, snakeyaml, joml은 서버가 제공함
dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly("com.google.code.gson:gson:2.11.0")
    compileOnly("org.yaml:snakeyaml:2.2")
    compileOnly("org.joml:joml:1.10.8")

    testImplementation(project(":snowlib-api"))
    testImplementation("com.google.code.gson:gson:2.11.0")
    testImplementation("org.yaml:snakeyaml:2.2")
    testImplementation("org.joml:joml:1.10.8")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
