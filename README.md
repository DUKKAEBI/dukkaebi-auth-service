# dukkaebi-auth-service

포트 8088에서 인증과 사용자 정보를 함께 관리합니다. 회원가입은 이메일 인증 증명을 소모하고 계정을 만드는 작업을 한 트랜잭션으로 처리합니다. 회원의 기본키는 `Long`입니다. API의 `id`는 이 값의 JSON 숫자이고, JWT의 `sub`는 같은 값의 문자열입니다.

공개 경로와 역할은 `src/main/resources/security.yml`에서 설정합니다. JWT 보안 체인은 `common-security`가 자동 등록합니다. 로컬에서는 같은 상위 폴더의 `dukkaebi-common`을 사용하고, 독립 빌드는 GitHub Packages의 `commonVersion`을 사용합니다.

## 실행

Java 21, PostgreSQL의 서비스 전용 DB와 계정, SMTP 서버가 필요합니다. `.env.example`을 `.env`로 복사해 DB와 메일 설정을 채웁니다. 로컬 SMTP 기본 주소는 `localhost:1025`입니다. 운영에서는 인증과 STARTTLS를 사용하는 SMTP 서버, 발신 주소, HTTPS 비밀번호 재설정 화면 주소를 설정합니다.

서명 키는 환경별로 한 번 생성해 해당 환경의 모든 auth 인스턴스에 같은 값을 공급합니다. 로컬에서는 아래 명령이 무시된 `.env`에 PKCS#8 키를 추가합니다. 이미 키를 설정한 환경에서는 기존 값을 사용합니다.

```bash
cp -n .env.example .env
chmod 600 .env
(umask 077; printf '\nJWT_PRIVATE_KEY=' >> .env; openssl genrsa 3072 | openssl pkcs8 -topk8 -nocrypt -outform DER | openssl base64 -A >> .env; printf '\n' >> .env)
./scripts/run-local.sh
```

게이트웨이와 이 서비스에 같은 `JWT_ISSUER`를 설정합니다. 공개키 목록은 이 서비스의 `GET /.well-known/jwks.json`에서 제공합니다. 서명 알고리즘은 RS256입니다.

## 내부 유저 조회 gRPC

`dukkaebi.user.v1.UserService/GetUser`는 숫자 `user_id`를 받아 ID와 닉네임을 반환합니다. gRPC 메타데이터의 `authorization`에 Bearer access token을 보내면 기존 JWT 검증기가 세션을 확인합니다. 요청 ID는 인증된 본인의 ID와 일치해야 합니다. 로컬 gRPC 서버는 `127.0.0.1:9090`에서 수신하며 포트는 `AUTH_GRPC_PORT`로 바꿀 수 있습니다.

Auth와 Catalog는 `com.ducami:dukkaebi-contracts` 의존성에서 생성된 메시지와 스텁을 가져옵니다. 계약 원본과 코드 생성 설정은 `dukkaebi-common`의 `dukkaebi-contracts` 모듈에서 관리합니다.

`GetUser`에서 발생하는 `DomainException`은 `common-grpc`의 처리기가 gRPC 상태로 변환합니다.

## 유저 변경 이벤트 실습

인프라 레포에서 `docker compose up -d rabbitmq`로 브로커를 실행합니다. Auth와 Catalog의 `.env`에 `SPRING_PROFILES_ACTIVE=local,rabbitmq`와 같은 RabbitMQ 계정을 설정합니다. Auth와 Catalog를 실행하고 Catalog가 큐를 연결한 뒤, 로그인해서 `PATCH /api/v1/users/me/nickname`으로 닉네임을 변경합니다.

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

`JwtAccessTokenProvider`는 30분 유효한 RS256 access JWT를 발급합니다. JWT의 `roles` 배열에 현재 역할을 모두 담습니다. 역할 배정이 달라지면 기존 access token은 401이 되고 재발급한 토큰에 변경된 역할이 반영됩니다.

`LoginSessionService`는 32바이트 난수로 만든 opaque refresh token을 발급합니다. 발급·교체 시점부터 14일 유효하며 세션에는 SHA-256 해시만 저장합니다. `/auth/refresh`는 이 형식의 refresh token을 받고, 현재 해시가 일치하는 유효 세션의 해시를 교체한 뒤 두 토큰을 다시 발급합니다. 동시에 같은 토큰으로 재발급하면 한 요청만 성공합니다. 보호된 API는 Bearer access JWT를 검증해 회원 ID와 권한을 읽습니다.

V3 마이그레이션은 기존 세션을 회원 기본키에 연결합니다. UUID가 들어 있던 access token은 401을 반환하고, 유효한 refresh token으로 재발급하면 숫자 회원 ID가 담긴 access token을 받습니다.

웹은 보호된 API에서 401을 받으면 진행 중인 refresh 요청 하나를 공유하고, 응답의 두 토큰을 함께 저장한 뒤 대기한 요청을 다시 보냅니다. 재발급 요청은 만료된 access token 없이 보냅니다. 재발급도 실패하면 로그인 후 원래 화면으로 복귀합니다. 권한 부족을 의미하는 403은 재발급 대상에서 제외합니다.

## 검증

`./gradlew check bootJar`가 스타일, 아키텍처, 테스트를 검사합니다. PostgreSQL 회귀 테스트는 빈 테스트 DB에 연결할 `AUTH_TEST_DB_URL`(JDBC URL), `AUTH_TEST_DB_USER`, `AUTH_TEST_DB_PASSWORD`를 설정하고 실행합니다. CI는 전용 PostgreSQL을 시작해 이 테스트를 실행합니다.
