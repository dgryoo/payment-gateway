# 테스트

- 단위 테스트는 Spring 없이 JUnit Jupiter로 실행한다. 정상 흐름, 실패, 경계값을 확인한다.
- 통합 테스트에는 @Tag("integration"), @SpringBootTest, @ActiveProfiles("test")를 붙인다. 테스트 설정의 @ServiceConnection 빈으로 PostgreSQLContainer와 Redis GenericContainer를 시작한다. Docker 데몬만 있으면 되며 Compose의 주소·볼륨·자격증명은 사용하지 않는다.
- 기존 컨텍스트 테스트가 테스트 리소스의 Flyway SQL로 만든 테이블에 쓰고 생성된 QHarnessProbe와 Hibernate로 읽는다. Redis에는 고유 키를 사용해 쓰기·읽기 후 정리한다. DB 픽스처는 트랜잭션 롤백 또는 명시적 정리로 격리한다.
- HTTP 계약이 생기면 Boot 4의 spring-boot-starter-webmvc-test 및 org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest로 컨트롤러 슬라이스를 검증한다. 서비스 대역은 Framework의 @MockitoBean을 쓴다. 상태 코드, 오류 DTO, JSON 형식을 검사한다.
- 경쟁 조건은 서로 다른 트랜잭션에서 시작 장벽과 제한 시간을 사용해 검증한다. 응답과 커밋된 최종 행을 모두 확인한다.
- ./scripts/test.sh는 단위·통합 테스트, ./gradlew architectureTest는 ArchUnit, ./scripts/verify.sh는 전체 검증이다. build/reports/tests와 build/reports/jacoco/test에 결과가 생성된다. 초기 커버리지는 관찰 지표다.

영속성 변경 후에는 `./scripts/verify.sh`를 실행한다. ArchUnit은 운영 코드의 직접 JDBC 접근과 저장소 밖의 쿼리 어노테이션 사용을 검사한다. PostgreSQL 통합 테스트는 Flyway 적용 후 실제 테이블 목록과 JPA 메타모델을 대조하고 애플리케이션 스키마의 사용자 정의 루틴을 검사한다. 테스트 픽스처와 DB 자체를 독립적으로 확인하는 검증 코드에서는 JDBC를 사용할 수 있다.

통합 테스트는 JPA 메타모델의 업무 엔티티마다 Spring Data 저장소가 등록되어 있는지 확인한다. 저장소가 JpaRepository와 같은 이름의 Custom 인터페이스를 상속하고 CustomImpl이 해당 인터페이스를 구현하는지도 검사한다.
