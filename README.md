# Payment Gateway

별도 쇼핑몰과 HTTP API로 연동할 모의 결제 게이트웨이의 개발 환경이다. 개발 규칙은 [AGENTS.md](AGENTS.md), 버전과 선택 근거는 [기술 스택](TECH_STACK.md)에 있다.

## 로컬 실행

JDK 21과 Docker Compose v2가 포함된 Docker 엔진을 준비하고 프로젝트 루트에서 실행한다.

```bash
./scripts/setup.sh
./gradlew bootRun --args='--spring.profiles.active=local --spring.config.import=file:./.env[.properties]'
```

setup은 처음 실행할 때 임의의 DB 비밀번호를 담은 .env를 생성한다. 기존 .env를 사용할 때는 .env.example의 키를 채운다. 포트는 POSTGRES_PORT와 REDIS_PORT로 조정한다. 상태 확인은 `docker compose ps`, 종료는 `docker compose down`으로 한다. 데이터는 named volume에 보관된다.

## 개발과 검증

프로젝트 루트에서 Codex를 시작하고 예를 들어 `$code-review 현재 변경의 트랜잭션 경계를 검토해줘`라고 요청한다. 복잡한 변경은 docs/plans에 계획을 쓰고 정책의 TBD를 확인한다. 테스트 실행 방법과 리포트 위치는 [테스트 지침](docs/testing.md)에 있다.

```bash
./scripts/test.sh
./scripts/verify.sh
```

CI는 push와 pull_request에서 같은 verify.sh를 호출하고 결과를 verification-reports 아티팩트로 보관한다. Git 작업 트리에서는 로컬 변경과 스테이징된 diff의 공백 오류를 검사한다.

## PG 서비스 설계

[요구사항과 정책 결정 표](docs/requirements.md)에서 시작한다. [API 계약](docs/api.md), [거래 흐름](docs/architecture.md), [ERD](docs/erd.md), [단계별 개발 범위와 인수 테스트](docs/roadmap.md)를 함께 검토한다. 도메인별 세부 기준은 [가맹점](docs/domain/merchant.md), [결제](docs/domain/payment.md), [취소](docs/domain/cancellation.md), [Webhook](docs/domain/webhook.md), [정산](docs/domain/settlement.md)에 있다.

## 승인 이후의 흐름

같은 결제를 부분 취소한 뒤 FULL 요청으로 잔액 전부를 취소할 수 있다. Webhook은 허용 HTTPS 호스트·서명 비밀 설정과 URL 등록 후 발송한다. 정산은 운영자가 요율과 적용 시점을 등록하고 기간을 마감하면 가맹점이 항목별로 조회한다. [취소·통지·정산 API](docs/api.md)
