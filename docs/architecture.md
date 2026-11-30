# 아키텍처

단일 Spring Boot 애플리케이션으로 시작한다. com.ryoo.payment_gateway 아래 payment, cancellation, settlement 패키지를 기능이 생길 때 도입한다. 각 도메인의 web은 HTTP 계약, service는 유스케이스와 트랜잭션, domain은 상태와 불변식, repository는 저장과 조회를 담당한다.

web → service → domain 또는 repository 방향으로 호출한다. Controller에서 Repository를 직접 호출하지 않는다. service와 repository는 web에 의존하지 않고 domain은 web, service, repository를 참조하지 않는다. 도메인 간 패키지 순환을 금지한다. ArchitectureTests가 운영 클래스를 가져와 의존성과 순환을 검사한다. 아직 없는 계층의 규칙은 해당 패키지가 생기면 적용된다.

서비스 메서드에서 하나의 정합성 단위를 트랜잭션으로 묶는다. 외부 HTTP 호출에는 타임아웃을 두고 DB 락 보유 중 네트워크 응답을 기다리지 않는다. 재시도와 결과 불명 상태의 처리는 도메인 정책에 기록한 뒤 구현한다. 외부 시스템 오류는 서비스 경계에서 분류하고 웹 경계에서 안정적인 오류 응답으로 변환한다.

경쟁 요청의 불변식을 먼저 정하고 DB 제약이나 조건부 갱신으로 보호한다. 락이 필요하면 범위와 획득 순서를 기록하고 별도 트랜잭션으로 충돌을 재현한다.
