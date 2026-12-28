[← README](../README.md)

# 여러 서버 연동

- [준비](#준비)
- [서버와 플레이어](#서버와-플레이어)
- [주고받기](#주고받기)
- [함께 보는 값](#함께-보는-값)
- [한 서버에서만 실행하기](#한-서버에서만-실행하기)
- [저장된 값이 이어지는 방법](#저장된-값이-이어지는-방법)
- [이미 이어지는 기능](#이미-이어지는-기능)
- [주의할 점](#주의할-점)

Velocity나 BungeeCord 뒤의 여러 서버를 하나처럼 다룹니다. 네트워크를 켜지 않은 서버에서도 같은 코드가 "서버가 하나뿐인 네트워크"로 동작하므로 따로 나누어 만들 필요가 없습니다.

## 준비

Redis 하나와, 모든 서버가 함께 쓰는 MySQL 하나가 필요합니다. 서버마다 `plugins/SnowLibrary/config.yml`을 고치고 다시 켜세요. 프록시에는 아무것도 설치하지 않습니다.

```yaml
storage: {type: mysql, host: 10.0.0.2, database: minecraft, user: snow, password: "..."}
network:
  enabled: true
  server: survival          # velocity.toml의 servers에 적은 이름. 서버마다 달라야 함
  group: survival           # 같은 역할의 서버끼리 같은 이름. 예: lobby
  redis: {host: 10.0.0.2, port: 6379, password: "..."}
  sync: [inventory, ender_chest, experience, health, food, effects]   # 바닐라의 값도 이어지게 할 때
```

- Velocity는 `bungee-plugin-message-channel = true`(기본값)여야 서버를 옮길 수 있습니다.
- Redis는 비밀번호를 정하고 외부에서 접속할 수 없게 막으세요. Redis에 접속할 수 있는 사람은 네트워크의 알림을 모두 보고 보낼 수 있습니다.
- `network.sync`를 처음 켜면 먼저 접속한 서버의 인벤토리가 기준이 됩니다.

## 서버와 플레이어

```java
Network.send(player, "survival");
Network.sendToGroup(player, "lobby");                    // 접속자가 가장 적은 로비
Network.teleport(player, friendId);                      // 어느 서버에 있든 친구 옆으로

NetworkLocation home = NetworkLocation.of(player.getLocation());   // 서버 이름까지 담은 위치
Network.teleport(player, home).thenAccept(moved -> ...);

Network.player("Steve").ifPresent(found -> player.sendMessage(found.server()));
Network.message(uuid, "<green>친구 요청이 왔습니다");      // 접속해 있어 보냈으면 true
Network.broadcast("<yellow>[관리자] ...", "myplugin.staff");

Network.property("map", "desert");                       // 서버 목록에 보여 줄 값
Network.open(false);                                     // 게임 중. sendToGroup에서 빠짐
for (NetworkServer server : Network.servers("arena")) server.property("map", "대기 중");
```

`NetworkPlayerEvent`(접속, 이동, 퇴장)와 `NetworkServerEvent`(서버 켜짐, 꺼짐)는 모든 서버에서 호출됩니다. 퇴장은 서버를 옮기는 중인지 확인하느라 3초쯤 늦습니다.

`Network.command("lobby", "say 안녕")`은 받는 서버가 `network.remote-commands: true`일 때만 실행됩니다.

## 주고받기

```java
record Notice(String title, int minutes) {}

NetChannel<Notice> notices = NetChannel.of(plugin, "notice", Notice.class);
notices.listen((notice, server) -> Bukkit.broadcastMessage(notice.title()));
notices.send(notice);                   // 다른 모든 서버
notices.sendAll(notice);                // 이 서버까지
notices.sendTo("lobby", notice);        // 받았으면 true

NetChannel<String> stock = NetChannel.of(plugin, "stock", String.class);
stock.answer(Integer.class, item -> CompletableFuture.completedFuture(count(item)));
stock.ask("survival", "diamond", Integer.class).thenAccept(count -> ...);
```

## 함께 보는 값

```java
SharedMap<Integer> votes = SharedMap.of(plugin, "votes", Integer.class);
votes.get("desert");                                             // 메모리에서 바로
votes.update("desert", old -> old == null ? 1 : old + 1);        // 동시에 바꿔도 하나도 잃지 않음
votes.put("event", 1, Duration.ofMinutes(10));                   // 10분 뒤 사라짐
votes.onChange((key, value) -> board.refresh());

DataMap<Warp> warps = DataMap.of(plugin, database, "warps", Warp.class).synced();   // MySQL에 저장하고 바로 반영
```

| 쓸 곳 | 고를 것 |
| --- | --- |
| 투표, 대기열, 잠깐 쓰는 상태 | `SharedMap` |
| 워프, 상점, 땅처럼 꼭 남아야 하는 값 | `DataMap.synced()` |
| 플레이어마다의 값 | `PlayerData`(MySQL) |

## 한 서버에서만 실행하기

```java
Network.once("daily-reset", Duration.ofMinutes(5), this::reset);   // 모든 서버가 같은 때 불러도 한 번

Network.lock("auction", Duration.ofSeconds(10)).thenAccept(found -> found.ifPresent(lock -> {
    try (lock) { settle(); }
}));
```

## 저장된 값이 이어지는 방법

프록시로 서버를 옮기면 새 서버의 로그인이 이전 서버의 퇴장보다 **먼저** 일어납니다. 그대로 두면 저장되기 전의 값을 읽어 재화가 되돌아가거나 복사됩니다. SnowLibrary는 플레이어마다 한 서버만 값을 고치게 합니다.

1. 새 서버가 로그인을 잠깐 멈추고 이전 서버에 넘겨 달라고 합니다.
2. 이전 서버는 창을 닫고 `NetworkHandoffEvent`를 부른 뒤 모든 `PlayerData`를 저장하고, 플레이어가 더는 아이템이나 재화를 바꾸지 못하게 합니다.
3. 새 서버가 저장된 값을 읽고 접속을 마칩니다. 보통 1초가 걸리지 않습니다.

플러그인이 만든 `PlayerData`에도 똑같이 적용됩니다. 나갈 때 `PlayerQuitEvent`에서 값을 담았다면 `NetworkHandoffEvent`에서도 담으세요.

다른 서버에 접속한 플레이어의 값을 `PlayerData.edit`로 고치면 실패합니다. 재화는 `currency.add(uuid, 100, "이유")`가 접속한 서버에 알아서 맡깁니다.

## 이미 이어지는 기능

- 능력치, 재화, 트랙, 목표, 펫, 기술 같은 [구성 요소](systems.md)의 플레이어 값
- 파티와 길드: 구성원, 역할, 값, `broadcast`가 모든 서버에 바로 반영됩니다. `group.invite(uuid)`로 다른 서버의 플레이어를 초대하고 `GroupEvent`의 `INVITE`에서 안내를 보냅니다. `group.connected()`는 모든 서버의 접속자입니다.
- 순위표(1분마다)와 우편함

상점의 `stock`, `limit`과 쿨다운은 서버마다 따로입니다.

## 주의할 점

- Redis가 끊기면 다시 연결될 때까지 접속을 막습니다. 값이 되돌아갈 위험을 받아들이고 접속을 허용하려면 `network.strict-sessions: false`로 바꾸세요. 이미 접속한 플레이어는 그대로 놀 수 있습니다.
- 서버가 갑자기 꺼지면 마지막으로 저장한 값(최대 5분 전, 인벤토리는 1분 전)부터 이어집니다.
- 연결이 끊긴 동안 보낸 `NetChannel`의 알림은 다시 보내지 않습니다.
- 모든 서버의 SnowLibrary와 플러그인 버전을 같게 맞추세요.
