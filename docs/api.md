# 쇼핑몰 연동 API 초안

경로 접두사는 /v1이다. 아래 계약은 구현 전 합의를 위한 제안이다. 쇼핑몰은 Authorization: Bearer 헤더에 가맹점 API 키를 보낸다. 서버는 고정 키 하나를 검증하고 설정에 연결된 가맹점으로 처리한다. 운영자 경로는 별도 운영자 인증이 필요하며 수단은 TBD다. 본문은 JSON, 시간은 UTC ISO 8601, 금액은 최소 단위 정수다.

## 거래 API

결제 생성 시 currency는 KRW, amount는 1 이상 100,000,000 이하의 정수다. 같은 가맹점이 같은 생성 키로 같은 금액을 다시 보내면 기존 paymentId를 반환한다. 같은 키로 다른 유효 금액을 보내면 409이고, 같은 금액이라도 새 키로 보내면 별도 결제가 생성된다.

생성·승인·취소에는 Idempotency-Key 헤더를 요구한다. 같은 가맹점·명령·키와 같은 지문이면 기존 결과를 반환한다. READY 생성 응답 재생과 현재 상태 조회는 독립적으로 동작한다.

| 메서드와 경로 | 요청 예시 또는 조건 | 성공 결과 초안 |
| --- | --- | --- |
| POST /payments | {"amount":10000,"currency":"KRW"} | 201, paymentId·amount·currency·status=READY |
| POST /payments/{paymentId}/approvals | {"paymentToken":"mock-token-1"} 가상 토큰만 허용 | 200 APPROVED, 지연·대사 중 202와 조회할 paymentId |
| GET /payments/{paymentId} | 인증된 가맹점의 결제 | 200, 결제 ID·금액·통화·상태·canceledAmount·잔액. 승인 확정 전 취소 가능액은 0 |
| POST /payments/{paymentId}/cancellations | {"mode":"FULL"} 또는 {"mode":"PARTIAL","amount":3000} | 확정 성공 201, 대사 중 202. cancellationId·paymentId·amount·status |
| GET /payments/{paymentId}/cancellations/{cancellationId} | 결제·취소 소속 검증 | 200, 취소 금액·상태·사유 코드 |
| GET /payments/{paymentId}/events | afterSequence, limit | 200, 증가 순번의 items와 nextCursor. 다음 요청의 afterSequence에 커서를 사용 |

승인·취소 거절은 422와 확정 사유 코드, 리소스 ID를 반환하는 안이다. 결과 불명은 202로 반환하고 상태 조회를 안내한다. 형식·금액 오류는 400, 인증 실패는 401, 권한 없는 명령은 403, 타 가맹점 리소스를 포함한 조회 실패는 404, 키 지문 충돌·허용되지 않는 상태 전이는 409를 제안한다. 오류 본문 예시는 다음과 같다.

```json
{"code":"IDEMPOTENCY_CONFLICT","message":"같은 키로 다른 요청이 접수되었습니다.","requestId":"req-42"}
```

## 운영·설정·정산 API

| 권한 | 메서드와 경로 | 입력 → 성공 응답 |
| --- | --- | --- |
| 운영자 | POST /admin/merchants | name → 201 merchantId, status |
| 운영자 | GET /admin/merchants/{id} | id → 200 name, status |
| 운영자 | PATCH /admin/merchants/{id} | name 또는 status → 200 갱신된 가맹점 |
| 가맹점 | PUT /merchant/webhook | url → 200 등록 URL. 서명 키 발급·회전 계약 TBD |
| 운영자 | POST /admin/merchants/{id}/fee-rules | rate, effectiveFrom → 201 feeRuleId |
| 가맹점 | GET /settlements | 기간·커서 → 200 해당 가맹점의 기간별 합계와 다음 커서 |
| 가맹점 | GET /settlements/{id} | id·항목 커서 → 200 통화·기간·총액·수수료·지급 예정액·원천 항목 |

## PG에서 쇼핑몰로 발신

등록한 URL에 POST한다. 예시 본문은 {"eventId":"evt-7","sequence":3,"type":"PAYMENT_APPROVED","paymentId":"pay-1","occurredAt":"2026-11-30T09:00:00Z"}다. 이벤트 ID는 재시도 전체에서 유지한다. 추천 서명은 X-PG-Timestamp와 원문 바이트를 점으로 연결한 값의 HMAC-SHA256을 X-PG-Signature에 싣는 방식이다. 수신 측은 서명과 시각을 확인하고 중복 제거 후 2xx로 응답한다. 인코딩, 허용 시계 오차, 서명 키 교체는 첫 발송 전 확정한다.

Mock 카드사 명령은 PG 내부 경계다. 승인·취소 모두 고유 참조를 받아 결과를 저장하고 참조별 조회를 지원한다. 쇼핑몰의 API 키로 Mock 장애 모드를 설정하는 경로는 제공하지 않는다.

가맹점 등록·단건 조회의 구현 계약과 개발 환경 운영자 인증 설정은 [가맹점 문서](domain/merchant.md)에 있다.

## 구현된 결제 한 건 실행 예시

1. 운영자 API로 등록한 가맹점의 UUID를 .env의 PG_MERCHANT_ID에 넣는다. PG_MERCHANT_KEY에는 쇼핑몰과 공유할 임의의 비밀값을 설정하고 README의 local 프로필로 앱을 재시작한다.
2. 호출하는 쉘의 PG_MERCHANT_KEY에도 같은 값을 설정한다. 아래 예시에서 첫 응답의 paymentId를 PAYMENT_ID에 넣는다. 매번 새 결제를 만들 때는 새 생성 키를 사용한다.
3. 기본 동작은 승인 성공이다. PG_MOCK_MODE를 변경하고 재시작하면 다른 서버 시나리오를 재현할 수 있다.

```bash
curl -i http://localhost:8080/v1/payments \
  -H "Authorization: Bearer ${PG_MERCHANT_KEY}" \
  -H 'Idempotency-Key: create-example-1' -H 'Content-Type: application/json' \
  -d '{"amount":10000,"currency":"KRW"}'

curl -i "http://localhost:8080/v1/payments/${PAYMENT_ID}/approvals" \
  -H "Authorization: Bearer ${PG_MERCHANT_KEY}" \
  -H 'Idempotency-Key: approve-example-1' -H 'Content-Type: application/json' \
  -d '{"paymentToken":"mock-token-1"}'

curl -i "http://localhost:8080/v1/payments/${PAYMENT_ID}" \
  -H "Authorization: Bearer ${PG_MERCHANT_KEY}"
```

| PG_MOCK_MODE | 승인 요청과 이후 조회 |
| --- | --- |
| APPROVE | 200 APPROVED |
| DECLINE | 422 DECLINED, 사유 CARD_DECLINED |
| DELAY | 202 UNKNOWN. 카드사 결과는 3초 뒤 공개되고 다음 대사에서 APPROVED |
| TIMEOUT_AFTER_COMMIT | 카드사는 이미 승인했으나 응답 유실로 202 UNKNOWN. 다음 대사에서 APPROVED |
| TIMEOUT_BEFORE_COMMIT | 카드사에 기록되기 전에 202 UNKNOWN. 장애 모드를 해제하고 재시작하면 기존 참조로 재처리 |

결제 생성·승인 키는 공백을 제외한 출력 가능한 ASCII 1~128자다. 승인 입력은 mock- 접두사와 영숫자·밑줄·하이픈 1~100자로 이루어진 가상 토큰이다. 같은 생성 요청은 승인 완료 후에도 최초의 201 READY를 재생한다. 진행 중인 같은 승인 요청은 202, 같은 키에 다른 본문은 409, 다른 키로 이미 선점된 결제를 승인하면 409다. 상태 전이 이력은 DB에 저장하며 아래 이력 API에서 조회한다.

## 취소·이력·Webhook·정산 API

아래 경로에는 /v1 접두사를 붙인다. 운영자 요청은 PG_ADMIN_TOKEN, 가맹점 요청은 PG_MERCHANT_KEY를 Bearer 토큰으로 사용한다.

| 권한·메서드 | 경로 | 요청과 결과 |
| --- | --- | --- |
| 운영자 PATCH | /admin/merchants/{id} | name 또는 status(ACTIVE, SUSPENDED) 변경 |
| 가맹점 POST | /payments/{id}/cancellations | Idempotency-Key 필수. 전액은 {"mode":"FULL"}, 부분은 {"mode":"PARTIAL","amount":3000}. 201 성공, 202 미확정, 422 카드사 거절, 409 충돌 |
| 가맹점 GET | /payments/{id}/cancellations/{cancellationId} | 취소 ID·상태·금액 조회 |
| 가맹점 GET | /payments/{id}/events | afterSequence(기본 0), limit(1~200). 결제별 순번, eventId, 상태, 취소 ID, 확정 금액 변동 반환 |
| 가맹점 PUT | /merchant/webhook | {"url":"https://shop.example/pg/results"}. 서버의 허용 호스트와 서명 키를 먼저 설정 |
| 운영자 GET | /admin/merchants/{id}/deliveries/{eventId} | 시도 횟수, 최근 HTTP 상태, 다음 시도 시각, 전송 상태 |
| 운영자 POST | /admin/merchants/{id}/deliveries/{eventId}/retry | EXHAUSTED 건의 동일 eventId 재전송 예약 |
| 운영자 POST | /admin/merchants/{id}/fee-rules | 예시 {"rate":0.035,"effectiveFrom":"2026-12-01T00:00:00Z","refundFee":true}. rate는 0~1 사이 비율 |
| 운영자 POST | /admin/merchants/{id}/settlements | periodStart, periodEnd를 UTC 오프셋 포함 시각으로 전송. 200 마감 요약. 같은 기간은 기존 정산 ID 반환 |
| 가맹점 GET | /settlements | before(기간 종료 시각), limit로 최근 마감부터 조회 |
| 가맹점 GET | /settlements/{id} | after(항목 eventId), limit로 수수료 근거 항목 조회 |

예를 들어 10,000원 승인 후 3,000원 부분 취소를 요청하면 결제 조회의 canceledAmount는 3,000, cancelableAmount는 7,000이다. 이후 FULL을 요청하면 남은 7,000원을 취소한다. 최초 승인 키를 재전송하면 승인 당시의 APPROVED 응답이 재생되고, 결제 GET에는 현재 CANCELED가 반환된다.

Webhook 수신 설정은 [통지 정책](domain/webhook.md), 환입과 반올림 예시는 [정산 정책](domain/settlement.md)에 있다.
