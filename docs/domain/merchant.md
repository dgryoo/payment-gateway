# 가맹점과 API 인증

쇼핑몰 테스트 클라이언트는 고정 가맹점 키 하나를 모든 결제 API 호출에 사용한다. PG는 환경변수로 설정한 키와 등록된 가맹점의 merchantId 한 개를 연결한다. 키 검증이 성공하면 이 merchantId로 거래 범위를 제한한다. 키가 없거나 틀리면 인증에 실패한다. 결제 API는 PG_MERCHANT_KEY와 PG_MERCHANT_ID를 사용하며, 연결된 가맹점이 DB에 존재하는지 확인한다.

운영자가 가맹점 관리에 사용하는 PG_ADMIN_TOKEN은 별도로 설정한다. 정지 중 허용할 명령은 TBD다.

## 구현된 등록과 조회

운영자는 PG_ADMIN_TOKEN 환경변수로 설정한 토큰을 Authorization 헤더에 Bearer 방식으로 전달한다. 토큰이 비어 있으면 등록과 조회를 모두 거부한다. 이 방식은 초기 개발 환경의 운영자 접근용이며 운영 환경의 인증 방식은 TBD다.

POST /v1/admin/merchants에 {"name":"테스트 가맹점"}을 보내면 서버는 UUID를 발급하고 ACTIVE 상태로 저장한다. 이름은 공백으로만 구성할 수 없고 입력 길이는 최대 255자다. 응답은 201이며 Location 경로를 GET하면 merchantId, name, status가 반환된다. 인증 실패는 401, 잘못된 입력은 400, 없는 ID는 404다.
