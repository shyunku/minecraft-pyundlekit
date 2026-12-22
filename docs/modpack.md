# 편들 서버 모드팩

플레이어가 편들 서버에 들어오는 데 필요한 클라이언트 모드 묶음과 배포 방법을 정리한다.

## 구성 (0.8, 파일 버전 0.8.0)

| 모드 | 버전 | 받는 곳 | 라이선스 | 비고 |
| --- | --- | --- | --- | --- |
| Fabric Loader | 0.20.1 (MC 26.3) | Fabric meta | Apache-2.0 | 런처 프로필 버전 |
| Fabric API | 0.169.4+26.3 | Modrinth | Apache-2.0 | |
| 편들 클라 모드 (pyundlekit-client) | 0.8.0 | 키트·mrpack에 포함 | 자체 | 서버 접속에 필수. 서버가 0.8.0 미만이면 업데이트 안내와 함께 막음(`clientMod.minVersion`). 0.6부터는 막힐 때 키트를 켜서 자동 업데이트 |
| Simple Voice Chat | fabric-2.6.28+26.3 (beta) | Modrinth | All Rights Reserved | 재배포 금지라 Modrinth에서 직접 받음. 26.3용은 아직 beta만 있음 |
| Sodium | 0.9.4+mc26.3 | Modrinth | Polyform Shield 1.0.0 | 클라 전용 렌더링 최적화. 재배포 대신 Modrinth에서 받음 |
| Lithium | 0.26.6+mc26.3 | Modrinth | LGPL-3.0 | 게임 로직 최적화 |
| FerriteCore | 9.0.0 | Modrinth | MIT | 메모리 절약 |

모든 업데이트는 모드 업데이트가 필수다(2026-12-22 사용자). 릴리스마다 `clientMod.minVersion`을 그 릴리스 버전으로 올린다.

버전과 해시는 `scripts/modpack/pack.json`에 고정한다. 외부 모드는 재배포하지 않고 설치할 때 Modrinth에서 받아 sha512를 확인한다.

## 배포물

`python scripts/modpack/build.py`를 실행하면 `.local/modpack/dist/`에 세 파일이 생긴다. 편들 클라 모드는 먼저 `client-mod`에서 빌드해 두고, 키트 빌드에는 .NET SDK가 필요하다.

| 파일 | 대상 | 하는 일 |
| --- | --- | --- |
| `pyundle-kit-<버전>.exe` | 공식 런처 (Windows) | 편들 마크 서버 키트. 창이 있는 설치·업데이트 프로그램(`scripts/kit`, C# WPF, .NET Framework 4.8). 팩 잠금 파일과 편들 클라 모드가 안에 들어 있다 |
| `pyundle-setup-<버전>.bat` | 0.5 이하 설치기 | 다리 파일. 옛 설치기는 릴리스에서 이 이름만 찾으므로, 같은 릴리스의 키트를 받아 `--updated --origin <옛 설치기>`로 켠다 |
| `pyundle-<버전>.mrpack` | Modrinth App, Prism Launcher | 외부 모드는 다운로드 참조, 편들 클라 모드와 서버 목록은 overrides |

키트 동작:

* 관리자 권한이 필요 없다. 런처나 게임이 켜져 있으면 끄라는 화면을 띄우고, 꺼지면 저절로 이어서 설치한다(런처가 꺼질 때 프로필 파일을 덮어쓰고, 게임이 켜져 있으면 모드 파일이 잠기기 때문).
* 순서: 새 키트 확인 → 시작 화면(처음 설치면 "기존 마크 설정 가져오기" 체크가 켜진 채, 재설치면 꺼진 채) → Fabric 버전 설치 → 모드 받기 → 서버 목록·게임 설정 → 런처 프로필 → 끝 화면.
* 끝 화면: [런처 열기]는 공식 런처를 편들 프로필이 골라진 채로 연다(MS Store/Xbox 앱 런처를 먼저 찾고, 없으면 `MinecraftLauncher.exe`). "게임 실행 후 바로 서버 접속" 체크는 클라 모드 설정 `config/pyundlekit-client.json`의 `autoConnect`를 읽고 쓴다(파일이 없으면 켜짐).
* 자동 업데이트: 켜자마자 GitHub API `repos/shyunku/minecraft-pyundlekit/releases`에서 `pyundle-kit-<버전>.exe` 자산 중 가장 높은 버전을 찾는다. 자기보다 높으면 `%TEMP%`에 받아(크기·sha256 digest 확인, 이 리포 릴리스 다운로드 주소만 허용) `--updated --origin <처음 켠 파일>`로 켜고 지금 창은 닫힌다. 실패하면 지금 버전으로 설치한다.
* 설치가 끝나면 자기 사본을 `%LOCALAPPDATA%\Pyundle\pyundle-kit.exe`에 두고, 처음 켠 설치기 파일(옛 `pyundle-setup-*.bat`이나 옛 `pyundle-kit-*.exe`)을 새 키트 파일로 바꾼다.
* 튕기면 자동 업데이트(0.6부터): 서버가 버전이 낮은 모드를 막을 때 킥 0.5초 전에 `{"t":"update","min":...}`를 보낸다. 0.6+ 클라 모드는 끊김 화면 대신 "서버가 업데이트됐습니다 / 10초 뒤 자동 업데이트 [지금] [취소]"를 띄우고, `%LOCALAPPDATA%\Pyundle\pyundle-kit.exe`만 `--auto`로 켠 뒤 게임을 닫는다. 서버는 경로나 명령을 보내지 않는다. 키트가 없으면 서버 킥 문구가 그대로 보인다.
* `--auto`: 시작 화면 없이 게임이 꺼지길 기다렸다 설치한다. 런처가 켜져 있고 프로필 버전이 맞으면 프로필은 건드리지 않는다. 끝나면 런처를 열고 8초 뒤 닫힌다. 플레이 버튼은 플레이어가 누른다(공식 런처에 프로필 바로 실행 옵션이 없다).
* 다시 실행하면 업데이트로 동작한다. 키트가 넣은 모드와 같은 모드의 예전 버전만 지우고, 사용자가 직접 넣은 모드·설정·월드·서버 목록은 그대로 둔다.
* 런처 프로필은 `launcher_profiles.json`의 키 `pyundle`로 찾아 이름·버전만 갱신한다. 이름은 "편들 서버 (fabric-0.20.1-26.3)"처럼 만든다.
* 게임 설정: 가져오기를 고르면 `%APPDATA%\.minecraft\options.txt`를 복사한다(이미 있던 파일은 `options.txt.pyundle-bak-<시각>`으로 남김). 언어는 en_us이거나 없으면 한국어로 맞추고, 직접 고른 다른 언어는 그대로 둔다. 0.6 전에 설치한 폴더의 en_us는 한 번만 바꾼다(`.pyundle-lang` 표시).
* 런처 프로필 파일과 서버 목록을 고치기 전에 `.pyundle-bak` 백업을 남긴다.
* 코드 서명은 하지 않았다(유료). SmartScreen·스마트 앱 컨트롤 경고는 위키에서 안내한다.
* 테스트용 환경 변수: `PYUNDLE_MC_DIR`(런처 폴더, 지정하면 런처·게임 실행 확인을 건너뜀), `PYUNDLE_GAME_DIR`(게임 폴더), `PYUNDLE_KIT_HOME`(키트 사본 위치), `PYUNDLE_RELEASES_API`·`PYUNDLE_RELEASES_PREFIX`(가짜 릴리스 목록과 허용할 다운로드 주소 앞부분), `PYUNDLE_NO_UPDATE=1`, `PYUNDLE_LAUNCH_DRYRUN=1`(런처를 찾기만 함), `PYUNDLE_TEST_FLOW=1`(시작·끝 화면 버튼을 저절로 누름), `PYUNDLE_SHOT=<폴더>`(화면마다 PNG 저장). 다리 .bat은 `PYUNDLE_KIT_URL`로 받을 주소를 바꾼다.

보이스챗 말하기 키는 설치기가 정하지 않는다. 처음 서버에 들어가 V를 누르면 Simple Voice Chat 첫 설정 화면에서 누르고 말하기·자동 감지와 키를 고른다. 편들 메뉴는 0.4.1부터 Tab이라 Simple Voice Chat의 마이크 끄기 기본 키 M과 겹치지 않는다. 0.4.0이 K로 옮겨 둔 마이크 끄기는 0.4.1이 한 번 M으로 되돌린다.

## 공지 초안

0.8 초안(#50, 2026-12-22 배포, 디스코드 공지는 사용자가 올림):

```
편들 서버 0.8 업데이트 (조리 냄비 + 권총)
받는 곳: https://github.com/shyunku/minecraft-pyundlekit/releases/tag/v0.8-beta
위키: https://mc-pyundle.shyunku.com/info/changelog

이번 업데이트도 필수인데 0.6 이상 깔았으면 자동임
- 접속하면 "10초 뒤 자동 업데이트" 뜸 → 기다리면 게임 닫히고 키트가 업데이트 → 런처에서 플레이만 누르면 끝
- 0.5 이하라면: 받아 둔 설치기 다시 실행하거나 위 링크에서 pyundle-kit-0.8.0.exe 받아서 실행

0.8
- 조리 냄비 + 새 요리 16개: 모닥불·불·마그마 블록 위에 냄비 놓고 스튜·수프·핫초코·과일 주스 등을 만듦(용암은 안 됨). 재료는 전부 바닐라
- 작업대·훈연기 요리: 샌드위치, 육포, 전투 식량, 얼음물, 선인장 즙
- 냄비에 날고기·생선·감자·켈프 넣으면 연료 없이 구워 줌
- 권총: 좌클릭 발사, 우클릭 조준, R 장전. 부품에 아다만타이트 조각 들어감. 주민이랑 펫도 맞으니까 조심
- 핫바 9번 네더의 별 없어짐. 메뉴는 Tab
- 서버에 아무도 없으면 시간·날씨 멈춤
- 레시피 책에서 새 광물 조합법이 진짜 만들 수 있을 때만 '가능'으로 보이게 고침
- 버섯 블록이 광물 블록으로 바뀌던 버그, 크래프터 버그 고침

조합법은 위키 "음식·조리 냄비", "권총" 참고. Tab = 편들 메뉴
```

0.7:

```
편들 서버 0.7 업데이트 (새 광물)
받는 곳: https://github.com/shyunku/minecraft-pyundlekit/releases/tag/v0.7-beta
위키: https://mc-pyundle.shyunku.com/play/ores

이번 업데이트도 필수지만 0.6 깔았으면 자동임
- 접속하면 "10초 뒤 자동 업데이트" 뜸 → 기다리면 게임 닫히고 키트가 업데이트 → 런처에서 플레이만 누르면 끝
- 0.5 이하라면: 받아 둔 설치기 다시 실행하거나 위 링크에서 pyundle-kit-0.7.0.exe 받아서 실행

0.7
- 새 광물 아다만타이트: 네더 용암 바다 바닥, 용암 바로 밑에 2~6개씩 붙어 있음
  네더라이트 곡괭이 이상으로 캐면 조각 2~5개, 조각 9개 = 주괴. 내구도 엄청 높은 장비 + 세트 효과(받는 피해 -1)
  캐면 위에서 용암 쏟아지니까 화염 저항 챙겨 가셈. 조각은 용암에 안 탐
- 새 재료 아스트라이트(보스전용 공격 장비): 운석 이벤트에서만 나옴. 운석 이벤트는 다음에 나옴
- 방어 20 넘으면 갑옷 줄 위에 금색 칸 표시
- 새 광석은 새로 만들어지는 네더 땅에만 생김

자세한 수치는 위키 "새 광물" 참고. Tab = 편들 메뉴
```
