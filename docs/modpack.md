# 편들 서버 모드팩

플레이어가 편들 서버에 들어오는 데 필요한 클라이언트 모드 묶음과 배포 방법을 정리한다.

## 구성 (0.4.0)

| 모드 | 버전 | 받는 곳 | 라이선스 | 비고 |
| --- | --- | --- | --- | --- |
| Fabric Loader | 0.20.1 (MC 26.3) | Fabric meta | Apache-2.0 | 런처 프로필 버전 |
| Fabric API | 0.169.4+26.3 | Modrinth | Apache-2.0 | |
| 편들 클라 모드 (pyundlekit-client) | 0.4.1 | 설치기·mrpack에 포함 | 자체 | 서버 접속에 필수. 서버가 0.4.0 미만이면 업데이트 안내와 함께 막음(`clientMod.minVersion`) |
| Simple Voice Chat | fabric-2.6.28+26.3 (beta) | Modrinth | All Rights Reserved | 재배포 금지라 Modrinth에서 직접 받음. 26.3용은 아직 beta만 있음 |
| Sodium | 0.9.4+mc26.3 | Modrinth | Polyform Shield 1.0.0 | 클라 전용 렌더링 최적화. 재배포 대신 Modrinth에서 받음 |
| Lithium | 0.26.6+mc26.3 | Modrinth | LGPL-3.0 | 게임 로직 최적화 |
| FerriteCore | 9.0.0 | Modrinth | MIT | 메모리 절약 |

버전과 해시는 `scripts/modpack/pack.json`에 고정한다. 외부 모드는 재배포하지 않고 설치할 때 Modrinth에서 받아 sha512를 확인한다.

## 배포물

`python scripts/modpack/build.py`를 실행하면 `.local/modpack/dist/`에 두 파일이 생긴다. 편들 클라 모드는 먼저 `client-mod`에서 빌드해 둔다.

| 파일 | 대상 | 하는 일 |
| --- | --- | --- |
| `pyundle-setup-<버전>.bat` | 공식 런처 (Windows) | 더블클릭 한 번으로 Fabric 버전 설치, 모드 설치, 런처에 "편들 서버 (fabric-<로더>-<마크>)" 프로필 추가(게임 폴더 `%APPDATA%\.minecraft-pyundle`), 서버 목록 맨 위에 서버 추가, 처음 설치면 원래 `.minecraft`의 게임 설정을 가져옴(없으면 한국어 설정) |
| `pyundle-<버전>.mrpack` | Modrinth App, Prism Launcher | 외부 모드는 다운로드 참조, 편들 클라 모드와 서버 목록은 overrides |

설치기 동작:

* 관리자 권한이 필요 없다. 런처가 켜져 있으면 끄라고 안내하고 기다린다(런처가 꺼질 때 프로필 파일을 덮어쓰기 때문).
* 끝나면(0.4.1부터) 공식 런처를 연다. 새 프로필이 lastUsed가 가장 최근이라 골라진 채로 열린다. MS Store/Xbox 앱 런처(`shell:AppsFolder\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft`)를 먼저 찾고, 없으면 `MinecraftLauncher.exe`(Program Files (x86), Program Files, LocalAppData\Programs)를 찾는다. 못 찾으면 직접 켜라고 안내한다. 게임 실행과 로그인은 런처가 한다. 게임이 켜지면 클라 모드가 타이틀 화면에서 3초 뒤 서버에 접속한다(실행마다 한 번, Esc 취소, 설정 > 일반에서 끄기).
* 설치기는 처음 한 번만 실행하면 된다. 새 PC에 설치하거나 업데이트가 나오면 다시 실행한다.
* 자동 업데이트(0.3.0부터): 시작할 때 GitHub API `repos/shyunku/minecraft-pyundlekit/releases`(베타라 latest 대신 목록)에서 `pyundle-setup-<버전>.bat` 자산을 찾아 버전 번호가 가장 높은 것을 고른다. 자기보다 높으면 `%TEMP%`에 받아(크기·sha256 digest 확인, 이 리포 릴리스 다운로드 주소만 허용) 새 창에서 실행하고 지금 창은 닫힌다. 새 설치기는 설치를 마친 뒤 플레이어가 받아둔 설치기 파일을 새 이름의 최신 파일로 바꾼다. 업데이트로 실행된 설치기는 다시 확인하지 않는다(`PYUNDLE_UPDATED`). 오프라인·API 제한·다운로드 실패면 지금 버전으로 그대로 설치한다.
* 다시 실행하면 업데이트로 동작한다. 설치기가 넣은 모드와 같은 모드의 예전 버전만 지우고, 사용자가 직접 넣은 모드·설정·월드·서버 목록은 그대로 둔다.
* 런처 프로필은 `launcher_profiles.json`의 키 `pyundle`로 찾아 이름·버전만 갱신하므로 중복으로 생기지 않는다. 이름은 "편들 서버 (fabric-0.20.1-26.3)"처럼 설치하는 Fabric·마크 버전으로 만든다. Fabric 공식 설치기를 쓰지 않으므로 별도 `fabric-loader-...` 프로필도 생기지 않는다.
* 게임 설정(소리·그래픽·키): 편들 게임 폴더에 `options.txt`가 없으면 `%APPDATA%\.minecraft\options.txt`를 복사한다(원본은 읽기만). 이미 있으면 가져올지 한 번 묻고 기본은 그대로 둔다. 가져오면 기존 파일을 `options.txt.pyundle-bak-<시각>`으로 남긴다. 복사 전에 게임이 켜져 있으면 끄라고 안내하고 기다린다.
* 런처 프로필 파일과 서버 목록을 고치기 전에 `.pyundle-bak` 백업을 남긴다.
* 오류는 한국어로 원인을 보여 준다(인터넷 연결, 런처 미설치, 파일 손상 등).
* 내려받은 `.bat`는 Windows SmartScreen이나 브라우저가 경고할 수 있다. 코드 서명은 하지 않았다.
* 테스트용 환경 변수: `PYUNDLE_MC_DIR`(런처 폴더, 지정하면 런처·게임 실행 확인을 건너뜀), `PYUNDLE_GAME_DIR`(게임 폴더), `PYUNDLE_RELEASES_API`·`PYUNDLE_RELEASES_PREFIX`(가짜 릴리스 목록과 허용할 다운로드 주소 앞부분), `PYUNDLE_NO_UPDATE=1`(업데이트 확인 안 함), `PYUNDLE_NO_PAUSE=1`(끝에 멈추지 않고 업데이트도 같은 창에서 실행).

보이스챗 말하기 키는 설치기가 정하지 않는다. 처음 서버에 들어가 V를 누르면 Simple Voice Chat 첫 설정 화면에서 누르고 말하기·자동 감지와 키를 고른다. 편들 메뉴는 0.4.1부터 Tab이라 Simple Voice Chat의 마이크 끄기 기본 키 M과 겹치지 않는다. 0.4.0이 K로 옮겨 둔 마이크 끄기는 0.4.1이 한 번 M으로 되돌린다.

## 공지 초안

```
편들 서버 0.4.0 업데이트 (합류·거래) + 0.3.0 갈증
받는 곳: https://github.com/shyunku/minecraft-pyundlekit/releases/tag/v0.4.0-beta
위키: https://mc-pyundle.shyunku.com

이번 업데이트는 필수! 0.4.0 안 깔면 서버 못 들어감
1. 마인크래프트 런처 완전히 끄기
2. 받아 둔 설치기 다시 실행 (알아서 최신으로 바뀜)
   없으면 위 링크에서 pyundle-setup-0.4.0.bat 받아서 더블클릭
   (크롬이 막으면 "유지", 파란 경고창 뜨면 "추가 정보" → "실행")
3. "설치 끝!" 뜨면 런처 켜고 "편들 서버 (fabric-0.20.1-26.3)" 골라서 플레이

0.4.0 합류·거래
- 친구: 10칸 안에서 만난 사람한테 친구 요청 → 수락하면 친구. 친구끼리 서로 위치 보임 (사람마다 숨기기 가능)
- 화면 위 가운데 위치 표시줄: 방향이 +X, -Z 같은 좌표축으로 나오고, 친구 이름·거리도 뜸
- 좌표 50개 저장, 친구한테 보내기, 길 안내 (도착하면 알아서 꺼짐)
- Shift 누르고 사람 쳐다보면 친구 요청·거래 요청 메뉴
- 직접 거래: 16칸 안, 상자처럼 클릭·쉬프트·드래그로 올리고 둘 다 확정하면 3초 뒤 교환
- 자유시장: 물건 맡겨 두고 원하는 물건 적어 두면 다른 사람이 언제든 거래 가능. 받은 건 받을 물건함으로
- 알림 카드: 오른쪽 아래에 뜨고 Tab 누르면 바로 열림. 거래 요청은 Tab = 수락
- 편들 메뉴 키가 Tab으로 바뀜 (바닐라 플레이어 목록 대신). 음성 채팅 마이크 끄기는 그대로 M
- 처음 들어오는 사람은 로딩 끝나면 바로 자기 시작 지점에서 시작

0.3.0 갈증 (못 본 사람용)
- 허기 위 물방울 10개. 움직이면 줄고, 0 되면 체력 깎임
- 물병 +6 (가끔 배탈), 끓인 물 +10 (물병을 화로에), 수박·꿀병·우유·수프 등으로 채움
- 갈증 낮으면 체력 자연 회복 안 됨

자세한 건 위키 참고. Tab 키 = 편들 메뉴
```
