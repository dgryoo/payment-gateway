# AI Harness 구축 계획

1. 기존 Java 21, Spring Boot 4.2.0, Gradle 9.9.2, Kotlin DSL과 초기 컨텍스트 테스트를 확인한다.
2. Boot BOM과 공식 호환 범위를 기준으로 데이터 접근 및 검증 도구를 구성한다.
3. Compose와 Testcontainers를 분리하고 PostgreSQL, Redis, Flyway 및 Querydsl을 검증한다.
4. 포맷, 테스트, 빌드, 리포트와 Git 검사에 공통 스크립트를 사용한다.
5. 작업 지침, 도메인 템플릿, ADR과 Skills를 작성하고 실행 결과를 기록한다.
