# PG 서비스 테이블 명세서

PostgreSQL에 [V1 가맹점](V1__create_merchant.sql), [V2 결제](V2__create_payment.sql), [V3 취소·통지·정산](V3__create_post_payment_tables.sql), [V4 웹훅 트리거 제거](V4__remove_webhook_trigger.sql)를 순서대로 적용한 물리 스키마 기준이다. 업무 테이블은 12개이며, 금액 컬럼의 단위는 원(KRW)이다. 현재 결제 상태는 `payment`, 상태가 바뀐 순서와 금액 변동은 `payment_event`, 마감된 수수료와 정산 근거는 `settlement_item`에서 확인한다.

## 테이블 목록

| 테이블 | 한 행이 나타내는 것 | 최초 생성 | JPA 엔티티 |
| --- | --- | --- | --- |
| [merchant](#merchant) | 등록된 가맹점 한 곳 | V1 | `Merchant` |
| [payment](#payment) | 결제 한 건의 현재 상태와 금액 | V2 | `Payment` |
| [payment_approval](#payment_approval) | 한 결제에 대해 선점된 승인 명령 | V2 | `PaymentApproval` |
| [cancellation](#cancellation) | 전액 또는 부분 취소 시도 한 건 | V3 | `Cancellation` |
| [payment_event](#payment_event) | 결제 생성·승인·취소 과정의 상태 변경 한 번 | V2 | `PaymentEvent` |
| [mock_card_approval](#mock_card_approval) | Mock 카드사가 기록한 승인 결과 | V2 | `MockCardApproval` |
| [mock_card_cancellation](#mock_card_cancellation) | Mock 카드사가 기록한 취소 결과 | V3 | `MockCardCancellation` |
| [webhook_subscription](#webhook_subscription) | 가맹점이 현재 등록한 통지 수신 주소 | V3 | `WebhookSubscription` |
| [webhook_delivery](#webhook_delivery) | 특정 이벤트의 발송 본문과 재시도 상태 | V3 | `WebhookDelivery` |
| [fee_rule](#fee_rule) | 가맹점의 특정 시점부터 적용되는 수수료 규칙 | V3 | `FeeRule` |
| [settlement](#settlement) | 가맹점의 한 기간에 대한 정산 마감 | V3 | `Settlement` |
| [settlement_item](#settlement_item) | 마감에 산입한 원천 이벤트 한 건의 거래액과 수수료 | V3 | `SettlementItem` |

## 관계도

실선은 PostgreSQL 외래 키, 점선은 애플리케이션이 같은 UUID를 사용해 대조하는 관계다. 부모 하나에 대해 자식이 없거나 한 행이면 `o|`, 없거나 여러 행이면 `o{`로 표시했다.

```mermaid
erDiagram
    merchant ||--o{ payment : owns
    merchant ||--o{ payment_approval : requests
    merchant ||--o{ cancellation : requests
    payment ||--o| payment_approval : authorizes
    payment ||--o{ cancellation : refunds
    payment ||--o{ payment_event : records
    cancellation o|--o{ payment_event : records
    payment ||..o| mock_card_approval : reconciles
    cancellation ||..o| mock_card_cancellation : reconciles
    mock_card_approval ||--o{ mock_card_cancellation : refunds
    merchant ||--o| webhook_subscription : subscribes
    payment_event ||--o| webhook_delivery : dispatches
    merchant ||--o{ fee_rule : defines
    merchant ||--o{ settlement : closes
    settlement ||--o{ settlement_item : contains
    fee_rule ||--o{ settlement_item : prices
    payment_event ||--o| settlement_item : contributes
```

## 컬럼 명세

컬럼은 **기본적으로 NOT NULL**이다. NULL을 허용하는 컬럼과 DB 기본값은 세 번째 열에 표시했다. PK는 기본 키, FK는 외래 키, UQ는 유일 제약이다. 복합 키의 유일성은 열의 조합 전체에 적용된다.

### merchant

운영자가 등록하는 가맹점이다. 가맹점별 결제·취소·수수료·정산의 소유권 기준이 된다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| id | uuid | PK | 가맹점 식별자 |
| name | varchar(255) | | 가맹점 이름. DB에서 `btrim(name) <> ''` 검사 |
| status | varchar(255) | | V3 기준 `ACTIVE`, `SUSPENDED`. 등록 시 애플리케이션이 ACTIVE를 설정 |

### payment

결제 생성과 조회의 기준 행이다. 승인액은 승인 확정 시 원래 요청 금액으로 결정된다. 승인 후 남은 취소 가능액은 `amount - canceled_amount`로 계산한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| id | uuid | PK | 결제번호. Mock 승인 요청의 참조번호로도 사용 |
| merchant_id | uuid | FK → merchant.id | 결제를 소유한 가맹점 |
| create_key | varchar(128) | 복합 UQ | 결제 생성 멱등성 키. `(merchant_id, create_key)` 유일 |
| amount | bigint | | 결제 요청 금액. 1~100,000,000 |
| status | varchar(20) | | DB 허용값은 READY, APPROVING, UNKNOWN, APPROVED, DECLINED, PARTIALLY_CANCELED, CANCELED |
| sequence | bigint | 기본 1 | 현재 결제의 마지막 이력 순번 |
| updated_at | timestamptz | 기본 now() | 상태 변경 및 미확정 결제의 재확인 기준 시각 |
| canceled_amount | bigint | 기본 0 | 성공한 누적 취소액. 0 이상 amount 이하 |

`payment_pending_idx`는 APPROVING·UNKNOWN 행의 `(updated_at, id)`를 인덱싱해 복구 워커가 오래된 거래를 찾도록 한다.

### payment_approval

PG가 승인 처리를 시작할 때 저장한다. 결제번호를 PK로 사용하므로 한 결제의 승인을 한 번만 선점할 수 있다. 실제 승인 결과는 PG의 payment 상태와 Mock 카드사의 기록에서 확인한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| payment_id | uuid | PK, FK → payment.id | 승인 대상 결제 |
| merchant_id | uuid | FK → merchant.id | 요청 가맹점 |
| approval_key | varchar(128) | 복합 UQ | 승인 멱등성 키. `(merchant_id, approval_key)` 유일 |
| token_digest | char(64) | | 가상 결제 토큰의 SHA-256 hex 지문. 동일 키로 본문이 바뀌었는지 대조 |

### cancellation

부분 취소를 여러 번 할 수 있으므로 결제 한 건에 여러 행이 생길 수 있다. FULL도 한 행으로 기록하며, 선점 당시의 남은 잔액을 amount에 고정한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| id | uuid | PK | 취소번호. Mock 취소 요청의 참조번호로도 사용 |
| payment_id | uuid | FK → payment.id | 원 결제 |
| merchant_id | uuid | FK → merchant.id | 취소 요청 가맹점 |
| request_key | varchar(128) | 복합 UQ | 취소 멱등성 키. `(merchant_id, request_key)` 유일 |
| mode | text | | FULL 또는 PARTIAL |
| amount | bigint | | 해당 취소 금액. DB에서 양수 검사 |
| status | text | | PROCESSING, UNKNOWN, SUCCEEDED, REJECTED |
| updated_at | timestamptz | 기본 now() | 취소 처리·재확인 시각 |

부분 유니크 인덱스 `one_pending_cancellation`은 PROCESSING·UNKNOWN 행을 합쳐 payment_id당 한 건만 허용한다. `pending_cancellation_age`는 같은 상태의 updated_at을 인덱싱한다. 원 결제의 소유권과 잔액은 서비스가 결제 행을 잠근 상태에서 확인한다.

### payment_event

결제별 시간순 이력이다. 가맹점이 순서대로 읽을 때는 복합 PK를 사용하고, Webhook과 정산에서 이벤트 한 건을 참조할 때는 event_id를 사용한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| payment_id | uuid | 복합 PK, FK → payment.id | 이력이 속한 결제 |
| sequence | bigint | 복합 PK | 결제별 순번. `(payment_id, sequence)` 유일 |
| status | varchar(20) | | 발생한 승인·생성 또는 취소 시도의 상태. 취소 이력에는 SUCCEEDED 등의 취소 상태를 기록 |
| occurred_at | timestamptz | 기본 now() | 이력 발생 시각. 정산 대상 선별 기준 |
| event_id | uuid | UQ, 기본 gen_random_uuid() | 결제 전체에서 통용되는 이벤트 식별자 |
| cancellation_id | uuid | NULL 허용, FK → cancellation.id | 취소 이력이면 해당 취소번호, 결제 생성·승인 이력이면 NULL |
| amount_delta | bigint | 기본 0 | 승인 확정은 양수, 취소 성공은 음수, 그 밖의 이력은 0. V3에서 기존 APPROVED 이력도 원 결제 금액으로 채움 |

### mock_card_approval

Mock 카드사가 PG와 독립적으로 커밋한 결과다. PG가 응답을 받지 못하면 payment.id로 이 테이블의 reference를 찾아 대사한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| reference | uuid | PK | PG의 payment.id와 같은 값. PG 테이블로 향하는 FK는 없음 |
| amount | bigint | | 카드사에 전달된 승인 요청 금액 |
| outcome | varchar(20) | | APPROVED 또는 DECLINED |
| visible_at | timestamptz | | 카드사가 결과를 공개하는 시각. 이 시각 전에는 조회에 UNKNOWN을 반환 |

### mock_card_cancellation

Mock 카드사 측 취소 결과다. 원 카드 승인과의 연결은 DB가 보장하며, PG의 취소 시도와는 참조번호로 대조한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| reference | uuid | PK | PG의 cancellation.id와 같은 값. PG 취소 테이블로 향하는 FK는 없음 |
| approval_reference | uuid | FK → mock_card_approval.reference | 취소할 카드사 원 승인 |
| amount | bigint | | 카드사에 전달된 취소 금액 |
| outcome | text | | 카드사가 기록한 SUCCEEDED 또는 REJECTED. 값의 범위는 코드에서 관리 |
| visible_at | timestamptz | | 취소 결과 공개 시각 |

### webhook_subscription

가맹점이 등록한 최신 수신 주소다. 한 가맹점에 최대 한 행이며 재등록 시 URL을 갱신한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| merchant_id | uuid | PK, FK → merchant.id | 구독을 설정한 가맹점 |
| url | text | | 검증을 거친 HTTPS 수신 주소 |

### webhook_delivery

이벤트별로 전송할 내용과 현재 시도 상태를 보관한다. 같은 이벤트를 재전송할 때 이 행의 시도 상태를 갱신한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| event_id | uuid | PK, FK → payment_event.event_id | 전송할 이벤트. 하나의 이벤트에 발송 행 최대 한 건 |
| target_url | text | | 이벤트 발생 당시 구독 URL의 복사본 |
| payload | text | | 서명 및 재전송에 사용하는 JSON 본문 문자열 |
| state | text | 기본 'PENDING' | 워커 상태. PENDING, SENDING, DELIVERED, EXHAUSTED |
| attempts | int | 기본 0 | 현재 재시도 회차. 수동 재전송 예약 시 0으로 초기화 |
| next_attempt | timestamptz | 기본 now() | 다음 시도 가능 시각. SENDING 중에는 임대 만료 시각 |
| last_http_status | int | NULL 허용 | 최근 수신처의 HTTP 응답 코드. 응답 코드를 받지 못하면 NULL |
| lease_token | uuid | NULL 허용 | 시도를 선점한 워커의 토큰. 결과를 기록할 때 소유권 확인 |

애플리케이션의 `PaymentEvents.record`는 구독 중인 가맹점의 APPROVED·DECLINED·SUCCEEDED·REJECTED 이력에 대해 발송 행을 같은 트랜잭션에서 만든다. 이후 구독 URL이 변경돼도 이 행의 target_url과 payload는 유지된다. `webhook_due`는 PENDING·SENDING 행의 next_attempt를 인덱싱한다. V4의 `webhook_delivery_active_lease`는 선점한 행을 임대 토큰으로 조회하는 부분 유니크 인덱스다.

### fee_rule

가맹점의 요율 버전이다. 정산 시 **원 결제 승인 시각** 이전 또는 그 시각에 시작된 규칙 중 가장 최근 규칙을 선택한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| id | uuid | PK | 요율 규칙 식별자 |
| merchant_id | uuid | FK → merchant.id | 규칙이 적용될 가맹점 |
| rate | numeric(9,8) | | 0~1 범위 비율. 예를 들어 0.035는 3.5% |
| effective_from | timestamptz | 복합 UQ | 적용 시작 시각. `(merchant_id, effective_from)` 유일 |
| refund_fee | boolean | | 취소 시 원 승인 수수료를 비례 환입할지 여부 |

### settlement

가맹점별 마감 기간을 저장한다. 금액 합계는 해당 마감에 속한 settlement_item에서 산출한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| id | uuid | PK | 정산 마감 식별자 |
| merchant_id | uuid | FK → merchant.id | 정산 대상 가맹점 |
| period_start | timestamptz | 복합 UQ | 기간 시작, 포함 |
| period_end | timestamptz | 복합 UQ | 기간 끝, 미포함. DB에서 period_end > period_start 검사 |

`(merchant_id, period_start, period_end)`가 유일하므로 같은 기간을 다시 마감하면 기존 마감을 조회할 수 있다. 직전 마감과의 연속성은 서비스가 검사한다.

### settlement_item

마감에 포함된 이벤트 하나의 금액과 적용 요율을 보존한다. 이 행에서 원 결제와 취소 시도를 추적하려면 event_id로 payment_event를 조회한다.

| 컬럼 | PostgreSQL 타입 | 키·기본값·NULL | 의미와 제약 |
| --- | --- | --- | --- |
| event_id | uuid | PK, FK → payment_event.event_id | 정산의 원천 이벤트. 여러 마감에 중복 산입 방지 |
| settlement_id | uuid | FK → settlement.id | 항목을 포함한 마감 |
| rule_id | uuid | FK → fee_rule.id | 적용한 요율 규칙 |
| gross | bigint | | 승인액은 양수, 취소액은 음수로 보존 |
| fee | bigint | | 원 단위 적용 수수료. 환입하면 음수이며 미환입 취소는 0 |

`settlement_items_by_close`는 `(settlement_id, event_id)`를 인덱싱한다. 한 마감의 지급 예정액은 그 항목들의 `SUM(gross - fee)`이며, 서비스는 항목이 없는 마감의 합계를 0으로 반환한다.

## 한 결제를 따라 읽는 예

10,000원 결제가 승인된 뒤 3,000원이 부분 취소되면, payment 한 행에는 amount 10,000과 canceled_amount 3,000이 남는다. cancellation에는 3,000원 취소 시도가 별도 행으로 남는다. payment_event에서 이 결제의 sequence를 따라가면 APPROVED의 amount_delta는 +10,000, 취소 SUCCEEDED의 amount_delta는 -3,000이다. 미확정·중간 이력의 amount_delta는 0이다.

가맹점이 통지를 구독했다면 두 확정 이벤트 각각의 event_id로 webhook_delivery를 조회할 수 있다. 마감 후에는 같은 event_id로 settlement_item을 찾아 승인과 취소가 어느 기간에 얼마의 수수료로 반영됐는지 확인할 수 있다.

## 보조 테이블

테스트 프로필에서는 [테스트 마이그레이션](../../../../test/resources/db/harness/V900000__create_harness_probe.sql)이 `harness_probe`를 만든다. 컬럼은 `id bigint PRIMARY KEY`와 `label varchar(255) NOT NULL`이며 JPA·Querydsl·Flyway 연결을 검증한다. Flyway가 자체 관리하는 `flyway_schema_history`는 적용 버전과 성공 여부를 기록한다.
