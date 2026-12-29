[← README](../README.md)

# 서버 관리

- [내장 관리 기능](#내장-관리-기능)
- [자동 리로드](#자동-리로드)
- [웹 편집기](#웹-편집기)

## 내장 관리 기능

SnowLibrary는 `snowlib.admin` 권한(OP 기본값)이 필요한 `/snowlib` 관리 명령을 제공합니다.

| 명령 | 설명 |
| --- | --- |
| `/snowlib info` | 플랫폼, Minecraft 버전, 선택된 버전 모듈 및 명령어·설정·GUI·치환자·액션·사용자 registry 개수 표시 |
| `/snowlib debug` | 모든 기능이 이 서버에서 동작하는지 점검 |
| `/snowlib reload [플러그인]` | 등록된 설정을 다시 읽음; 플러그인 이름을 생략하면 모두 reload |
| `/snowlib lang` | 읽은 번역과 빠진 글 표시 |
| `/snowlib save` | 저장 설정된 사용자 registry 저장 |
| `/snowlib give <ID> [개수] [대상]` | 커스텀 아이템, 새 블록, 가구 주기 |
| `/snowlib editor`, `/snowlib editor stop` | 웹 편집기 열기와 닫기 |
| `/snowlib mob spawn <몹> [개수] [레벨]`, `remove` | 커스텀 몹 소환, 주변 64블록에서 지우기 |
| `/snowlib action <대상> <액션>` | yml의 액션 하나를 바로 실행. 예: `currency gold +100` |
| `/snowlib inspect [대상]` | 능력치, 게이지, 트랙, 재화, 기술, 상태, 목표 보기 |
| `/snowlib structure <이름>` | region pos1과 pos2 사이를 인스턴스용 구조물로 저장 |
| `/snowlib blueprint save\|paste\|undo\|list\|layout` | [구조물](structures.md) 저장, 붙이기, 되돌리기, 방 배치 시험 |
| `/snowlib enchant item\|book <인챈트> [레벨]` | 손에 든 아이템에 커스텀 인챈트 붙이기, 책 받기 |
| `/snowlib pet give\|take <펫> [대상]`, `menu` | 펫 주기와 뺏기, 펫 창 열기 |
| `/snowlib ledger log\|undo\|rollback\|top` | [거래 기록](ledger.md) 보기와 되돌리기 |
| `/snowlib perf [초]` | [기능마다 쓰는 시간](performance.md) 재기 |
| `/snowlib network`, `find <플레이어>`, `send <서버> [대상]` | [연결된 서버](network.md) 보기, 찾기, 보내기 |
| `/snowlib npc create\|move\|delete <이름>` | NPC 만들기, 옮기기, 지우기 |
| `/snowlib region pos1`, `pos2`, `create\|delete <이름>` | 구역 만들기와 지우기 |
| `/snowlib hologram create\|move\|delete <이름>` | 홀로그램 만들기, 옮기기, 지우기 |
| `/snowlib cutscene point <이름> [초]` | 지금 보는 위치를 컷신에 추가 |
| `/snowlib cutscene play <장면> [대상]`, `stop [대상]` | 컷신 재생과 멈추기 |
| `/snowlib hud create <이름>` | 체력 바와 효과 목록이 있는 이미지 HUD를 `pack/hud`에 만들고 적용 |
| `/snowlib hud show\|hide <HUD> [대상]`, `list` | HUD 켜기와 끄기, 목록 보기 |
| `/snowlib pack build` | 리소스팩을 다시 만들고 결과와 경고 표시 |
| `/snowlib pack block <블록> [개수]` | 새 블록을 설치하는 아이템 받기 |
| `/snowlib pack info` | 마지막 빌드 결과와 배포 상태 표시 |
| `/snowlib pack send [대상]` | 플레이어에게 팩 다시 보내기 |
| `/snowlib gui <플러그인:이름> [대상]` | 등록된 GUI를 지정한 플레이어 또는 실행자에게 엶 |

### 2.0.0으로 올릴 때

- 재화의 기록이 `currency_log` 표에서 [거래 기록](ledger.md)의 `ledger` 표로 바뀌었습니다. 예전 표는 지우지 않으며, 새 기록은 재화 yml에 `log: false`를 적지 않으면 모두 남습니다.
- 한 MySQL을 여러 서버가 함께 쓰고 있었다면 [네트워크](network.md)를 켜세요.
- `Group`을 직접 구현한 플러그인은 `connected()`와 `invite(UUID)`를 추가해야 합니다. 보통의 플러그인은 바꿀 것이 없습니다.
- 시험판이므로 데이터를 백업하고 시험 서버에서 먼저 써 보세요.

### 시작 시 기능 점검

서버가 켜지고 3초 뒤에 텍스트, 아이템, GUI, 몹 모델, 리소스팩 배포 등을 실제로 한 번씩 실행해 보고 결과를 콘솔에 표시합니다. 평소에는 요약 한 줄과 실패한 항목만 나옵니다.

```yaml
startup-check: true   # false면 점검하지 않음
debug: false          # true면 모든 항목의 결과를 표시
```

실패한 항목이 있으면 그 기능만 이 서버 버전과 맞지 않는 것입니다. 오류 내용과 함께 [이슈](https://github.com/snow1026/SnowLib/issues)로 알려 주세요.

### 새 버전 알림

GitHub의 최신 정식 릴리스가 현재 버전보다 높으면 콘솔에 표시하고, `snowlib.admin` 권한이 있는 플레이어에게 접속할 때 알립니다. 서버 정보는 보내지 않습니다. `update-check.enabled`로 끌 수 있고 `update-check.interval-hours`(기본값 12)마다 다시 확인합니다.

## 자동 리로드

yml을 저장하면 2초쯤 뒤에 명령어 없이 적용됩니다. SnowLibrary의 `config.yml`, `content`, `lang`과 SnowLibrary로 설정을 읽는 다른 플러그인의 파일이 대상입니다. 리소스팩의 이미지는 `/snowlib pack build`로 적용하세요.

잘못 적으면 콘솔과 접속한 관리자에게 줄 번호와 고치는 방법을 알려 줍니다. 고칠 때까지 그 항목은 이전 내용으로 동작합니다.

```text
content/mobs/guard.yml 7번째 줄 [name: a: b]: 값 안에 ': '가 있습니다. 값을 따옴표로 감싸세요. 예: name: "a: b"
content/mobs/guard.yml 11번째 줄, 'soldier' 항목을 건너뜁니다: brain에 'detct'은(는) 쓸 수 없습니다. 혹시 'detect'인가요? ...
```

```yaml
auto-reload:
  enabled: true    # 저장하는 순간 적용되는 것이 부담스러운 서버에서는 false
  notify: true     # 접속한 관리자에게도 알림
```

## 웹 편집기

`/snowlib editor`를 실행하면 나오는 주소를 브라우저에서 엽니다. 아이템은 툴팁과 텍스처, 제작법은 조합 칸, GUI는 창 모양을 보며 고치고, 나머지는 YAML로 고칩니다. 저장하면 바로 서버에 적용되고 잘못된 값은 이유를 알려 줍니다.

- **주소를 아는 사람은 액션으로 콘솔 명령까지 실행시킬 수 있습니다.** 공유하지 마세요. 명령어를 실행할 때마다 새 주소로 바뀌고, 30분 동안 쓰지 않거나 `/snowlib editor stop`을 실행하면 닫힙니다.
- 기본으로 서버가 있는 컴퓨터에서만 접속됩니다. 다른 컴퓨터에서는 SSH 터널(`ssh -L 8164:127.0.0.1:8164 서버`)을 권장합니다. `editor.bind`를 `0.0.0.0`으로 바꾸면 직접 접속할 수 있지만 내용이 암호화되지 않습니다.
- 화면이나 YAML로 저장하면 그 항목 안의 주석이 사라집니다. 주석을 남기려면 "파일 직접 편집"을 쓰세요.
