# <Mc i="amethyst_shard" />셰이더 켜기 (선택)

셰이더는 **각자 원하면 켜는 선택 사항**입니다. 서버는 셰이더를 쓰든 안 쓰든 똑같이 접속을 받고, 편들 메뉴·위치 표시줄·친구 표시·알림 같은 화면도 셰이더를 켠 상태에서 정상으로 보이는 것을 확인했습니다.

::: warning 먼저 알아 두기
- 셰이더를 켜면 **FPS가 꽤 떨어집니다.** 컴퓨터 사양이 낮으면 끄고 하는 걸 권합니다.
- **Sodium은 이미 설치기에 들어 있습니다.** 따로 받아서 넣지 마세요. 넣어도 설치기가 업데이트할 때 편들 버전으로 바꿔 놓습니다.
:::

## 켜는 법

1. [Modrinth의 Iris 페이지](https://modrinth.com/mod/iris)에서 **26.3용 Fabric 버전**을 받습니다. Iris는 Modrinth에서만 받으세요.
2. 받은 `iris-fabric-….jar` 파일을 `%APPDATA%\.minecraft-pyundle\mods` 폴더에 넣습니다.
   - 탐색기 주소창이나 <kbd>Win</kbd> + <kbd>R</kbd>에 `%APPDATA%\.minecraft-pyundle`를 입력하면 바로 열립니다.
3. 쓰고 싶은 셰이더 팩(zip 파일, 예: Complementary, BSL)을 받아 `%APPDATA%\.minecraft-pyundle\shaderpacks` 폴더에 넣습니다. 폴더가 없으면 만들거나, Iris를 넣고 게임을 한 번 켜면 생깁니다.
4. 게임을 켜고 **설정 → 비디오 설정 → 셰이더 팩**에서 넣은 팩을 고릅니다. 같은 화면에서 끌 수도 있습니다.

설치기로 편들을 업데이트해도 직접 넣은 Iris와 셰이더 팩은 지워지지 않습니다.

## 업데이트 뒤 게임이 안 켜지면

편들 업데이트에서 Sodium 버전이 바뀌면 예전 Iris와 맞지 않아 게임이 안 켜질 수 있습니다. 그럴 때는

- Modrinth에서 **Iris 26.3 최신 버전**을 다시 받아 `mods` 폴더의 예전 파일과 바꾸거나,
- `mods` 폴더에서 `iris-fabric-….jar`를 지우면 셰이더 없이 다시 켜집니다.
