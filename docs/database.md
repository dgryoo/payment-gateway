# 데이터베이스

테이블과 컬럼은 소문자 snake_case로 작성한다. PK, FK, UNIQUE의 대상과 범위를 마이그레이션에 명시한다. 조회 조건과 정렬 순서를 바탕으로 인덱스를 선택하고 중복 인덱스와 쓰기 비용을 확인한다.

운영 SQL은 src/main/resources/db/migration/V<버전>__<설명>.sql에 추가한다. 이미 적용한 마이그레이션은 새 버전에서 수정한다. Hibernate ddl-auto는 validate다. Flyway PostgreSQL 모듈이 DB별 DDL을 실행하고 Hibernate가 엔티티와 대조한다.

PostgreSQL을 결제 상태의 기준으로 삼는다. 원자적으로 반영해야 하는 변경은 같은 트랜잭션에 두고 동시 업데이트 시 제약·락의 결과를 확인한다. Redis 키에는 용도와 만료 정책을 부여한다. Redis의 만료나 재시작이 금전 상태를 바꾸지 않도록 한다. 캐시 무효화 시점은 DB 커밋과 함께 검토한다.

## 엔티티와 조회 경로

업무 테이블마다 실제 테이블명을 지정한 `@Entity`와 `@Table`을 둔다. 복합 PK와 모든 업무 컬럼을 매핑한다. 테이블 추가 시 같은 변경에 Flyway DDL, 엔티티, 테이블 명세, 저장소 검증을 포함한다. Flyway 자체 이력은 도구가 관리한다.

단건·목록·존재 여부·집계·잠금 조회는 각 도메인의 repository 패키지에서 생성된 Q 타입과 JPAQueryFactory로 작성한다. 쓰기는 JPA를 사용한다. PostgreSQL 고유의 충돌 처리, 원자적 선점, 집합 단위 쓰기 등에 네이티브 SQL이 필요하면 Spring Data JPA Repository 인터페이스의 `@Query(nativeQuery = true)`에 둔다. 영향 행 수를 반환하는 변경문에는 `@Modifying`을 사용한다. 서비스에서 JDBC 또는 EntityManager로 SQL을 실행하지 않는다.

스키마와 테이블 명세에는 PL/SQL·PL/pgSQL 블록, 사용자 정의 함수·프로시저, 업무 트리거를 기본적으로 금지한다. 예외가 필요하면 먼저 대안, 필요한 원자성이나 성능 근거, 검증·제거 조건을 ADR에 기록하고 스키마 테스트에 해당 객체만 명시한다. PostgreSQL 내장 함수와 제약·인덱스는 사용할 수 있다. 이미 적용된 마이그레이션은 보존한다.

각 업무 엔티티의 XxxRepository는 JpaRepository<Entity, ID>와 XxxRepositoryCustom을 함께 상속한다. 서비스는 XxxRepository를 주입받고 업무 조회는 Custom에 선언한 메서드로 호출한다. XxxRepositoryCustomImpl에서 생성된 Q 타입으로 해당 메서드를 구현한다. 독립 조회 요구가 없는 엔티티에도 같은 파일 구성을 유지하며 사용하지 않는 조회는 추가하지 않는다.
