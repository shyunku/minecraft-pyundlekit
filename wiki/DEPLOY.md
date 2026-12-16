# 편들 위키 배포 계획

플레이어용 위키(VitePress 정적 사이트)를 마인크래프트 서버와 같은 인스턴스에 올리는 계획이다. 아직 실행하지 않았다. 이 문서에는 IP, 비밀번호, 토큰을 적지 않는다.

## 요약

* 위키는 정적 파일이다. 인스턴스에 파일을 복사하고, 이미 돌고 있는 Caddy에 사이트 블록 하나를 더한 뒤 **Caddy만 reload**한다.
* 마인크래프트 서버(systemd `minecraft`)는 건드리지 않는다. 재시작이 필요 없다.
* 도메인은 Cloudflare로 연결한다. 단, 게임 접속 주소는 Cloudflare 프록시를 거치면 안 된다(아래 "도메인" 참고). 어떤 도메인을 쓸지는 운영자가 정한다.

## 1. 빌드 (로컬)

스크린샷은 공개 리포에 넣지 않으므로 `.local/wiki-shots/`에 있어야 한다. 빌드할 때 `docs/public/shots/`로 복사된다(이 폴더는 gitignore).

```bash
cd wiki
pnpm install
pnpm build            # 결과: wiki/docs/.vitepress/dist/
```

* base 경로는 기본 `/`이다. 도메인 루트에 올릴 때는 그대로 둔다.
* 하위 경로(예: `https://example.com/wiki/`)에 올릴 때만 `WIKI_BASE=/wiki/ pnpm build`로 빌드한다.
* 스크린샷 폴더를 다른 곳에 두었다면 `WIKI_SHOTS=<폴더> pnpm build`.
* 아이템 아이콘도 리포에 넣지 않는다. 빌드할 때 `scripts/copy-icons.mjs`가 26.3 공식 클라이언트 jar에서 필요한 텍스처만 꺼내 `docs/public/icons/`(gitignore)에 둔다. jar는 `WIKI_MC_JAR`, 공식 런처의 `versions/26.3/26.3.jar`, Fabric Loom 캐시 순서로 찾고, 없으면 Mojang에서 받아 리포의 `.local/mc-jars/`에 둔다(sha1 확인). 그래도 없으면 아이콘 없이 빌드된다.

## 2. 파일 올리기 (인스턴스)

웹 루트는 예시로 `/srv/pyundle-wiki`를 쓴다. Caddy 사용자(보통 `caddy`)가 읽을 수 있어야 한다.

```bash
# 로컬에서
rsync -av --delete wiki/docs/.vitepress/dist/ <ssh-host>:/tmp/pyundle-wiki/

# 인스턴스에서
sudo mkdir -p /srv/pyundle-wiki
sudo rsync -a --delete /tmp/pyundle-wiki/ /srv/pyundle-wiki/
sudo chown -R root:root /srv/pyundle-wiki
sudo chmod -R a+rX /srv/pyundle-wiki
```

업데이트할 때도 같은 두 단계를 반복한다. 정적 파일만 바뀌므로 Caddy reload도 필요 없다(사이트 블록을 처음 추가할 때만 reload).

## 3. 도메인과 Cloudflare

### 꼭 알아 둘 점

Cloudflare 프록시(주황 구름)는 HTTP/HTTPS만 통과시킨다. 마인크래프트 접속(TCP 25565)과 음성 채팅(UDP 24454)은 프록시를 지나갈 수 없다. 따라서 **`mc-pyundle.shyunku.com`을 프록시로 바꾸면 플레이어가 게임 서버에 접속하지 못한다.** 게임 주소는 지금처럼 **DNS only(회색 구름)**로 둔다.

### 선택지 (운영자 결정)

| 선택지 | 위키 주소 | Cloudflare | 인증서 | 비고 |
| --- | --- | --- | --- | --- |
| A. 별도 하위 도메인 (권장) | 예: `wiki.shyunku.com` 또는 `pyundle-wiki.shyunku.com` | 프록시(주황) | Cloudflare 엣지 + 원본은 Caddy | 게임 주소와 분리되어 안전. 무료 Universal SSL이 `*.shyunku.com` 한 단계까지만 덮으므로 이 형태가 편하다 |
| B. 2단계 하위 도메인 | 예: `wiki.mc-pyundle.shyunku.com` | 프록시(주황) | 무료 Universal SSL로는 엣지 인증서가 없음 | Cloudflare Advanced Certificate Manager(유료)나 DNS only가 필요하다. 프록시를 쓸 거면 A가 낫다 |
| C. 게임 주소 그대로 | `https://mc-pyundle.shyunku.com` | DNS only(회색) 유지 | Caddy 자동 HTTPS(Let's Encrypt) | A 레코드가 이미 인스턴스를 가리키므로 DNS 작업이 없다. 다만 Cloudflare 캐시·보호는 받지 못하고 인스턴스 주소가 그대로 드러난다(게임 때문에 이미 드러나 있음) |

* 처음 제안은 C(DNS 작업 없음)였지만, Cloudflare를 통해 연결하려면 A가 맞다. 게임 주소는 어느 경우에도 DNS only로 둔다.
* A를 고르면 Cloudflare 대시보드에서 위키 하위 도메인에 인스턴스를 가리키는 A(또는 게임 주소를 가리키는 CNAME) 레코드를 만들고 프록시를 켠다.

### TLS 모드 (A·B처럼 프록시를 쓸 때)

Cloudflare SSL/TLS 모드는 **Full (strict)**로 한다. 원본(Caddy)도 유효한 인증서를 내야 한다. 둘 중 하나를 고른다.

1. **Caddy 자동 HTTPS 그대로** (설정이 가장 적음)
   * Caddy가 Let's Encrypt HTTP-01로 인증서를 받는다. 프록시를 거쳐도 `/.well-known/acme-challenge/`가 원본까지 전달되므로 대부분 그대로 된다.
   * 프록시 뒤에서는 TLS-ALPN 방식이 안 되고 HTTP-01만 된다. Cloudflare "Always Use HTTPS"가 켜져 있으면 챌린지가 HTTPS로 넘어가 첫 발급이 실패할 수 있다. 실패하면 첫 발급 동안만 레코드를 DNS only로 바꿔 발급받은 뒤 다시 프록시를 켠다(갱신은 대개 그대로 된다).
2. **Cloudflare Origin CA 인증서**
   * Cloudflare 대시보드(SSL/TLS > Origin Server)에서 원본 인증서를 만들고, 인증서·키 파일을 인스턴스에 둔다(키는 리포에 넣지 않는다, 권한 600).
   * 사이트 블록에 `tls <cert 파일> <key 파일>`을 넣는다. 이 인증서는 Cloudflare를 거칠 때만 신뢰되므로 DNS only로 바꾸면 브라우저 경고가 난다.

### 방화벽

* 인스턴스 방화벽(클라우드 보안 그룹 포함)에서 TCP 80, 443이 열려 있어야 한다. 이미 다른 Caddy 사이트가 있으면 열려 있다.
* 원한다면 80/443을 Cloudflare IP 대역(cloudflare.com/ips 목록)으로만 제한할 수 있다. 이때 C(DNS only) 사이트나 다른 직접 접속 사이트가 같은 포트를 쓰면 함께 막히므로, 같은 Caddy에 DNS only 사이트가 있으면 제한하지 않는다.
* 25565(TCP), 24454(UDP)는 지금 설정 그대로 둔다.

## 4. Caddy 사이트 블록

기존 Caddyfile(보통 `/etc/caddy/Caddyfile`)에 블록 하나를 더한다. 다른 사이트 블록은 그대로 둔다.

```caddyfile
# 편들 위키 (정적 파일)
wiki.shyunku.com {
	root * /srv/pyundle-wiki
	encode zstd gzip

	# VitePress 빌드는 페이지마다 .html 파일을 만든다(cleanUrls 끔).
	try_files {path} {path}.html {path}/index.html
	file_server

	@assets path /assets/*
	header @assets Cache-Control "public, max-age=31536000, immutable"

	handle_errors {
		rewrite * /404.html
		file_server
	}
}
```

* C(게임 주소 그대로)를 고르면 첫 줄만 `mc-pyundle.shyunku.com`으로 바꾼다. 같은 이름의 블록이 이미 있으면 거기에 합친다.
* Origin CA 인증서를 쓰면 블록 안에 `tls <cert 파일> <key 파일>`을 더한다.

적용:

```bash
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy     # reload만. minecraft 서비스는 건드리지 않는다
```

## 5. 확인

* `https://<위키 주소>/`가 열리고, 왼쪽 메뉴·검색·밝은/어두운 테마 전환이 되는지 본다.
* 아무 페이지에서 새로고침해도 404가 나지 않는지, 스크린샷이 보이는지 본다.
* 게임 클라이언트로 `mc-pyundle.shyunku.com`에 접속하고 음성 채팅이 연결되는지 본다(DNS 설정을 바꾸지 않았어도 한 번 확인).

## 되돌리기

* Caddyfile에서 위키 블록을 지우고 `sudo systemctl reload caddy`.
* Cloudflare에서 위키 하위 도메인 레코드를 지운다.
* `/srv/pyundle-wiki`를 지운다.


## 현재 배포 상태 (2026-12-16)

* 운영자가 C안(게임 주소 그대로)을 골랐다. `https://mc-pyundle.shyunku.com`에서 위키가 열린다. Cloudflare 레코드는 DNS only(회색 구름) 그대로이고, 인증서는 Caddy가 Let's Encrypt에서 받는다.
* 웹 루트는 `/var/www/pyundle-wiki`(root 소유, 모두 읽기)이다. 이전 버전은 `/var/www/pyundle-wiki.prev-<시각>`으로 남는다.
* 사이트 블록은 리포의 `deploy/admin/Caddyfile`에 관리자 페이지 블록과 함께 있다. 관리자 페이지 설치 스크립트가 이 파일을 그대로 설치하므로 위키 블록도 같이 유지된다.
* 검색 엔진에 안 올라가도록 `X-Robots-Tag: noindex, nofollow` 헤더를 붙였다. 허용하려면 Caddyfile에서 그 줄을 지우고 Caddy를 reload한다.

## 다시 배포하기

정적 파일만 바뀔 때는 Caddy reload가 필요 없다. `wiki/deploy.sh`가 빌드, 복사, 교체를 한 번에 한다.

```bash
wiki/deploy.sh <ssh-host> -i <키 파일>
```

* 새 릴리스가 나오면 `docs/guide/install.md`의 설치기 링크 두 개(릴리스 태그와 `pyundle-setup-<버전>.bat`)를 새 버전으로 바꾼 뒤 배포한다. 릴리스가 모두 prerelease라 `releases/latest`는 404가 나고, 파일 이름에 버전이 들어가므로 고정 주소를 쓸 수 없다. 설치기가 실행할 때 최신 버전을 받아 오므로 조금 늦어도 문제는 없다.

Caddyfile을 바꿀 때는 먼저 검사하고 통과할 때만 바꾼다.

```bash
scp deploy/admin/Caddyfile <ssh-host>:/tmp/Caddyfile
ssh <ssh-host> 'sudo caddy validate --config /tmp/Caddyfile --adapter caddyfile && sudo cp /etc/caddy/Caddyfile /etc/caddy/Caddyfile.bak-$(date +%Y%m%d-%H%M%S) && sudo install -m 644 /tmp/Caddyfile /etc/caddy/Caddyfile && sudo systemctl reload caddy'
```

되돌리기: `/var/www/pyundle-wiki.prev-<시각>`을 `/var/www/pyundle-wiki`로 되돌리고, Caddyfile은 `/etc/caddy/Caddyfile.bak-<시각>`을 다시 설치한 뒤 reload한다.
