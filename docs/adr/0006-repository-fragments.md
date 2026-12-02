# 0006 엔티티별 저장소 프래그먼트

상태는 채택이다. 0005의 조회·네이티브 SQL 규칙에 저장소 구성 규칙을 추가한다.

독립 조회 빈을 두면 같은 엔티티에 대한 명령과 조회에 각각 다른 타입을 주입해야 했다. 모든 업무 엔티티에 Spring Data JPA 기본 저장소와 사용자 정의 프래그먼트를 조합해 서비스가 한 타입으로 접근하도록 한다. JpaRepository의 기본 조회 메서드도 노출되므로 업무 조회는 Custom의 QueryDSL 메서드를 사용한다.

승인 키는 PaymentApprovalRepository, 이력은 PaymentEventRepository, 요율은 FeeRuleRepository, 정산 항목은 SettlementItemRepository, 통지 구독은 WebhookSubscriptionRepository가 담당한다. 다른 테이블을 참조하는 집합 단위 명령은 트랜잭션 내 원자성을 위해 SQL 단위로 보존한다.
