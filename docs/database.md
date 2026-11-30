# 데이터베이스

테이블과 컬럼은 소문자 snake_case로 작성한다. PK, FK, UNIQUE의 대상과 범위를 마이그레이션에 명시한다. 조회 조건과 정렬 순서를 바탕으로 인덱스를 선택하고 중복 인덱스와 쓰기 비용을 확인한다.

운영 SQL은 src/main/resources/db/migration/V<버전>__<설명>.sql에 추가한다. 이미 적용한 마이그레이션은 새 버전에서 수정한다. Hibernate ddl-auto는 validate다. Flyway PostgreSQL 모듈이 DB별 DDL을 실행하고 Hibernate가 엔티티와 대조한다.

PostgreSQL을 결제 상태의 기준으로 삼는다. 원자적으로 반영해야 하는 변경은 같은 트랜잭션에 두고 동시 업데이트 시 제약·락의 결과를 확인한다. Redis 키에는 용도와 만료 정책을 부여한다. Redis의 만료나 재시작이 금전 상태를 바꾸지 않도록 한다. 캐시 무효화 시점은 DB 커밋과 함께 검토한다.
