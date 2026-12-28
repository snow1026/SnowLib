rootProject.name = "snowlib"

include(":snowlib-api", ":snowlib-pack", ":snowlib-core", ":snowlib-plugin")
include(":snowlib-test") // 서버 없이 시험하는 도구
include(":snowlib-example") // 공개 API만 써서 만든 모의 플러그인. 배포하지 않음
include(":mappings:platform:paper", ":mappings:platform:paper-dialog", ":mappings:platform:spigot", ":mappings:platform:folia")

// mappings/version 아래 폴더는 build.gradle.kts만 있으면 자동으로 모듈이 됨
file("mappings/version")
    .listFiles { f -> f.isDirectory && f.resolve("build.gradle.kts").exists() }
    ?.sortedBy { it.name }
    ?.forEach { include(":mappings:version:${it.name}") }
