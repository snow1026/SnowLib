[← README](../README.md)

# 서버 없이 시험하기

`snowlib-test`는 가짜 서버에 진짜 SnowLibrary를 켭니다. 기술, 피해, 상태, GUI, 명령어, 번역, 몹의 행동을 JUnit으로 몇 초 만에 확인할 수 있습니다.

```kotlin
dependencies {
    testImplementation("io.github.snow1026:snowlib-test:2.0.0-beta")
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.0.3")
}

tasks.test { useJUnitPlatform() }
```

`repositories`에 `mavenCentral()`과 `maven("https://repo.papermc.io/repository/maven-public/")`이 있어야 합니다. Java 21 이상에서 실행하세요.

## 첫 시험

```java
class MyPluginTest {
    private SnowTest test;
    private MyPlugin plugin;
    private PlayerMock player;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = test.load(MyPlugin.class); // 메인 클래스가 final이면 안 됨
        player = test.player("Snow");
    }

    @AfterEach
    void stop() { test.close(); }

    @Test
    void ymlHasNoMistakes() { test.assertNoWarnings(); }

    @Test
    void fireball() {
        Zombie zombie = test.spawn(Zombie.class, 0, 5);          // 남쪽으로 5칸
        Ability.fromId("fireball").learn(player, 1);
        assertEquals(Ability.Result.SUCCESS, Ability.fromId("fireball").cast(player));
        test.pass(Duration.ofSeconds(2));                        // 기다리지 않고 2초를 보냄
        assertTrue(zombie.getHealth() < 20);
    }

    @Test
    void shop() {
        test.command(player, "shop");
        assertEquals("상점", test.title(player));
        test.click(player, SnowGui.slot(2, 3));
        test.assertMessage(player, "샀습니다");
    }
}
```

## 할 수 있는 것

| 메서드 | 하는 일 |
| --- | --- |
| `tick(n)`, `pass(시간)`, `until(시간, 조건)` | 시간을 보냄. 대기시간, 상태, 예약한 작업이 함께 흐름 |
| `player(이름)`, `spawn(종류, x, z)`, `at(x, z)` | 평평한 월드에 플레이어와 엔티티 놓기 |
| `hit(공격자, 대상, 피해)` | 때리기. 피해 단계와 이벤트가 모두 적용됨 |
| `command`, `click`, `title`, `item` | 명령어와 GUI |
| `messages`, `actionBars`, `assertMessage` | 받은 글 |
| `warnings`, `assertNoWarnings` | 콘솔의 경고. 잘못 적은 yml도 여기서 드러남 |
| `server()`, `world()` | [MockBukkit](https://docs.mockbukkit.org)의 가짜 서버와 월드를 직접 다루기 |

SnowLibrary의 스케줄러로 예약한 작업에서 오류가 나면 시험도 실패합니다.

설정을 바꿔 켜려면 `SnowTest.start(Map.of("perf.slow-ms", 20))`처럼 `config.yml`의 값을 넘깁니다. 여러 서버를 잇는 코드는 네트워크를 켜지 않아도 서버 하나로 시험할 수 있습니다.

## 확인할 수 없는 것

- **움직임과 화면:** 밀려나기, 낙하, 파티클, 리소스팩의 모습은 없습니다. 블록은 모두 꽉 찬 정육면체로 봅니다. 몹은 찾은 길을 따라 정해진 빠르기로 움직입니다.
- **바닐라 피해:** `entity.damage()`를 직접 부르면 이벤트 없이 체력만 줄어듭니다. `test.hit`이나 `Combat.damage`를 쓰세요.
- **MockBukkit에 없는 기능:** 이런 메서드를 부르면 JUnit이 실패가 아니라 **건너뜀(skipped)** 으로 표시합니다. 결과에서 건너뛴 시험이 없는지 확인하세요. `SnowItem.save`로 저장한 커스텀 아이템을 다시 읽는 것과 구조물(`Blueprint`)도 아직 되지 않습니다.
- Minecraft 1.21.11을 흉내 내므로 다른 버전과 Folia는 [테스트 서버](development.md#테스트-서버-실행)에서 확인하세요.

예시 플러그인의 [SnowExampleTest.java](../snowlib-example/src/test/java/io/github/lumpq/snowexample/SnowExampleTest.java)를 참고하세요.
