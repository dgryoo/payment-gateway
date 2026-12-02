# 코딩 규칙

클래스는 PascalCase, 메서드와 필드는 camelCase, 상수는 UPPER_SNAKE_CASE로 쓴다. 메서드 이름에 수행하는 동작을 담고 변경 이유가 다른 책임을 분리한다. 의존성은 생성자로 주입한다. 주석은 락 순서처럼 코드만으로 알기 어려운 이유에 쓴다.

HTTP 요청·응답은 전용 DTO로 표현하고 불변 값은 record를 우선한다. Jackson 3의 tools.jackson.databind 타입과 Boot가 구성한 매퍼를 사용한다. 직렬화 필드명, 시간 형식, null 처리가 API 계약에 포함되면 JSON 왕복 테스트를 작성한다. Entity는 jakarta.persistence로 매핑하고 JPA용 기본 생성자를 제공한다. 엔티티 연관관계를 JSON에 노출하지 않는다.

단건·조건·집계 조회는 모두 저장소의 QueryDSL JPA로 작성한다. 변경 명령의 네이티브 SQL은 Spring Data JPA 저장소 어노테이션에 둔다. Q 타입은 애너테이션 프로세서가 생성한다. 컬렉션 조회는 N+1과 페이지네이션을 확인한다. 예외를 삼키지 말고 원인을 보존한다. 로그에는 추적 식별자와 결과 코드만 선별해 기록한다.

Boot 4의 모듈별 starter와 Framework 7 API를 확인하고 deprecated API 사용 시 대체 API를 검토한다. Java 포맷 적용은 ./gradlew spotlessApply로 수행한다.
