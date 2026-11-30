# 결제 생성과 승인

PG는 결제 생성 시 paymentId를 발급한다. 가맹점은 이 번호로 승인·조회·취소를 요청한다. 결제 생성 금액은 KRW 정수로 1원 이상 100,000,000원 이하이다.

```mermaid
stateDiagram-v2
    [*] --> READY : 생성
    READY --> APPROVING : 승인 선점
    APPROVING --> APPROVED : 승인 확인
    APPROVING --> DECLINED : 명시적 거절
    APPROVING --> UNKNOWN : 결과 불명
    UNKNOWN --> APPROVED : 대사로 승인 확인
    UNKNOWN --> DECLINED : 대사로 거절 확인
    APPROVED --> PARTIALLY_CANCELED : 일부 취소 확정
    PARTIALLY_CANCELED --> PARTIALLY_CANCELED : 추가 일부 취소
    PARTIALLY_CANCELED --> CANCELED : 잔액 전부 취소
    APPROVED --> CANCELED : 전액 취소
```

생성 시 인증된 가맹점, 금액, 통화를 저장한다. 승인 명령은 저장된 금액을 사용한다. 확정 전에는 정산 근거로 사용할 수 없다. 서로 다른 승인 키가 동시에 들어와도 READY에서 이동한 요청 하나만 모의 카드사를 호출한다.

멱등성 레코드의 범위는 가맹점·명령 종류·키다. 대상 ID와 정규화한 본문을 요청 지문에 포함한다. 지문이 같으면 진행 중에는 기존 리소스와 202, 완료 후에는 저장된 명령 결과를 반환한다. 다르면 409다. 읽기 API는 최신 상태를 반환한다. 키 만료 후 재사용 정책은 TBD다.

확정 상태, 증가하는 결제별 이력 순번, 명령 결과는 함께 커밋한다. 복구 워커와 늦은 카드사 응답은 같은 참조와 기대 상태를 검사해 한 번만 반영한다. 상반된 최종 결과는 원본 근거를 남겨 조사한다.

인수 테스트는 생성 응답 유실 후 같은 ID 반환, 다른 가맹점이 같은 멱등성 키를 사용해도 결제가 독립적으로 생성되는지 확인, 승인 경합 시 카드사 효과 1건, 카드사 승인 직후 PG 종료 후 대사 성공, 명시적 거절 후 승인액 미발생을 포함한다.
