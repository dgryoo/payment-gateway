# 거래와 정산 ERD 초안

도메인별 책임과 키를 검토하기 위한 논리 모델이다. MVP에서는 가맹점부터 결제 이력까지 구현한다. Mock 카드사의 기록은 같은 DB를 쓰더라도 PG 업무 테이블과 독립적으로 커밋한다.

```mermaid
erDiagram
    MERCHANT ||--o{ PAYMENT : owns
    MERCHANT ||--o{ COMMAND : submits
    PAYMENT ||--o{ CANCELLATION : receives
    PAYMENT ||--|{ PAYMENT_EVENT : records
    CANCELLATION o|--o{ PAYMENT_EVENT : explains
    PAYMENT_EVENT ||--o| DELIVERY : schedules
    MERCHANT ||--o{ FEE_RULE : configures
    MERCHANT ||--o{ SETTLEMENT : closes
    SETTLEMENT ||--o{ SETTLEMENT_ITEM : contains
    PAYMENT_EVENT ||--o| SETTLEMENT_ITEM : funds
    FEE_RULE ||--o{ SETTLEMENT_ITEM : prices
    MERCHANT {
        uuid id PK
        string name
        string status
        string webhook_url
    }
    PAYMENT {
        uuid id PK
        uuid merchant_id FK
        bigint amount
        string currency
        string status
        bigint canceled_amount
        string approval_ref UK
    }
    CANCELLATION {
        uuid id PK
        uuid payment_id FK
        bigint amount
        string status
        string cancellation_ref UK
    }
    COMMAND {
        uuid id PK
        uuid merchant_id FK
        string operation
        string key
        string fingerprint
        uuid resource_id
        string status
        json result
    }
    PAYMENT_EVENT {
        uuid id PK
        uuid payment_id FK
        uuid cancellation_id FK
        bigint sequence
        string kind
        bigint amount_delta
        timestamp occurred_at
    }
    MOCK_TRANSACTION {
        string reference PK
        string approval_reference
        string fingerprint
        string outcome
        bigint amount
    }
    DELIVERY {
        uuid event_id PK, FK
        string status
        int attempts
        timestamp next_attempt_at
        timestamp lease_until
        string lease_token
        string target_url
        json payload
    }
    FEE_RULE {
        uuid id PK
        uuid merchant_id FK
        decimal rate
        timestamp effective_from
    }
    SETTLEMENT {
        uuid id PK
        uuid merchant_id FK
        string currency
        timestamp period_start
        timestamp period_end
        string status
    }
    SETTLEMENT_ITEM {
        uuid id PK
        uuid settlement_id FK
        uuid event_id FK, UK
        uuid fee_rule_id FK
        bigint gross_amount
        bigint fee_amount
    }
```

| 정합성 경계 | 제약과 조회 경로 초안 |
| --- | --- |
| 결제 소유권과 금액 | PAYMENT는 merchant_id로 가맹점에 속한다. 결제 금액에 CHECK (amount BETWEEN 1 AND 100000000)을 적용하고 누적 취소액은 0 이상 승인액 이하다. |
| 명령 | UNIQUE(merchant_id, operation, key). resource_id는 명령 종류에 따른 결제 또는 취소를 가리킨다. 확정 시 응답 상태 코드와 본문을 함께 보존한다. |
| 취소 | PROCESSING·UNKNOWN 상태에서 payment_id별 부분 유니크 인덱스로 미확정 시도를 한 건으로 제한한다. 결제 행을 먼저 잠근다. |
| 이력 | UNIQUE(payment_id, sequence). 취소 이벤트에만 cancellation_id가 있다. 전이 전후 상태, 오류 코드, 참조번호와 생성 시간을 보관한다. 확정 금액 변동만 amount_delta에 기록한다. |
| 복구·전송 | 미확정 거래는 상태와 마지막 시도 시각, 전송 대기는 상태와 next_attempt_at으로 조회한다. Mock 참조는 명령별로 재사용하고 지문이 다르면 거부한다. |
| 정산 | UNIQUE(merchant_id, currency, period_start, period_end)와 원천 event_id 유일성을 검사한다. 요율 유효 기간 겹침을 검증하고 항목별 요율 값을 보존한다. |

등록·변경 시각, 보관 기한 및 파티셔닝은 물리 설계에서 확정한다. 서명 비밀 원문은 이력에 포함하지 않는다.

## 결제 1차 구현의 물리 모델

V2 마이그레이션은 KRW 단일 통화와 결제당 한 번의 승인에 맞춰 논리 모델을 축소했다. 생성 키는 payment에, 승인 키와 가상 토큰의 SHA-256 지문은 payment_approval에 저장한다. 각 키의 유일 범위는 가맹점과 명령 종류다. payment_event의 결제별 순번은 상태를 변경하는 트랜잭션에서 기록한다. mock_card_approval의 참조번호는 결제 UUID이며 승인 결과를 독립적으로 보존한다.

V3는 cancellation, mock_card_cancellation, webhook_subscription, webhook_delivery, fee_rule, settlement, settlement_item을 추가한다. payment에 누적 취소액을 두고 payment_event에 UUID·취소 참조·금액 변동을 추가한다. 기존 승인 이벤트의 금액은 원 결제에서 채운다. 이력과 발송 행은 event_id로, 정산 항목은 event_id와 불변 요율 rule_id로 연결한다.
