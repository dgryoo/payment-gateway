# Payment Gateway 기술 스택

| 영역 | 선택 | 관리 근거 |
| --- | --- | --- |
| 실행과 빌드 | Java 21, Gradle Wrapper 9.9.2, Kotlin DSL | 기존 프로젝트 구성 |
| Spring | Boot 4.2.0, Framework 7.1.0, Web MVC, Data JPA, Data Redis | Boot BOM |
| 영속성과 직렬화 | Hibernate 7.4.15.Final, Jackson 3.1.8 | Boot BOM |
| 쿼리 | OpenFeign Querydsl JPA 및 APT 7.7 | Jakarta 엔티티에서 Q 타입 생성 |
| 저장소 | PostgreSQL 18.7, Redis 7.4.9 | Compose와 테스트 이미지 태그 일치 |
| 스키마 | Flyway 12.11.0, PostgreSQL JDBC 42.7.14 | Boot Flyway starter와 PostgreSQL 지원 모듈 |
| 테스트 | JUnit Jupiter 6.1.3, Testcontainers 2.0.5, ArchUnit 1.4.1 | Boot 테스트와 ServiceConnection, 패키지 의존성 검사 |
| 품질 | Spotless 8.10.2, google-java-format 1.28.0, JaCoCo 0.8.14 | 포맷 검사와 HTML/XML 리포트 |
| 자동화 | Docker Compose v2, GitHub Actions | 로컬 인프라와 PR·push 검증 |

직접 지정하는 버전은 build.gradle.kts, 전이 의존성은 Boot BOM을 기준으로 한다. [Boot 시스템 요구사항](https://docs.spring.io/spring-boot/system-requirements.html) · [Querydsl 릴리스](https://github.com/OpenFeign/querydsl/releases)
