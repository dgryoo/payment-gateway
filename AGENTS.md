# PG 서비스 에이전트 지침

별도 쇼핑몰에서 호출할 결제 게이트웨이를 Java 21, Spring Boot 4.x 및 Spring Framework 7.x로 개발한다. 첫 결제사는 모의 구현이다. 기술 선택과 버전은 [기술 스택](TECH_STACK.md)을 따른다.

## 작업 순서

1. 요구사항, docs/domain의 해당 정책, 기존 src 코드와 테스트를 확인한다. 정책과 구현이 충돌하면 차이를 보고한다. TBD인 비즈니스 정책은 임의로 확정하지 않는다.
2. 복잡한 작업은 docs/plans에 범위, 변경 대상, 검증 시나리오를 먼저 작성한다.
3. 관련 코드와 테스트를 함께 변경한다. 기존 테스트를 임의로 삭제하거나 무력화하지 않는다. 통과를 위해 요구사항을 바꾸거나 무관한 리팩토링을 하지 않는다.
4. scripts/verify.sh를 실행한다. 실패 원인을 좁혀 수정하고 재검증한다. 같은 실패에 새로운 근거가 없으면 반복을 멈추고 실패 명령과 현재 상태를 보고한다.
5. 정책 문서와 실제 동작을 대조한다. 아키텍처 변경과 신규 의존성의 이유는 docs/adr에 기록한다. 완료 보고에는 변경 범위, 실제 검증 결과와 미검증 항목을 포함한다.

## 구현과 운영 규칙

- 도메인별 패키지와 트랜잭션 경계를 지킨다. [아키텍처](docs/architecture.md)
- Jakarta와 Jackson 3 기반 API를 사용한다. Boot 4와 호환되지 않는 의존성이나 API를 도입하지 않는다. [코딩 규칙](docs/coding-conventions.md)
- 모든 업무 테이블을 JPA 엔티티로 매핑하고 모든 조회는 저장소의 QueryDSL JPA로 작성한다. 네이티브 SQL은 Spring Data Repository 어노테이션으로 한정한다. 사용자 정의 DB 함수·프로시저와 절차형 SQL은 특별한 사유를 ADR로 기록한 경우에만 허용한다. [영속성 결정](docs/adr/0005-jpa-persistence.md)
- 스키마 변경은 Flyway로 관리하고 통합 테스트에서 PostgreSQL과 Redis를 격리한다. [데이터베이스](docs/database.md) · [테스트](docs/testing.md)
- 비밀번호·API 키는 환경변수로 공급한다. 카드번호, 인증 헤더, 원문 결제 요청을 로그나 테스트 데이터에 남기지 않는다.
- 기존 변경을 보존하고 사용자 승인 없이 커밋·푸시·배포하지 않는다. .github/workflows의 CI는 검증과 리포트 수집을 수행한다.

## 작업별 Skills

프로젝트 루트의 .agents/skills에서 작업에 맞는 지침을 읽는다.

- [기능 구현](.agents/skills/implement-feature/SKILL.md)
- [코드 리뷰](.agents/skills/code-review/SKILL.md)
- [테스트 작성](.agents/skills/write-test/SKILL.md)
- [버그 수정](.agents/skills/fix-bug/SKILL.md)

업무 저장소는 엔티티별로 `XxxRepository extends JpaRepository<Entity, ID>, XxxRepositoryCustom` 형태를 따른다. QueryDSL 코드는 `XxxRepositoryCustomImpl`에 두고 서비스에는 메인 저장소를 주입한다. [저장소 구성 결정](docs/adr/0006-repository-fragments.md)
