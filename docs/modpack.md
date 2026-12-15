# 편들 서버 모드팩

플레이어가 편들 서버에 들어오는 데 필요한 클라이언트 모드 묶음과 배포 방법을 정리한다.

## 구성 (0.2.1)

| 모드 | 버전 | 받는 곳 | 라이선스 | 비고 |
| --- | --- | --- | --- | --- |
| Fabric Loader | 0.20.1 (MC 26.3) | Fabric meta | Apache-2.0 | 런처 프로필 버전 |
| Fabric API | 0.169.4+26.3 | Modrinth | Apache-2.0 | |
| 편들 클라 모드 (pyundlekit-client) | 0.2.0 | 설치기·mrpack에 포함 | 자체 | 서버 접속에 필수 |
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
* 설치기는 처음 한 번만 실행하면 된다. 새 PC에 설치하거나 업데이트가 나오면 다시 실행한다.
* 다시 실행하면 업데이트로 동작한다. 설치기가 넣은 모드와 같은 모드의 예전 버전만 지우고, 사용자가 직접 넣은 모드·설정·월드·서버 목록은 그대로 둔다.
* 런처 프로필은 `launcher_profiles.json`의 키 `pyundle`로 찾아 이름·버전만 갱신하므로 중복으로 생기지 않는다. 이름은 "편들 서버 (fabric-0.20.1-26.3)"처럼 설치하는 Fabric·마크 버전으로 만든다. Fabric 공식 설치기를 쓰지 않으므로 별도 `fabric-loader-...` 프로필도 생기지 않는다.
* 게임 설정(소리·그래픽·키): 편들 게임 폴더에 `options.txt`가 없으면 `%APPDATA%\.minecraft\options.txt`를 복사한다(원본은 읽기만). 이미 있으면 가져올지 한 번 묻고 기본은 그대로 둔다. 가져오면 기존 파일을 `options.txt.pyundle-bak-<시각>`으로 남긴다. 복사 전에 게임이 켜져 있으면 끄라고 안내하고 기다린다.
* 런처 프로필 파일과 서버 목록을 고치기 전에 `.pyundle-bak` 백업을 남긴다.
* 오류는 한국어로 원인을 보여 준다(인터넷 연결, 런처 미설치, 파일 손상 등).
* 내려받은 `.bat`는 Windows SmartScreen이나 브라우저가 경고할 수 있다. 코드 서명은 하지 않았다.
* 테스트용 환경 변수: `PYUNDLE_MC_DIR`(런처 폴더, 지정하면 런처·게임 실행 확인을 건너뜀), `PYUNDLE_GAME_DIR`(게임 폴더).

보이스챗 말하기 키는 설치기가 정하지 않는다. 처음 서버에 들어가 V를 누르면 Simple Voice Chat 첫 설정 화면에서 누르고 말하기·자동 감지와 키를 고른다.

## 공지 초안

```
편들 서버 모드팩 0.2.1 나옴
받는 곳: https://github.com/shyunku/minecraft-pyundlekit/releases/tag/v0.2.1-beta

처음 까는 사람
1. 마인크래프트 런처 완전히 끄기
2. 위 링크에서 pyundle-setup-0.2.1.bat 받아서 더블클릭
   (파란 경고창 뜨면 "추가 정보" → "실행")
3. "설치 끝!" 뜨면 런처 켜고, 플레이 버튼 옆 목록에서 "편들 서버 (fabric-0.20.1-26.3)" 고르고 플레이
4. 멀티플레이 들어가면 "편들 서버" 이미 있음

0.2.0 깐 사람
- 새 설치기 한 번 돌리면 됨. 원래 마크 설정(소리·그래픽·키) 가져올지 물어보는데 y 치면 가져옴
- 런처 목록 이름이 "편들 서버 (fabric-0.20.1-26.3)"로 바뀜

설치기는 처음 한 번만 돌리면 됨. 새 PC에 깔거나 업데이트 나오면 새 설치기 다시 돌리면 됨 (월드·설정 그대로)
M 키 = 편들 메뉴 (업적, 랭킹, 좌표 공유 등)
음성 채팅: 메뉴 음성 탭에서 "처음 설정" 한 번 누르고 마이크·스피커 고르면 됨
Modrinth 앱이나 Prism 쓰면 pyundle-0.2.1.mrpack 받아서 가져오기 해도 됨
서버 주소: mc-pyundle.shyunku.com (26.3)
```
