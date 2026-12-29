dependencies {
    compileOnly(project(":snowlib-api"))
    compileOnly(project(":snowlib-core"))
    compileOnly("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")
    compileOnly("io.netty:netty-transport:4.1.97.Final") // 서버에 들어 있음. 게임 포트로 리소스팩을 보낼 때 씀
}
