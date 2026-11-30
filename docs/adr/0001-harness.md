# 0001 단일 Gradle 프로젝트와 검증 환경

## Context
쇼핑몰 연동 전 기술 호환성을 검증할 수 있어야 한다.

## Decision
기존 Boot 4.2, Java 21과 Gradle Kotlin DSL을 유지한다. JPA와 Redis starter는 저장소 연결, Flyway starter와 PostgreSQL 모듈은 스키마 관리를 맡는다. Querydsl 7.7의 JPA와 프로세서를 함께 고정한다. Testcontainers로 격리한 실제 DB에서 테스트 전용 엔티티의 Q 타입을 실행한다. ArchUnit, Spotless, JaCoCo는 각각 의존성 검사, 포맷, 커버리지를 담당한다.

## Alternatives
공유 개발 DB는 테스트 간 데이터 간섭이 발생한다. 운영 패키지에 샘플 엔티티를 넣으면 기능 개발 전에 스키마가 고정된다.

## Consequences
통합 검증에 Docker가 필요하다. 로컬과 CI가 같은 Gradle 작업 그래프를 사용한다.

## Status
채택 · 2026-11-30
