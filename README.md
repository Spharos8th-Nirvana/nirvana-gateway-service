# nirvana-gateway-service

## 서비스 개요

- 목적: 프론트 요청의 단일 입구. 리소스별 라우팅, 액세스 토큰 검증·인가, CORS, 로그인 요청 제한, 공통 오류 응답, Swagger 통합
- 담당자: 1codus
- 소유 데이터와 운영 책임: 자체 DB 없음. auth가 Redis에 기록한 차단 키(`auth:revoked-sid`, `auth:blocked-account`, `auth:withdrawal-pending`)를 읽고, 로그인 요청 제한 카운터를 Redis에 쓴다
- API 문서: `http://localhost:8000/swagger-ui/index.html` (각 서비스 문서를 모아 보여줌, prod 프로필에서는 꺼짐)
- 기본 포트 / 헬스체크: `8000` / `GET /actuator/health`
- 인증 구조와 설계 이유: [docs/authentication.md](docs/authentication.md)

## 로컬 실행

**사전 요구사항**: Java 21, Docker (Redis, 테스트용 Testcontainers)

1. Redis 실행

   ```bash
   docker run -d --name redis -p 6379:6379 redis:7-alpine
   ```

2. `.env` 만들기: `.env.example`을 복사해 레포 루트에 `.env`로 저장한다(커밋 금지). `local` 프로필은 이 파일을 자동으로 읽는다.

   ```bash
   cp .env.example .env
   ```

3. 키와 시크릿 채우기 (Git Bash 기준)
   - auth를 로컬에서 같이 띄운다면 auth와 **같은 키쌍**을 써야 한다. auth의 `AUTH_JWT_PRIVATE_KEY`와 짝인 공개키를 넣는다.
   - 새로 만들 때:

   ```bash
   # auth용 개인키(PKCS#8)와 게이트웨이용 공개키
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out auth-private.pem
   openssl pkey -in auth-private.pem -pubout -out auth-public.pem

   # .env에 넣을 한 줄 형식 (줄바꿈을 \n으로)
   awk 'NF {sub(/\r/, ""); printf "%s\\\\n", $0}' auth-public.pem    # → GATEWAY_JWT_PUBLIC_KEY
   awk 'NF {sub(/\r/, ""); printf "%s\\\\n", $0}' auth-private.pem   # → auth의 AUTH_JWT_PRIVATE_KEY

   # 공유 시크릿 (게이트웨이·모든 서비스가 같은 값)
   openssl rand -base64 48                                          # → INTERNAL_TOKEN_SECRET
   ```

   - `GATEWAY_JWT_KID`는 auth의 `AUTH_JWT_KEY_ID`와 같은 값으로 맞춘다.
   - 키 파일(`*.pem`)은 레포 밖에 두거나 지운다. 커밋하지 않는다.

4. 실행

   ```bash
   ./gradlew bootRun --args='--spring.profiles.active=local'
   ```

   - Windows PowerShell에서는 `.\gradlew.bat bootRun --args="--spring.profiles.active=local"`
   - Eureka가 없으면 등록 오류 로그가 나오지만 게이트웨이는 뜬다. 라우팅되는 요청은 503이다.

5. 테스트: `./gradlew test` (Docker 필요. Redis 컨테이너는 Testcontainers가 띄우고 지운다)

### 환경변수

| 키 | 필수 | 용도 |
|---|---|---|
| `GATEWAY_JWT_KID` | 예 | auth의 `AUTH_JWT_KEY_ID`와 같은 값 |
| `GATEWAY_JWT_PUBLIC_KEY` | 예 | auth 서명 공개키(X.509 PEM). 한 줄이면 줄바꿈을 `\n`으로 |
| `GATEWAY_JWT_ISSUER` | | auth의 `AUTH_JWT_ISSUER`와 같은 값. 기본 `auth-service` |
| `INTERNAL_TOKEN_SECRET` | 예 | 하위 서비스로 보내는 공유 시크릿(32자 이상). 모든 서비스가 같은 값 |
| `GATEWAY_ALLOWED_ORIGINS` | | CORS 허용 프론트 주소. 쉼표로 여러 개. 기본 `http://localhost:3000` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | | 기본 `localhost` / `6379` / 없음 |
| `EUREKA_URL` | | 기본 `http://eureka:8761/eureka/` (local 프로필은 `http://localhost:8761/eureka/`) |
| `SPRING_PROFILES_ACTIVE` | | 운영은 `prod` (Swagger 끔) |

필수값이 없거나 형식이 틀리면 기동하지 않는다.

## 요청 처리 순서

프론트는 경로 앞에 `/gateway`를 붙여 부른다(`/gateway/api/v1/boards`). `PathPrefixStripFilter`가 요청이 들어오자마자 이 접두사를 떼므로, 아래 필터·라우트·CORS 설정과 하위 서비스는 모두 `/api/v1/...` 기준이다. 접두사 없는 요청도 그대로 받는다(Swagger의 Try it out 등). 접두사는 `gateway.path-prefix`로 바꾼다.

라우트에 걸린 요청은 아래 순서로 지나간다. 라우트가 없으면 404, CORS preflight는 필터 전에 처리된다.

| 순서 | 필터 | 역할 | 막을 때 |
|---|---|---|---|
| -200 | `IdentityHeaderSanitizingFilter` | 클라이언트가 보낸 `X-User-Id`, `X-Account-Type`, `X-Internal-Token`, `X-Session-Id` 삭제 | |
| -190 | `AccessTokenResolvingFilter` | `Authorization: Bearer` 검증(RS256, kid, iss, type, 만료). 결과만 저장 | |
| -170 | `AuthorizationFilter` | 경로 정규화 확인, 공개/보호/관리자 판정, Redis 차단 확인 | 400 / 401 / 403 / 503 |
| -160 | `DownstreamIdentityFilter` | `Authorization` 삭제, 인증된 요청에 신원 헤더, 세션 ID(`X-Session-Id`), 공유 시크릿 추가 | |
| -150 | `RateLimitedResponseFilter` | 요청 제한 429를 공통 오류 형식으로 변환 | |
| 라우트 | `RequestRateLimiter` (`auth-login`만) | 로그인 3종 IP당 1분 20회 | 429 |

게이트웨이가 직접 내는 오류는 모두 `{success:false, data:null, error:{code, message, traceId}}`이다(`GatewayErrorWebExceptionHandler`). 하위 서비스가 보낸 응답은 그대로 전달한다.

## 설정 바꾸는 법

모두 `src/main/resources/application.yaml`에 있다.

### 새 리소스(라우트) 추가

1. 해당 서비스 라우트의 `Path`에 `/api/v1/{리소스}/**`(관리자는 `/api/v1/admin/{리소스}/**`)를 추가한다. 새 서비스면 라우트를 하나 만들고 `metadata.target-service`에 Eureka 이름을 적는다.
2. 라우트에 `StripPrefix`는 쓰지 않는다. 서비스가 `/api/v1/...` 전체 경로를 매핑한다(프론트의 `/gateway` 접두사는 라우팅 전에 이미 떼어진다).
3. Path에 `internal`이 들어가거나 `target-service`가 없으면 기동이 실패한다.
4. 라우팅 테스트(`RoutingIntegrationTest.routedPaths`)에 경로를 추가한다.

### 공개 경로 추가

- 토큰 없이 열어야 하는 경로는 `gateway.auth.public-paths`에 `"메서드 /경로패턴"`으로 추가한다. 목록에 없으면 보호 경로(토큰 필요)다.
- 공개 패턴에 걸리지만 로그인이 필요한 경로(`GET /api/v1/temples/me` 등)는 `gateway.auth.protected-overrides`에 추가한다.
- `/api/v1/admin/**`은 항상 ADMIN만 통과한다.
- 탈퇴 유예 계정이 쓸 수 있는 보호 경로는 `gateway.auth.withdrawal-pending-allowed`이다.

### 허용 Origin(프론트 주소) 추가

- `GATEWAY_ALLOWED_ORIGINS`에 쉼표로 추가한다. 예: `http://localhost:3000,https://dev.example.com`
- `*`, 패턴, `allow-credentials: true`는 기동 실패다.

### 요청 제한 IP 판별

- 기본 `gateway.rate-limit.client-ip: x-forwarded-for-1`: 프록시 1단(운영 ALB)이 `X-Forwarded-For` 맨 뒤에 붙인 주소. 헤더가 없으면 연결 주소.
- 앞단 프록시 구조가 바뀌면 이 값을 맞춘다(`remote-address`: 프록시 없음).

## 배포

- `develop` 머지 → 개발 서버(노트북) 자동 배포, `main` 머지 → 운영(EC2, ALB 뒤) 자동 배포
- 두 환경 모두 위 필수 환경변수가 컨테이너에 전달되어야 한다.
- 개발 서버: 노트북의 `C:\nirvana-env\gateway.env`를 `docker run --env-file`로 넘긴다. 형식은 `.env.example`과 같고(따옴표 없이 `키=값`, 공개키는 한 줄에 `\n`), 파일이 없으면 배포가 기존 컨테이너를 건드리지 않고 실패한다.
- 운영(EC2): `/home/ubuntu/env/gateway.env`를 `docker run --env-file`로 넘긴다. 형식과 실패 동작은 개발 서버와 같다. 운영 프론트 주소는 `GATEWAY_ALLOWED_ORIGINS`에 넣는다(없으면 기본값 `http://localhost:3000`이라 CORS로 막힘).
- 운영은 `SPRING_PROFILES_ACTIVE=prod`, EC2의 8080은 ALB에서만 받도록 보안 그룹을 둔다.

개발과 기여 방법은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.
