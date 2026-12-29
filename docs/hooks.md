[← README](../README.md)

# 땅 보호와 Bedrock

- [땅 보호](#땅-보호)
- [내 땅 플러그인 연결하기](#내-땅-플러그인-연결하기)
- [WorldGuard](#worldguard)
- [Bedrock](#bedrock)

## 땅 보호

SnowLibrary의 [구역](content.md#구역), WorldGuard, 직접 연결한 땅 플러그인을 한 번에 확인합니다.

```java
if (!Protection.canBuild(player, block.getLocation())) return;    // 코드로 블록을 바꾸기 전에
Protection.canInteract(player, location);
Protection.canAttack(player, other);                              // 두 사람이 선 자리를 모두 확인
List<String> here = Protection.regions(player.getLocation());
```

알아서 지켜지는 것:

- 싸움을 막은 땅에서는 기술이 플레이어를 대상으로 삼지 않습니다. 기절이나 밀치기처럼 피해가 없는 효과도 걸리지 않습니다.
- 기술을 막은 땅에서는 `cast`가 `PREVENTED`를 돌려줍니다.
- 탈것을 막은 땅에서는 펫과 `Mount`를 탈 수 없습니다.

SnowLibrary의 구역에서는 `flags: {pvp: false, abilities: false, mounts: false}`로 정합니다.

## 내 땅 플러그인 연결하기

```java
Protection.register(plugin, (player, at, action) -> {
    Claim claim = claims.at(at);
    return claim == null || claim.isMember(player) || action == Protection.Action.RIDE;
});
```

자주 불리므로 메모리에 있는 값으로 바로 답하세요. 오류가 나면 콘솔에 알리고 더 부르지 않습니다.

## WorldGuard

설치되어 있으면 알아서 연결됩니다. 플래그 두 개가 추가됩니다.

```text
/rg flag spawn snow-abilities deny
/rg flag spawn snow-mounts deny
```

`if: region spawn` 조건은 WorldGuard의 구역 이름에도 쓸 수 있습니다.

## Bedrock

Geyser로 접속한 플레이어를 구분하고 화면을 맞춥니다.

```java
if (Bedrock.is(player)) SnowText.of("화면의 버튼을 누르세요").send(player);
```

- 이 서버에 Floodgate가 있으면 `SnowInput`, `SnowForm`, 대화의 선택지가 Bedrock의 화면으로 열립니다. 코드는 바꾸지 않아도 됩니다.
- Java의 리소스팩을 쓸 수 없으므로 팩을 보내지 않고, 이미지 HUD, 글리프, GUI의 배경을 뺍니다. 보스바와 사이드바 HUD는 그대로 보입니다.
- yml에서는 `if: bedrock`, `if: "!bedrock"`으로 나누고, `<client>`는 `java`나 `bedrock`이 됩니다.
- Floodgate를 프록시에만 설치했다면 구분은 되지만 화면은 Java와 같은 방식으로 열립니다. 프록시와 서버에 같은 `key.pem`을 넣고 서버에도 설치하는 것을 권장합니다.
