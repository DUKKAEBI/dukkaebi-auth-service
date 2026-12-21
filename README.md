# dukkaebi-auth-service

포트 8088에서 인증과 사용자 정보를 함께 관리합니다. 회원가입은 이메일 인증 증명을 소모하고 계정을 만드는 작업을 한 트랜잭션으로 처리합니다. 회원의 기본키는 `Long`입니다. API의 `id`는 이 값의 JSON 숫자이고, JWT의 `sub`는 같은 값의 문자열입니다.

[SecurityConfig](src/main/java/com/ducami/auth/infra/security/config/SecurityConfig.java)에서 JWT 필터 체인을 구성하고 [PathConfig](src/main/java/com/ducami/auth/infra/security/config/PathConfig.java)에서 HTTP 메서드별 공개 경로와 역할을 선언합니다. JWT 검증과 오류 응답은 `common-security`를 사용합니다. 로컬에서는 같은 상위 폴더의 `dukkaebi-common`을 사용하고, 독립 빌드는 GitHub Packages의 `commonVersion`을 사용합니다.

## 실행

Java 21, PostgreSQL의 서비스 전용 DB와 계정, Redis 7.4 이상 단일 인스턴스, SMTP 서버가 필요합니다. `.env.example`을 `.env`로 복사해 DB와 메일 설정을 채웁니다. 로컬 SMTP 기본 주소는 `localhost:1025`입니다. 운영에서는 인증과 STARTTLS를 사용하는 SMTP 서버, 발신 주소, HTTPS 비밀번호 재설정 화면 주소를 설정합니다.

워크스페이스의 `make dev`는 Redis 계정을 자동으로 주입합니다. 개별 실행 시 `REDIS_HOST=localhost`, `REDIS_PORT=16379`, `REDIS_USERNAME=auth`를 사용하고 `REDIS_PASSWORD`에 인프라의 `REDIS_AUTH_PASSWORD` 값을 넣습니다. `HEXPIRE`로 로그인별 만료 시각을 관리하고 여러 키를 한 Lua 스크립트에서 변경하므로 현재 구성은 Redis Cluster를 지원하지 않습니다.

## JWT 서명 키와 검증 흐름

로컬 서명 키는 `dukkaebi-infrastructure/.local/jwt.key` 한 곳에서 관리합니다. 워크스페이스 루트에서 `make setup`을 실행하면 파일이 없거나 비어 있을 때만 3072비트 RSA 키를 생성합니다. Auth의 `.env`에 남아 있는 `JWT_PRIVATE_KEY` 항목은 빈 값까지 제거하세요.

| 실행 방식 | 키를 읽는 경로 |
| --- | --- |
| `make dev` | 인프라의 `scripts/local.py`가 키 파일의 내용을 `JWT_PRIVATE_KEY`에 주입합니다. |
| Auth의 `./scripts/run-local.sh`, `./gradlew bootRun`, IDE | `local` 프로필이 [application-local.yml](src/main/resources/application-local.yml)의 `file:../dukkaebi-infrastructure/.local/jwt.key`를 읽습니다. 실행 디렉터리는 `dukkaebi-auth-service`입니다. |
| 운영 환경 | 운영 프로필을 명시하고 배포 환경의 비밀 저장소에서 Base64 PKCS#8 개인키를 `JWT_PRIVATE_KEY`로 공급합니다. |

`JWT_PRIVATE_KEY`를 명시하면 로컬 기본 경로보다 우선합니다. IDE에서 작업 디렉터리를 변경해야 한다면 `JWT_PRIVATE_KEY=file:/절대경로/dukkaebi-infrastructure/.local/jwt.key`로 같은 파일을 지정할 수 있습니다. Auth가 키 파일을 읽을 수 없으면 시작에 실패합니다. 키를 교체한 뒤에는 Auth를 재시작하세요.

1. **시작** · [JwtProperties](src/main/java/com/ducami/auth/infra/security/config/JwtProperties.java)가 발급자, 개인키, 1초 이상의 유효 기간을 검사합니다. [JwtConfig](src/main/java/com/ducami/auth/infra/security/config/JwtConfig.java)는 Base64로 저장한 PKCS#8 개인키를 읽고 대응하는 공개키를 구성합니다. `kid`는 공개키로 계산하므로 같은 키를 읽으면 재시작 후에도 같습니다. Base64는 인코딩이므로 키 파일과 환경변수는 비밀로 관리합니다.
2. **발급** · 로그인과 재발급 시 [JwtProvider](src/main/java/com/ducami/auth/infra/security/jwt/JwtProvider.java)가 토큰 내용을 구성합니다. `JwtEncoder`가 개인키로 RS256 서명을 하고 헤더에 `kid`를 넣습니다. 같은 키로 발급한 토큰들의 `kid`는 같고 토큰마다 `jti`는 다릅니다.
3. **검증** · Auth는 메모리에 있는 공개키로 서명을 검증합니다. Gateway는 Auth의 `GET /.well-known/jwks.json`에서 받은 공개키 중 `kid`에 맞는 키를 사용합니다. 서명과 클레임이 유효하면 로그인 상태와 권한을 확인합니다. 각 서비스에서 `JWT_ISSUER`를 동일하게 설정합니다.

현재 Auth는 공개키를 한 개만 제공합니다. 키가 바뀌면 새 키로는 이전 서명을 검증할 수 없습니다. 반대로 키가 같아도 만료되거나 폐기된 로그인은 거부합니다.

### Auth 단독 실행

워크스페이스에서 `make infra-up`을 실행한 뒤 Auth 저장소에서 실행합니다. `.env`의 DB, Redis, 메일 설정은 인프라에 맞춥니다.

```bash
if [ ! -f .env ]; then
  (umask 077; cp .env.example .env)
fi
chmod 600 .env
./scripts/run-local.sh
```

## 내부 유저 조회 gRPC

`dukkaebi.user.v1.UserService/GetUser`는 숫자 `user_id`를 받아 ID와 닉네임을 반환합니다. gRPC 메타데이터의 `authorization`에 Bearer access token을 보내면 기존 JWT 검증기가 세션을 확인합니다. 요청 ID는 인증된 본인의 ID와 일치해야 합니다. 로컬 gRPC 서버는 `127.0.0.1:9090`에서 수신하며 포트는 `AUTH_GRPC_PORT`로 바꿀 수 있습니다.

Auth는 `com.ducami:dukkaebi-contracts` 의존성에서 생성된 메시지와 스텁을 가져옵니다. 계약 원본과 코드 생성 설정은 `dukkaebi-common`의 `dukkaebi-contracts` 모듈에서 관리합니다.

`GetUser`에서 발생하는 `DomainException`은 `common-grpc`의 처리기가 gRPC 상태로 변환합니다.

## 유저 변경 이벤트 발행

`make dev`는 Auth를 `local,rabbitmq` 프로필로 실행합니다. 로그인 후 `PATCH /api/v1/users/me/nickname`으로 닉네임을 변경합니다. 기본 실행 구성에는 이 이벤트의 구독자가 없습니다.

Auth가 트랜잭션 안에서 `UserUpdate` 이벤트를 발행하면 `common-rabbitmq`의 리스너가 DB 커밋 후 `dukkaebi.events`에 라우팅 키 `user.updated`로 유저 ID와 닉네임을 전송합니다. 전송 실패는 Auth 로그에 기록되며, 이미 커밋된 닉네임 변경은 적용된 상태로 남습니다.

## HTTP 계약

아래 경로는 게이트웨이의 `/api/v1` 기준입니다. 성공 응답은 `{"success":true,"data":...}`이고, 반환값이 없으면 `data`는 생략합니다. 실패 응답은 `error.code`, 화면용 `error.message`, `error.timestamp`를 포함합니다.

| 메서드와 경로 | 요청 JSON 필드 | 결과 |
| --- | --- | --- |
| POST /auth/availability | field, value | field는 LOGIN_ID, NICKNAME, EMAIL 중 하나. data.available |
| POST /auth/email-codes | email | 10분 유효한 코드를 메일로 전송. 재전송하면 이전 코드와 증명이 만료됨 |
| POST /auth/email-codes/verify | email, code | data.verificationToken. 해당 이메일에 한 번 사용할 수 있고 원래 코드 만료 시각까지 유효 |
| POST /auth/sign-up | loginId, password, nickname, email, verificationToken, privacyConsent, ageConfirmed | 두 동의 값 모두 true. 가입 성공 201. 로그인은 별도 요청 |
| POST /auth/sign-in | loginId, password | data.accessToken, data.refreshToken |
| POST /auth/refresh | token | token은 refresh token. 성공 시 두 토큰 모두 교체 |
| POST /auth/logout | 없음. Bearer 인증 | 현재 기기 세션 폐기 |
| POST /auth/login-id-recovery | email | 해당 계정이 있으면 이메일로 아이디 전송 |
| POST /auth/password-reset-requests | loginId, email | 일치하면 30분 유효한 일회용 링크 전송. 재요청하면 이전 링크 만료 |
| POST /auth/password-resets | token, newPassword | 비밀번호 재설정 및 모든 세션 폐기 |
| GET /users/me | Bearer 인증 | id, loginId, nickname, email, roles, createdAt, updatedAt. 기존 클라이언트용 role도 포함 |
| PATCH /users/me/nickname | nickname | 중복 확인 후 변경 |
| PATCH /users/me/email | email, verificationToken | 새 이메일 인증 후 변경 |
| PATCH /users/me/password | currentPassword, newPassword | 현재 기기를 제외한 세션 폐기 |
| DELETE /users/me | password | 비밀번호 재확인 후 개인정보와 모든 세션 삭제 |

`/users/me` 아래 요청은 모두 access token이 필요합니다. 가입 시 아이디 4~20자, 비밀번호 8자 이상, 닉네임 2~12자를 검사합니다. 이메일은 소문자로 정규화하고 아이디와 닉네임은 입력값 그대로 중복을 검사합니다. 로그인 실패는 동일한 401을 반환합니다. 가입 시 `user_roles`에 MEMBER를 배정합니다. 운영자가 같은 회원에게 ADMIN을 추가하면 두 역할이 함께 유지됩니다. `(user_id, role)` 조합은 유일합니다. 탈퇴 후 같은 아이디나 이메일로 가입하면 새 회원 ID를 발급합니다.

## 토큰과 클라이언트

[TokenService](src/main/java/com/ducami/auth/application/service/TokenService.java)는 로그인과 재발급에서 동일한 발급 로직을 사용합니다. `AccessTokenPort` 구현체인 `JwtProvider`가 Spring `JwtEncoder`와 RS256으로 서명합니다. `JWT_ACCESS_TOKEN_EXPIRATION`의 기본값은 `30m`입니다. JWT에는 `iss`, `aud`(`dukkaebi-api`), `sub`, `sid`, `jti`, `iat`, `exp`, `roles`가 들어갑니다. 재발급은 `sid`를 유지하고 `jti`를 변경합니다. 정상 재발급만으로는 이전 access token을 만료시키지 않습니다.

[RefreshTokenRedisAdapter](src/main/java/com/ducami/auth/adapter/out/redis/RefreshTokenRedisAdapter.java)는 32바이트 난수로 만든 refresh token의 SHA-256 해시만 저장합니다. `REFRESH_TOKEN_EXPIRATION`의 기본값은 `14d`입니다. 발급하거나 교체할 때부터 다시 계산하며 1초 이상의 정수 초 단위로 설정합니다.

| Redis 키 | 데이터 | 읽기 권한 |
| --- | --- | --- |
| `auth:refresh:{userId}` | 로그인별 `sid → 현재 토큰 해시` | Auth |
| `auth:sessions:{userId}` | 로그인별 `sid → 정렬한 역할 목록` | Auth 및 reader |
| `auth:rt:<해시>` | `userId:sid`. 사용한 토큰도 원래 만료 시각까지 재사용 감지에 활용 | Auth |

[재발급 스크립트](src/main/resources/redis/save-refresh-token.lua)가 현재 해시 확인과 새 해시 저장을 한 번에 처리합니다. 이전 토큰의 재사용을 감지하면 해당 `sid`의 access·refresh token을 모두 폐기합니다. 동시 요청 두 개 중 하나가 먼저 성공해도 뒤의 요청이 그 로그인까지 폐기합니다. 다른 기기에는 영향이 없습니다. 로그아웃은 현재 로그인, 비밀번호 변경은 다른 로그인, 재설정과 탈퇴는 모든 로그인을 [폐기합니다](src/main/resources/redis/revoke-refresh-token.lua).

웹에서 여러 요청이 동시에 401을 받으면 같은 로그인에 대해 탭 간에도 진행 중인 재발급 요청 하나를 공유합니다. `POST /api/v1/auth/refresh`에는 만료된 Bearer 헤더를 빼고 `{"token":"..."}`을 보냅니다. 응답의 두 토큰을 함께 저장한 후 대기한 요청을 다시 보냅니다. 재발급이 401이면 재로그인합니다. 권한 부족(403)과 인증 저장소 장애(503) 때는 자동 재발급을 하지 않습니다. 응답을 받지 못한 재발급 요청의 이전 토큰을 무조건 재전송하면 해당 로그인이 폐기될 수 있습니다.

## 이전과 권한 변경

- V4 적용 전의 SQL 로그인은 다시 로그인해야 합니다. 행이 남은 `login_sessions`는 `retired_login_sessions`로 보존하며, 빈 테이블은 삭제합니다. 이전 버전과 새 버전의 인증 경로를 동시에 운영하지 않도록 전환 시점을 맞춥니다.
- V5는 `user_roles`에 행 단위 변경 트리거를 추가합니다. Auth HTTP와 gRPC는 요청마다 현재 DB 역할을 검사합니다. [UserRoleSyncService](src/main/java/com/ducami/auth/application/service/UserRoleSyncService.java)는 변경된 회원을 회당 최대 64명씩 처리하고 1초 후 다시 실행합니다. Gateway에서는 동기화가 끝나야 이전 역할이 차단됩니다. Redis 장애로 처리하지 못한 변경은 다음 실행에서 재시도합니다.
- 역할 변경 시 이전 역할을 담은 access token만 거부합니다. 유효한 refresh token으로 새 역할을 발급받을 수 있습니다. 로그인 자체를 종료하는 작업은 Redis에 즉시 반영됩니다.

## 검증

`./gradlew spotlessCheck build`로 스타일, 아키텍처, 테스트를 검사합니다. `AuthFlowTest`는 비어 있는 전용 PostgreSQL의 `AUTH_TEST_DB_URL`(JDBC URL), `AUTH_TEST_DB_USER`, `AUTH_TEST_DB_PASSWORD`와 전용 로컬 Redis 7.4 이상의 `AUTH_TEST_REDIS_PORT`를 설정해 실행합니다. 인증이 필요한 테스트 Redis는 `AUTH_TEST_REDIS_USERNAME`과 `AUTH_TEST_REDIS_PASSWORD`도 설정합니다. 테스트는 TTL 조회·수정이 가능한 별도 계정을 사용합니다. CI는 전용 PostgreSQL과 Redis를 시작합니다.
