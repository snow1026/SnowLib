[← README](../README.md)

# 성능 측정

어떤 기능이 서버의 시간을 쓰는지 콘텐츠의 이름까지 보여 줍니다.

```text
/snowlib perf 10
TPS 20.0 | MSPT 3.4 | 라이브러리로 실행한 작업 1.19ms/틱 (한 틱은 50ms)
0.753ms brain snowexample:soldier 591번, 최대 13.91ms
0.223ms task SnowLibrary Huds 79번, 최대 5.73ms
```

앞의 숫자는 한 틱마다 직접 쓴 평균 시간입니다. 안에서 실행한 다른 항목의 시간은 빠지므로 모두 더하면 전체가 됩니다. 자세한 표는 `plugins/SnowLibrary/perf`에 저장됩니다.

| 종류 | 내용 |
| --- | --- |
| `ability` `action` `brain` `mob` `hud` | 콘텐츠의 ID마다 |
| `event` `task` `command` `gui` | `SnowEvents`, `SnowScheduler`, 명령어, GUI로 실행한 플러그인의 코드. `task`는 클래스 이름까지 |
| `system` | 능력치, 상태, 게이지의 갱신 |
| `database` | 저장소 작업. 다른 스레드에서 하므로 틱과 관계없음 |
| `plugin` | 아래처럼 직접 이름 붙인 구간 |

## 내 코드 재기

```java
Perf.time(plugin, "길 찾기", () -> findPath(mob));

try (Perf.Span span = Perf.span(plugin, "저장")) { ... }

Perf.measure(Duration.ofSeconds(10)).thenAccept(report -> {
    for (PerfReport.Section section : report.sections()) getLogger().info(section.name() + " " + report.perTick(section) + "ms");
});

double tps = Perf.tps();      // 최근 5초
double mspt = Perf.mspt();    // Spigot에서는 -1
```

재지 않는 동안에는 거의 비용이 없으므로 코드에 남겨 두어도 됩니다. 치환자 `<tps>`도 있습니다.

## 느린 작업 알림

`config.yml`의 `perf.slow-ms: 20`은 작업 하나가 20ms를 넘으면 콘솔에 이름을 알립니다. 같은 작업은 1분에 한 번만 알립니다. 라이브러리를 거치지 않은 플러그인의 코드는 재지 못하므로, 서버 전체를 볼 때는 [spark](https://spark.lucko.me)를 함께 쓰세요.
