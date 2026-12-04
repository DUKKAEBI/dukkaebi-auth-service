# Dukkaebi 서비스 컨벤션 / 아키텍처 (헥사고날)

> 이 문서의 규칙 중 **구조 규칙은 ArchUnit(`HexagonalArchitectureTest`)이 `./gradlew build`에서 강제**한다.
> Spring MVC 서비스는 `dukkaebi-spring-template`에서 `scripts/new-service.sh`로 생성한다.

## 1. 저장소 / 버전
- 폴리레포: 서비스 1개 = 저장소 1개. 공통 *비즈니스* 코드는 공유하지 않는다 (공통 스타터는 중복이 확인된 뒤 분리).
- 버전은 `gradle.properties`에서만 관리: Java 21 (Temurin), Spring Boot 4.0.10, Spring Cloud 2025.1.5, Gradle 9.x(wrapper), Kotlin DSL, Jar.
- 패키지는 `com.ducami.<service>`를 사용한다. 예를 들어 문제 서비스의 루트는 `com.ducami.problem`이다.
- 문자셋 UTF-8, 시간은 UTC로 저장.

## 2. 패키지 구조
```
com.ducami.<service>
├─ <Service>Application
├─ common/
│  └─ persistence/             # 생성·수정 시각을 기록하는 JPA BaseEntity
├─ infra/                      # clock, jpa, security/config 등 Spring 설정
├─ domain/                     # 순수 Java. Spring/JPA/Jackson 금지
│  ├─ model/                   # Aggregate, VO (예: User, UserId, Email)
│  ├─ event/                   # *Event record
│  └─ exception/               # 서비스 고유 오류 코드와 예외
├─ application/
│  ├─ port/in/                 # *UseCase(쓰기) / *Query(읽기) + Command/Result record
│  ├─ port/out/                # 유스케이스가 외부에 요청하는 기능별 *Port
│  └─ service/                 # *Service (UseCase 구현). @Transactional은 여기에만
└─ adapter/
   ├─ in/rest/                 # *Controller, 기능별 요청/응답 DTO
   ├─ in/messaging/            # *Listener
   ├─ out/persistence/         # *PersistenceAdapter, mapper
   │  ├─ entity/               # *Entity
   │  └─ repository/           # *Repository
   ├─ out/client/              # HTTP 클라이언트와 해당 포트 구현
   └─ out/messaging/           # *EventPublisher -> Publish*Port 구현
```

컨트롤러는 `com.ducami.common.web.response.ApiResponse`를 사용한다. 공통 예외 계약은 `com.ducami.common.core.exception`에 있으며, 서비스별 오류 enum은 `StatusCode`를 구현한다. JPA 엔티티는 필요할 때 서비스의 `common.persistence.BaseEntity`를 상속한다.

## 3. 의존 규칙 (ArchUnit 강제)
| 규칙 | 설명 |
|---|---|
| common | 서비스 고유의 `domain`, `application`, `adapter`에 의존하지 않는다. |
| 서비스 설정 | 서비스의 `infra`와 기존 루트 `config`는 설정 패키지다. 두 패키지 밖의 서비스 코드에서 설정 클래스를 직접 참조하지 않는다. |
| domain과 common-core 예외 | `application`, `adapter`, `com.ducami.common.web`, `common.persistence`, Spring, jakarta, Hibernate, Jackson 의존 금지 |
| application | `adapter`, `com.ducami.common.web`, `common.persistence` 금지. Spring web/http/data/amqp/jdbc, JPA 금지 (`@Service`, `@Transactional`만 허용) |
| adapter.in → port.in만 | `adapter.out`, `application.service`, `port.out` 직접 의존 금지 |
| adapter.out → port.out 구현 | `adapter.in`, `application.service`, `port.in` 의존 금지 |
| 네이밍 | port.in: `*UseCase`/`*Query`(interface), port.out: `*Port`(interface), service: `*Service`, event: `*Event`, controller: `*Controller`(adapter.in.rest), JPA 엔티티: `*Entity`(adapter.out.persistence.entity), Repository: `*Repository`(adapter.out.persistence.repository) |
| `@Transactional` | `application.service`에서만 |

## 4. 변환 / DTO

웹 요청 record가 `toCommand()`로 입력을 변환하고, 웹 응답 record가 `from(Result)`로 결과를 변환한다. 예를 들어 문제 등록 컨트롤러는 `request.toCommand()`를 유스케이스에 전달한다. 입력 포트의 Command와 Result는 Java 타입만 사용한다. ID 하나만 받는 조회는 ID를 직접 인자로 받는다.

출력 포트는 호출하는 유스케이스에서 필요한 기능을 기준으로 묶는다. 문제를 불러오는 `LoadProblemPort`, 채점 작업을 요청하는 `RequestJudgingPort`처럼 이름을 짓는다. 조회와 저장을 따로 쓰는 유스케이스들이 있다면 각각 포트를 두고, 영속성 어댑터 하나가 두 포트를 구현할 수 있다. JPA 엔티티와 도메인 모델의 변환은 그 어댑터가 맡는다.

## 5. 성공 / 오류 응답

JSON 컨트롤러는 `ApiResponse<T>`를 반환한다. 조회는 `ApiResponse.success(data)`로 200, 생성은 `ApiResponse.created(data)`로 201을 내려준다. `BaseResponse<T>`가 응답 본문의 모양을 정한다. 예를 들어 문제 조회 결과는 `{"success":true,"data":{"id":42}}`다. 전달할 데이터가 없는 `ApiResponse.success()`는 `{"success":true}`를, `ApiResponse.of(204)`는 본문 없는 204를 반환한다.

REST 어댑터에서 오류를 직접 반환할 때는 `ApiResponse.error(CommonStatusCode.FORBIDDEN)`을 사용한다. 이 호출은 enum에서 HTTP 상태 403, 오류 코드와 기본 메시지를 함께 가져온다. 오류 본문만 필요한 경우에는 `new ErrorResponse(statusCode)`로 만든다. 서비스 고유의 `StatusCode` enum도 같은 방법으로 사용할 수 있다.

`CommonStatusCode`는 모든 서비스에서 쓸 HTTP 오류의 코드와 기본 메시지를 정의한다. 예를 들어 `throw DomainException.of(CommonStatusCode.FORBIDDEN)`은 HTTP 403과 오류 코드 `FORBIDDEN`을 반환한다. MVC 예외 처리기도 이 enum을 사용한다. 경로를 찾을 수 없으면 `CommonStatusCode.NOT_FOUND`, 조회한 도메인 항목이 없으면 `DomainStatusCode.NOT_FOUND`를 써서 상황에 맞는 안내를 보낸다.

문제 중복 등록처럼 서비스에 고유한 오류는 해당 서비스의 enum에 `StatusCode`를 구현한다. `getCode()`는 클라이언트가 분기할 코드, `getStatus()`는 HTTP 상태 정수, `getMessage()`는 사용자에게 보여줄 문장이다. `DomainException.of(statusCode, message)`로 별도 메시지를 주면 그 문장이 응답에 포함된다.

`GlobalExceptionHandler`가 오류를 `error` 안에 담는다. `code`, `message`, UTC `timestamp`는 항상 포함한다. 요청 필드나 파라미터의 검증 메시지가 있으면 `detail`에 이름별 첫 메시지를 담는다. 예를 들어 문제 제목이 비어 있으면 HTTP 400과 다음 본문을 반환한다.

```json
{
  "success": false,
  "error": {
    "code": "INVALID_INPUT",
    "message": "입력값이 올바르지 않습니다.",
    "detail": { "title": "제목을 입력해 주세요." },
    "timestamp": "2026-11-29T04:00:00Z"
  }
}
```

잘못된 JSON처럼 필드를 특정할 수 없는 오류는 `detail`을 생략한다. 지원하지 않는 HTTP 메서드는 405와 `Allow` 헤더를 유지한다. 예상하지 못한 예외는 서버 로그에 기록하고 클라이언트에는 500과 `INTERNAL_ERROR`를 반환한다.

## 6. API
- 경로 `/api/v1/<resources>` (복수형, kebab-case). 생성 201, 조회 200, 없음 404, 검증 실패 400.
- 게이트웨이 라우팅: `/api/v1/auth/**`, `/api/v1/users/**`→auth(8088), `/api/v1/submissions/**`→submission(8082), `/api/v1/problems/**`→problem(8083).

## 7. 서비스 간 통신
- 동기 HTTP 호출은 출력 포트를 구현하는 `out/client` 어댑터에서 `RestClient`로 처리한다. 서비스 간 참조에는 `userId` 같은 식별자를 사용한다.
- 비동기(RabbitMQ): exchange `dukkaebi.events`(topic), routing key `<aggregate>.<past-verb>` (`submission.created`, `user.updated`, `judge.completed`), queue `<consumer-service>.<routing-key>` (예: `problem-service.submission.created`). 메시지는 JSON, 소비자는 자기 쪽 DTO로 역직렬화(타입 헤더에 의존하지 않음). 이후 DLQ/Outbox 도입.

## 8. 설정 / 비밀
- 서비스 설정값은 `@ConfigurationProperties`를 붙인 `*Properties` record로 묶는다. Auth의 메일 설정은 `infra/mail`에서 바인딩하고, 메일 어댑터는 빈을 생성할 때 발신 주소와 재설정 페이지를 전달받는다. 메인 클래스의 `@ConfigurationPropertiesScan`이 하위 패키지를 검색한다.
- 생성 시각이나 마감 시각을 판단하는 서비스는 생성자로 `Clock`을 받고 `clock.instant()`를 사용한다. `ClockConfig`는 UTC 시계를 제공하며 테스트에서는 `Clock.fixed(...)`로 경곗값을 재현한다.
- 생성·수정 시각을 기록하는 JPA 엔티티는 `common.persistence.BaseEntity`를 상속한다. Spring Data JPA가 같은 `Clock`으로 처음 저장할 때 두 시각을 채우고 엔티티 변경 시 `updated_at`을 갱신한다. 해당 테이블의 Flyway 마이그레이션에 `created_at`, `updated_at`을 각각 `timestamptz NOT NULL`로 선언한다.
- `application.yml`(공통), `application-local.yml`, `-dev`, `-prod`. 기본 프로필은 `local`.
- 비밀값(DB 비밀번호, RabbitMQ 계정, JWT 키)은 **환경변수만**, 기본값 없음. 저장소에는 `.env.example`만 커밋, `.env`는 git 제외.
- Spring은 `.env`를 자동으로 읽지 않는다 → `scripts/run-local.sh`(export 후 bootRun) 또는 IDE/Compose로 주입.
- 환경변수: `SERVER_PORT, DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD, RABBITMQ_HOST, RABBITMQ_PORT, RABBITMQ_USER, RABBITMQ_PASSWORD`.
- DB: 서비스당 database+계정 1개 (`user_db/user_svc`, `problem_db/problem_svc`, `submission_db/submission_svc`). 스키마 변경은 Flyway(`db/migration/V<n>__<desc>.sql`)만, `ddl-auto: validate`.

## 9. 코드 스타일 / Git
- Java는 공백 4칸으로 들여쓰고 이어지는 줄은 8칸을 사용한다. IDE는 `.editorconfig`, Spotless는 Google Java Format의 AOSP 스타일을 적용한다. `./gradlew spotlessApply`로 정렬하고 CI는 `spotlessCheck`로 검사한다.
- REST 요청 record는 검증 어노테이션과 필드를 한 줄씩 쓴다. IDE의 record 줄바꿈 설정은 `.editorconfig`에 두고, Spotless는 해당 파일의 끝 공백과 마지막 줄바꿈을 검사한다.
- 브랜치: `main`, `develop`, `feat/{issue}-{desc}`, `fix/{issue}-{desc}`, `chore/{desc}`. 커밋: Conventional Commits. PR은 최소 1명 리뷰, Squash merge.
- 테스트: domain=순수 단위 테스트, application=포트 mock, adapter=slice/통합(Testcontainers 도입 예정), 구조=ArchUnit.
- 테스트 클래스 이름은 `*Test`, 동작 테스트 메서드 이름은 `대상_조건_기대결과` 순서로 작성한다. 예를 들어 잘못된 JSON 요청은 HTTP 400과 응답의 `INVALID_INPUT` 코드를 함께 검증한다.

## 10. 새 서비스 만들기
```bash
scripts/new-service.sh catalog 8084 --with amqp
```
