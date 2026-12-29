[← README](../README.md)

# 개발

- [프로젝트 모듈](#프로젝트-모듈)
- [개발 및 검증](#개발-및-검증)

## 프로젝트 모듈

| 모듈 | 역할 |
| --- | --- |
| `snowlib-api` | 플러그인이 컴파일 시 사용하는 공개 Java API 및 Kotlin 확장 DSL |
| `snowlib-pack` | 리소스팩 변환 엔진. Bukkit에 의존하지 않아 서버 없이 테스트 가능 |
| `snowlib-core` | 명령어, 설정, GUI, 아이템, 레지스트리 등 플랫폼 공통 구현 |
| `snowlib-plugin` | 서버에 설치하는 `SnowLibrary` 플러그인; 공개 API와 플랫폼 구현을 단일 shaded JAR로 묶음 |
| `snowlib-test` | 서버 없이 플러그인을 시험하는 도구. 라이브러리 본체를 담아 따로 배포함 ([설명](testing.md)) |
| `snowlib-example` | 공개 API만 써서 만든 모의 플러그인. 배포하지 않음 |
| `mappings:platform:paper` | Paper 명령·텍스트·스케줄러 어댑터 |
| `mappings:platform:paper-dialog` | Paper 1.21.7 이상의 Dialog 화면 |
| `mappings:platform:spigot` | Spigot 명령·텍스트·스케줄러 어댑터 |
| `mappings:platform:folia` | Folia 리전·엔티티 스케줄러 어댑터 |
| `mappings:version:*` | Minecraft 버전별 아이템·registry·인벤토리 구현 |

## 개발 및 검증

전체 프로젝트는 Gradle 멀티 프로젝트입니다. 기본 검증 명령은 다음과 같습니다.

```shell
./gradlew build
```

### 테스트 서버 실행

방금 빌드한 플러그인을 넣어 Paper 서버를 켭니다. Paper는 처음 실행할 때 자동으로 내려받습니다.

```shell
./gradlew runServer                # 26.3
./gradlew runServer -Pmc=1.21.4    # 원하는 버전
```

버전마다 `.server/<버전>` 폴더에 월드와 설정을 따로 보관하며, 이 폴더는 Git에 포함되지 않습니다. 버전별로 처음 한 번은 EULA 안내와 함께 종료됩니다. [Minecraft EULA](https://aka.ms/MinecraftEULA)를 읽고 동의한다면 그 폴더의 `eula.txt`에서 `eula=true`로 바꾼 뒤 다시 실행하세요. 서버를 끄려면 콘솔에 `stop`을 입력합니다.

1.21 계열은 Java 21, 26.x는 Java 25로 실행합니다. 동작이 갈리는 버전은 다음과 같습니다.

| 버전 | 확인할 것 |
| --- | --- |
| 1.21.1 | custom model data 방식의 아이템 모델 |
| 1.21.3 | `item_model`과 갑옷이 처음 지원되는 버전 |
| 1.21.4 | 아이템 정의 파일(`items/*.json`) 방식 |
| 1.21.11 | 여러 축으로 회전한 모델 |
| 26.3 | Java 25와 최신 안정 버전 |

### 새 버전 배포

1. [gradle.properties](../gradle.properties)의 `version`을 올립니다. `plugin.yml`, JAR 이름, Maven 버전에 모두 적용됩니다.
2. 커밋하고 푸시한 뒤 같은 버전의 태그를 푸시합니다. GitHub Actions가 빌드와 테스트를 거쳐 JAR을 릴리스에 올립니다.

   ```shell
   git tag v2.0.0-beta
   git push origin v2.0.0-beta
   ```

   **릴리스가 만들어지면 이전 버전을 쓰는 서버에 새 버전 알림이 나갑니다.** `v2.0.0-beta`처럼 뒤에 이름을 붙이면(`version`도 `2.0.0-beta`) 시험판으로 올라가고 알리지 않습니다. 태그와 `version`이 다르면 릴리스를 만들지 않습니다. 태그 없이 빌드만 확인하려면 GitHub의 Actions 화면에서 Release를 직접 실행하세요.
3. 개발자용 API를 Maven Central에 올립니다. 올리기 전에 이 컴퓨터에서만 써 보려면 `./gradlew :snowlib-api:publishToMavenLocal :snowlib-test:publishToMavenLocal`을 실행하고, 쓰는 프로젝트의 `repositories`에 `mavenLocal()`을 넣으세요.

```shell
./gradlew :snowlib-api:publishToMavenCentral :snowlib-test:publishToMavenCentral                       # 업로드만. 웹에서 확인 후 게시
./gradlew :snowlib-api:publishAndReleaseToMavenCentral :snowlib-test:publishAndReleaseToMavenCentral   # 업로드 후 바로 게시
```

**Maven Central에 게시한 버전은 지우거나 바꿀 수 없습니다.** 처음 한 번은 다음 준비가 필요합니다.

1. [Central Portal](https://central.sonatype.com)에 가입하고 namespace `io.github.snow1026`을 인증합니다. GitHub 계정 `snow1026`으로 로그인하면 됩니다.
2. Portal의 계정 메뉴에서 user token을 만듭니다.
3. GPG 키를 만들고 공개 키를 `keyserver.ubuntu.com`에 올립니다.
4. 저장소가 아닌 `~/.gradle/gradle.properties`에 적습니다. **이 값들은 절대 커밋하지 마세요.**

```properties
mavenCentralUsername=<token 이름>
mavenCentralPassword=<token 비밀번호>
signingInMemoryKey=<ASCII 형식 비밀 키에서 머리글과 줄바꿈을 뺀 내용>
signingInMemoryKeyPassword=<키 비밀번호>
```

게시한 뒤에는 다른 개발자가 `mavenCentral()`만으로 `compileOnly("io.github.snow1026:snowlib-api:<버전>")`을 사용할 수 있습니다.

### 새 Minecraft 버전 추가

`newVersion` 작업은 기존 버전 모듈을 복사해 새 모듈을 만듭니다. `mappings/version` 아래에서 `build.gradle.kts`가 있는 폴더는 자동으로 프로젝트에 포함됩니다.

```shell
./gradlew newVersion -Pid=<새 모듈> -Pfrom=<복사할 모듈> -Psince=<시작 버전> -Pbundle=<Paper 개발 번들 버전> -Pjava=<Java 버전>
```

`-Pjava`를 생략하면 원본 모듈의 값을 사용합니다. 모듈 정보는 `src/main/resources/META-INF/snowlib/nms-versions`에 `<Provider 클래스> <시작 버전> <Java 버전>` 한 줄로 기록됩니다. 생성 후 빌드하고 달라진 API만 수정하세요. Java 버전은 이 파일의 값이 컴파일에도 사용됩니다.

### 검증 범위

단위 테스트는 리소스팩 엔진(`snowlib-pack`), 계산과 오류 안내(`snowlib-core`), 몹의 행동과 번역(`snowlib-test`), 예시 플러그인(`snowlib-example`)에 있습니다. 가짜 서버를 쓰므로 빌드 성공만으로 실제 서버의 동작까지 보장하지는 않습니다. 최종 검증은 해당 Paper·Spigot·Folia 버전의 테스트 서버에서 플러그인 로딩, 명령어 등록, GUI 이벤트, 재시작 후 영속 데이터 복구를 확인하세요.