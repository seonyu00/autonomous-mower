# API 및 실시간 계약

## Jetson 남은 경로의 무구동 관제 조회

웹 CPP 예정 경로와 별도로, 로봇별로 최신 Jetson 경로 보고 한 건을 보존한다. 최초 적용의 출처는 `preview`이며 관제 지도에는 `무구동 미리보기`로 표시한다. 경로 보고는 주행 승인이나 정지 확인에 사용하지 않는다. 실제 r41 `drive_status` 연결은 원본 로그로 좌표·갱신·보류 상태를 확인한 뒤 진행한다.

공통 경로는 `/api/robots/{robotId}/jetson-route`다. 조회는 `robots:read`를 요구한다. 세션 등록과 보고는 기본 비활성화이며 격리 시험 환경에서 `app.jetson-route.preview-write-enabled=true`와 `control:write`를 함께 사용한다. 보고는 세션을 등록한 계정만 제출할 수 있다. 운영 장비 귀속 인증은 후속 계약이다.

| 메서드·경로 | 요청과 응답 |
| --- | --- |
| `GET /latest?workZoneId=<ID>&workZoneVersion=<VERSION>` | 현재 구역의 `generation`, 세션·revision·상태, 보고·서버·만료 시각과 `remainingPath`를 반환한다. 응답은 캐시를 사용하지 않는다. 해당 구역에 보고가 없으면 `unreported`와 마지막 세대를 반환한다. |
| `POST /sessions` | `{sessionId, workZoneId, workZoneVersion, expectedGeneration, sourceMode:"preview"}`를 받는다. 현재 세대와 일치하면 새 세대로 등록하며 최초 기대 세대는 0이다. 응답은 `{sessionId, generation}`이다. |
| `PUT /sessions/{sessionId}/latest` | `generation`, `workZoneId`, `workZoneVersion`, `sequence`, `routeRevision`, `status`, `reason`, `statusObservedAt`, `routeGeneratedAt`, `observationObservedAt`, `remainingPath`를 받는다. 응답 형식은 GET과 같다. |

`available`은 좌표 범위를 만족하는 순서대로의 WGS84 `{lat, lon}` 2~4,000점과 revision 및 세 시각이 필요하다. `pending`, `held`, `failed`, `ended`는 빈 경로로 보고한다. `unreported`와 `stale`은 조회 상태다. 시각은 UTC ISO 8601을 사용한다. `reason`은 소문자 영문·숫자·밑줄 1~64자다. 요청 본문이 256 KiB를 초과하면 `413`, 구역 변경은 `409 WORK_ZONE_CONFLICT`, 세대·보고 순서 충돌은 `409 JETSON_ROUTE_CONFLICT`다.

서버는 같은 세션·sequence의 동일 내용 재전송에 최초 수신 시각을 유지한다. 낮은 sequence·revision, 종료 후 새 보고, 이전 세대 보고를 거부한다. 보고의 유효 표시 시간은 `min(statusObservedAt, receivedAt) + 3초`다. 원본 상태가 3초 이상 오래됐거나 서버 시각보다 500ms를 초과해 앞선 `available`은 거부한다. 만료 후 조회는 `stale`과 빈 경로를 반환한다. 두 시간값은 무구동 관제 표시 기준이다.

지도에서는 `Jetson 남은 경로`의 `경로 표시`를 켤 때 약 1초마다 조회한다. 유효한 선을 갱신하고 표시가 만료되거나 보류·편집·구역 변경·조회 실패가 발생하면 선을 지운다. 기존 예정 경로의 생성·조회는 별도 계약을 따른다.

같은 경로의 `/preview-run` 아래에서 `POST /start`에 `{id, zoneId, zoneVersion, lockVersion}`을 보내면 현재 제어권과 저장 구역을 검사해 5초 실행 요청을 만든다. `POST /{id}/renew`는 요청 계정과 제어권이 일치할 때만 수명을 연장한다. `POST /{id}/stop`은 해당 계정의 요청을 종료한다. Jetson 작업자는 `GET /preview-run`으로 요청을 확인한다. 이 API는 `control:write` 권한과 기존 미리보기 쓰기 설정을 요구하며, 메모리에 로봇별 활성 요청 한 건을 보관한다. 주행 모드나 MQTT 제어 명령에는 영향이 없다.

## 실시간 듀얼 GPS 기체 방향

`/topic/robots/{robotId}/telemetry`에는 선택적 nullable `headingDegrees`, `headingSource`, `headingObservedAt`을 전달한다. 유효한 출처는 `dual-gps`이며 북쪽 0°·동쪽 90°·시계 방향의 기체 전방 방위를 뜻한다. 이전 MQTT payload와 기존 Java 생성자 호출은 방향 null로 호환한다. 좌표·배터리 등 기존 필드는 방향 누락과 별개로 처리한다.

웹은 실제 모드에서 이 방향만 마커에 반영하고 좌표 변화로 방향을 대신 추정하지 않는다. 측정부터 엣지 송신·서버 수신까지의 경과 시간과 브라우저 수신 후 단조 시계의 경과로 표시 수명을 계산한다. 값이 없거나 3초 한도가 지나면 화살표와 각도를 숨기고 `듀얼 GPS 방향 대기`를 표시한다. 브라우저 전달 지연의 정확한 상한이나 센서 정확도를 보증하는 제어 계약은 아니다. 샘플 모드는 기존 샘플 경로 방향을 사용한다.

실시간 필드 확장이며 DB 마이그레이션과 새로운 방향 이력 API는 추가하지 않는다. 운영 웹에는 새 프런트 코드 배포가 필요하다.

## 듀얼 GPS 비전 관측 입력 — 2026-11-16

`POST /api/robots/{robotId}/vision-map/observations`는 기존 HTTPS Bearer 로그인과 `control:write` 권한을 사용한다. 등록 로봇과 현재 작업 구역 버전을 검사하고 `VisionMapService.record`를 통해 저장한다. 이 권한과 입력은 실제 장비 신원·센서 정확도나 주행 허가를 보증하지 않는다. 새 MQTT 토픽이나 공개 무인증 입력은 추가하지 않는다.

본문은 `{version, sessionId, observations:[...]}`이다. version은 필수 비음수 정수, sessionId는 1~64자, observations는 1~20개다. 각 항목은 `observationId`(1~128자), `observedAt`(실제 촬영 UTC 시각), `objectType`을 가진다. 저장 ID는 `sessionId:observationId`로 합치며 총 128자를 넘으면 거부한다. 같은 ID·내용의 재전송은 기존 기록을 다시 만들지 않으며 다른 내용이면 거부한다.

- `PERSON`: 유효한 WGS84 `longitude`, `latitude`를 받고 기존 어댑터에서 반경 1m의 `DANGEROUS` 표시 영역으로 변환한다. 1m는 시각화용이며 실제 크기·안전거리가 아니다.
- `TREE_CANDIDATE`, `BUSH_CANDIDATE`: `area:{type:"Polygon",srid:4326,geometry:{type:"Polygon",coordinates:[...]}}`를 받는다. 외곽 고리 1개·최대 33점과 유한한 2차원 좌표를 검사하고 `UNKNOWN`으로 저장한다. 객체 후보를 예초 가능이나 확정 위험으로 승격하지 않는다.

서버는 다각형을 저장 구역과 교차해 구역 밖·내부 제외 영역을 제거한다. 교집합이 없거나 미래 시각·잘못된 입력이면 400, 버전 충돌이면 409, 미인증이면 401, 쓰기 권한이 없으면 403이다. 한 배치는 하나의 트랜잭션으로 처리하며 잘못된 항목이 있으면 전체를 되돌린다. 성공 응답은 `{success:true,data:{accepted:<항목수>}}`이며 실제 구동·절삭 확인을 뜻하지 않는다.

Jetson은 시작 시 기존 GET work-zone으로 다각형과 버전을 고정하고, 출력 파일에 구역 해시와 세션 ID를 기록한다. 동일 실제 시각의 두 RTK Fixed 위치, 43cm±5cm 기준선, 3초 미만 위치·방향·촬영값을 사용하는 시험 경로다. 위치·방향·깊이를 지도 좌표로 연결할 수 없는 관측은 전송하지 않는다. 최대 20개를 넘는 프레임은 일부를 조용히 자르지 않고 전송을 보류한다.

실패한 한 프레임은 로컬 `web-pending.json`에 보존하고 같은 ID·촬영 시각으로 재시도한다. 대기 중 모든 새 프레임의 보관을 보장하지 않는다. 4xx는 상태 확인이 필요해 전송을 중단하고 파일을 남긴다. 구역 버전 변경 후 최신 버전을 옛 관측에 덧붙이지 않으며 새 구역으로 다시 시작한다. 조회는 기존 GET vision-map과 네이버 비전 오버레이를 사용하고, 5분 경과 표시와 위험 이력 30일 보관 정책을 유지한다.

## 수동 잠금 원인과 영상 화면 이탈 — 2026-11-12

실시간 로봇 상태에 선택적 문자열 `manualLockReason`을 추가한다. 기존 `edgeState=manual-serial-locked`는 유지한다. 현재 지원하는 원인은 `remote-active`, `serial-status-timeout`, `serial-error`, `serial-loop-delayed`, `serial-backlog`, `serial-invalid`, `input-timeout`, `input-expired`, `stop-requested`다. 원인 필드가 없거나 지원하지 않는 값은 원인 미확인으로 표시하고 재개를 자동 허용하지 않는다. 상태 이벤트에는 수신한 원인도 기록한다.

영상의 3분 유예는 동일 로그인·로봇의 프런트 WebRTC 연결 수명 정책이다. 탭 숨김과 SPA 화면 이동에 적용하며 직접 종료·로그아웃·권한 상실·로봇 전환·브라우저 종료에는 적용하지 않는다. 새 API나 MediaMTX 서버 유예 정책을 추가하지 않는다. 브라우저의 백그라운드 실행 제한으로 정확한 종료 시각을 보장하지 않으며 복귀 시에도 경과 시간을 검사한다.

## 비전 관측 지도 조회 — 2026-11-11

`GET /api/robots/{robotId}/vision-map?version=<WORK_ZONE_VERSION>&before=<HISTORY_CURSOR>`는 `robots:read` 권한으로 조회한다. `before`는 선택 사항이다. 등록 로봇과 현재 작업 구역 버전을 검사하고 구역 변경 시 충돌을 반환한다. 응답은 `robotId`, `version`, `serverTime`, `regions`, `dangerHistory`, `nextHistoryCursor`다. 위험 이력은 ID 내림차순 100건씩이며 다음 페이지에는 `nextHistoryCursor`를 `before`로 보낸다. 이전 구역 버전의 위험 이력도 버전을 함께 반환하지만 현재 지도 영역에는 섞지 않는다.

영역은 `id`, `observationId`, `version`, `state`, `source`, `observedAt`, `receivedAt`, GeoJSON `geometry`와 `stale`을 가진다. 좌표 순서는 경도·위도(WGS84), geometry는 Polygon 또는 MultiPolygon이다. 분류는 `MOW_NOW`(예초 가능 후보), `DANGEROUS`(위험), `DEFERRED_MOWABLE`(예초 보류), `NOT_MOWABLE`(예초 불가), `UNKNOWN`(미확인)이다. 관측 시각부터 5분 이상 지나면 `stale=true`로 반환한다. 이는 주행 허용·위험 해제·실제 예초 면적 판단이 아니다.

`VisionMapService.record`는 내부 입력이며 HTTP 쓰기 API와 실제 MQTT·Jetson 입력은 추가하지 않았다. 구역 버전과 좌표 유효성을 검사하고 작업 구역으로 잘라 저장한다. 같은 관측 ID·내용의 재전송은 최초 수신 시각을 갱신하지 않는다. 같은 ID의 다른 내용은 거부한다. 겹친 범위만 최신 관측으로 교체하고 늦게 도착한 과거 관측은 최신 영역을 덮어쓰지 않는다. 관측 시각이 같으면 먼저 저장된 영역을 유지한다. 미래 시각·완전히 범위 밖 입력은 거부한다. 실제 입력 연결 전에 측정 시계·좌표 보정과 출처 인증 계약을 확인해야 한다.

위험 원본 영역은 최초 서버 수신부터 30일 동안 이력으로 조회하고 이후 즉시 조회에서 제외한다. 매시간 정리 작업이 만료 원본 영역을 삭제한다. 현재 지도에 남은 최신 위험 영역은 별도이며 30일 만료로 지우지 않고 오래된 정보로 표시한다. 위험 외 분류는 현재 지도에 필요한 영역만 유지한다. 덮인 일반 관측과 만료된 위험은 분류·출처·시각도 지우고 ID·버전·지문 등 중복 방지용 최소 정보만 남긴다. 이 식별 정보의 용량 관리와 실제 비전 입력 빈도는 외부 수신기를 연결하기 전에 확인해야 한다.

웹은 관측 표시를 켠 동안 조회 완료 후 1초 간격으로 다시 읽는다. 화면에는 최근 관측·오래됨·미관측·조회 실패와 위험 이력을 구분하며, 실패·구역 편집·샘플 모드·버전 변경 때 이전 오버레이를 숨긴다. 실제 데이터가 없으면 예시로 대체하지 않는다. 개발 검증은 내부 입력과 격리 DB에서만 수행한다. CPP·AUTO·예초 면적 계산에는 연결하지 않았다.

이 문서는 `SRS.md`, `docs/frontend-masterplan.md`, `docs/development-log.md`와 현재 프론트엔드 구현을 기준으로 Spring Boot 백엔드가 우선 맞춰야 할 REST/STOMP/WebRTC signalling 계약을 정의한다.

SRS에 endpoint 경로와 signalling 방식은 상세 명시되어 있지 않다. 따라서 `/api/...`, `/topic/...`, WebRTC REST signalling 경로는 프론트엔드 구현과 masterplan에 맞춘 **추정 계약**이다. 백엔드 구현 중 변경이 필요하면 이 문서를 먼저 갱신한 뒤 프론트엔드 타입을 맞춘다.

## 1. 공통 원칙

- 운영 환경의 웹 구간은 HTTPS/WSS만 허용한다.
- 엣지 단말과 서버 간 MQTT는 MQTTS, TLS 1.2 이상을 사용한다.
- REST 인증은 `Authorization: Bearer <accessToken>` 헤더를 기본으로 한다.
- STOMP 인증은 백엔드 정책 확정 전까지 `CONNECT` header의 `Authorization: Bearer <accessToken>`을 우선안으로 둔다.
- 모든 timestamp는 ISO-8601 UTC 문자열을 사용한다. 예: `2026-05-30T01:00:00.000Z`.
- 모든 좌표는 WGS84 longitude/latitude 순서이며 SRID 4326이다.
- 에러 응답은 모든 REST endpoint에서 동일한 형태를 사용한다.

```json
{
  "error": {
    "code": "CONTROL_LOCK_NOT_HELD",
    "message": "Control lock is not held by the requester.",
    "details": {
      "robotId": "<ROBOT_ID>"
    },
    "timestamp": "2026-05-30T01:00:00.000Z",
    "requestId": "req-20260530-0001"
  }
}
```

권장 HTTP status:

- `400`: validation error
- `401`: unauthenticated
- `403`: permission denied
- `404`: resource not found
- `409`: control lock/version conflict
- `423`: robot locked by another operator
- `429`: rate limited
- `500`: server error
- `503`: robot/backend transport unavailable

## 2. 인증과 RBAC

### 역할(Roles)

프론트엔드 현재 role:

- `read-only`
- `operator`
- `supervisor`
- `admin`

### 권한(Permissions)

프론트엔드 현재 permission:

- `robots:read`
- `telemetry:read`
- `history:read`
- `logs:read`
- `settings:read`
- `control:write`
- `control:takeover`

WebRTC 영상은 SRS상 별도 권한명이 없으므로 현재 프론트엔드는 `telemetry:read`를 영상 조회 권한으로 사용한다. 백엔드가 `video:read`를 추가하려면 프론트엔드 RBAC도 함께 변경한다.

## 3. REST API

### 3.1 인증(Auth)

#### `POST /api/auth/login`

Request:

```json
{
  "adminId": "<ADMIN_ID>",
  "password": "<ADMIN_PASSWORD>"
}
```

Response `200`:

```json
{
  "accessToken": "<JWT_TOKEN>",
  "tokenType": "Bearer",
  "expiresAt": "2026-05-30T09:00:00.000Z",
  "user": {
    "id": "<ADMIN_ID>",
    "name": "<ADMIN_NAME>",
    "role": "admin",
    "permissions": ["robots:read", "telemetry:read", "control:write", "control:takeover"]
  }
}
```

### 3.2 로봇(Robots)

#### `GET /api/robots`

Permission: `robots:read`

Response `200`:

```json
[
  {
    "id": "<ROBOT_ID>",
    "modelName": "Orin NX Model-A",
    "connectionState": "online",
    "active": true,
    "lastSeenAt": "2026-05-30T01:00:00.000Z"
  }
]
```

`connectionState`: `online | degraded | offline`

#### `GET /api/robots/{robotId}`

Permission: `robots:read`

`control`은 추가로 `telemetry:read`가 있을 때 서버의 현재 제어 상태를 반환한다. 해당 권한이 없으면 `null`이다. 이 상태는 서버 메모리의 제어권·모드·긴급 정지 상태이며 Jetson·STM32의 실제 물리 실행 여부를 보증하지 않는다. 상세 응답 형식은 유지한다.

Response `200`:

```json
{
  "id": "<ROBOT_ID>",
  "modelName": "Orin NX Model-A",
  "connectionState": "online",
  "active": true,
  "lastSeenAt": "2026-05-30T01:00:00.000Z",
  "control": {
    "lockState": "held",
    "controlOwner": "admin",
    "mode": "manual",
    "emergency": false
  }
}
```

### 3.3 작업 구역(Work Zone)

PostGIS 저장 요구사항: `GEOMETRY(Polygon, 4326)`.

SRS 7.3의 현재 정책은 로봇당 활성 작업 구역 1개다. 현재 테이블에는 비활성·이력 구분이 없으므로 `work_zone.robot_id` 고유 제약으로 한 행만 저장한다.

실제 모드에서는 네이버 지도 초기화가 완료된 경우에만 작업 구역 편집·저장을 허용한다. 로딩·초기화 실패·런타임 오류 상태에서는 기존 구역 GET과 편집 초안은 유지하지만 새 편집과 PUT 저장은 제한한다. 대체 지도는 저장된 Polygon의 좌표 범위를 이용한 읽기 전용 도식이며 실제 현장 배경 지도가 아니다. 고정 샘플 범위의 클릭·드래그 좌표 생성은 명시적 개발 작업 구역 Mock에서만 허용하고 실제 DB에는 저장하지 않는다. 텔레메트리 Mock 설정은 이 편집·저장 정책을 바꾸지 않는다.

최초 생성은 `expectedVersion: null`, 기존 구역 수정은 마지막 조회에서 받은 version을 전달한다. 기존 구역에 null 버전을 보내거나 버전이 맞지 않는 경우, 삭제된 구역에 과거 버전으로 저장하는 경우, 동일 버전의 동시 수정 및 최초 생성 경쟁의 패자는 `409 WORK_ZONE_CONFLICT`로 응답한다. 수정의 최종 경쟁은 JPA `@Version`의 조건부 UPDATE가 판정하며 flush 후 새 버전을 반환한다. 프론트는 충돌 시 꼭짓점과 편집 상태를 유지하고 최신 구역을 명시적으로 다시 불러오도록 안내한다. 재조회는 편집 꼭짓점을 덮지 않으며 변경 내용을 확인한 뒤 새 버전으로 저장한다.

#### `GET /api/robots/{robotId}/work-zone`

권한: `robots:read`

Response `200`:

```json
{
  "zoneId": 12,
  "robotId": "<ROBOT_ID>",
  "version": 4,
  "updatedAt": "2026-05-30T01:00:00.000Z",
  "zone": {
    "type": "Polygon",
    "srid": 4326,
    "geometry": {
      "type": "Polygon",
      "coordinates": [
        [
          [127.0001, 37.5001],
          [127.0005, 37.5001],
          [127.0005, 37.5005],
          [127.0001, 37.5005],
          [127.0001, 37.5001]
        ]
      ]
    }
  }
}
```

No active zone response may be `200 null` or `404 WORK_ZONE_NOT_FOUND`. Pick one policy and keep it consistent.

#### `PUT /api/robots/{robotId}/work-zone`

권한: `control:write` 또는 백엔드에서 정의한 작업 구역(Work Zone) 쓰기 권한. 현재 프론트엔드에는 별도 작업 구역 권한이 없으므로 `control:write`를 기본 가정으로 둔다.

Request:

```json
{
  "robotId": "<ROBOT_ID>",
  "expectedVersion": 4,
  "zone": {
    "type": "Polygon",
    "srid": 4326,
    "geometry": {
      "type": "Polygon",
      "coordinates": [
        [
          [127.0001, 37.5001],
          [127.0005, 37.5001],
          [127.0005, 37.5005],
          [127.0001, 37.5005],
          [127.0001, 37.5001]
        ]
      ]
    }
  }
}
```

Response `200`:

```json
{
  "saved": true,
  "robotId": "<ROBOT_ID>",
  "zoneId": 12,
  "version": 5,
  "updatedAt": "2026-05-30T01:01:00.000Z"
}
```

검증 요구사항:

- geometry type은 `Polygon`이어야 한다.
- SRID는 `4326`이어야 한다.
- exterior ring은 최소 4개 position을 가져야 한다.
- ring은 닫혀 있어야 한다.
- longitude 범위: `-180..180`
- latitude 범위: `-90..90`
- exterior ring은 자기 교차가 없어야 한다.

#### `POST /api/robots/{robotId}/work-zone/cpp-preview`

`robots:read` 권한으로 저장된 작업 구역의 예정 경로만 생성한다. 요청에는 좌표·실행 파일·명령을 받지 않는다. MQTT·ROS 명령 발행과 결과 영속화는 없다.

```json
{"expectedVersion": 5, "cellSizeM": 0.2}
```

성공 시 공통 `ApiResponse.data`에 다음 형식이 반환된다. `path` 순서는 CPP가 반환한 이동 순서이며 빈 배열도 성공 응답이다.

```json
{
  "robotId": "<ROBOT_ID>", "zoneId": 12, "version": 5, "cellSizeM": 0.2,
  "rows": 22, "columns": 17, "origin": {"lat": 37.0, "lon": 127.0},
  "path": [{"lat": 37.00003144, "lon": 127.00003936}]
}
```

- 저장 GeoJSON `[경도, 위도]`를 CLI의 `{lat, lon}`으로 바꾼다. 외곽은 `polygon`, 내부 제외 고리는 `holes`로 모두 전달하며 사각형으로 바꾸지 않는다.
- 유한 좌표·유효 Polygon·위도 ±85도·경도 ±180도, 전체 고리의 닫는 점 제외 합계 최대 500점, 위경도 폭 각각 1도 이하, HD-7000W 예초 폭을 넘지 않도록 격자 간격 0.2~0.65m를 검사한다. 지구 반경 6,378,137m와 위경도 범위의 보수적 직사각형으로 계산한 격자는 최대 100,000개다.
- 실행 전후 버전 변경은 409 `WORK_ZONE_CONFLICT`, 잘못된 입력은 400 `CPP_INPUT_INVALID` 또는 `INVALID_REQUEST`다. 구역 미등록은 404다.
- 구역의 남북 높이 또는 평균 위도로 보정한 동서 폭이 격자 간격보다 작으면 CLI 실행 전에 422 `CPP_GRID_TOO_LARGE`로 거부하고 `격자 간격을 줄이세요`를 안내한다. 격자를 만들 수 있지만 반환 경로가 빈 경우는 기존처럼 200이다.
- 기본 실행 제한 5초, stdout 2MiB, 반환 경로 20,000점, 서버 인스턴스당 동시 실행 1개다. 설정 시간의 상한은 30초이며 출력 상한은 설정으로 늘릴 수 없다. stderr는 보관하지 않는다.
- 웹은 네트워크·DB 대기·응답 본문 처리를 포함한 요청을 15초로 제한하고 재시도를 허용한다. 웹 취소가 서버의 DB 처리 중단을 보장하지는 않는다.
- 503 `CPP_UNAVAILABLE`/`CPP_BUSY`, 502 `CPP_FAILED`/`CPP_OUTPUT_INVALID`, 504 `CPP_TIMEOUT`으로 실패를 구분한다.
- 제공된 HD-7000W 길이 1.150m·폭 1.030m의 외접원 반경 약 0.772m로 경로점과 연결선의 경계·장애물 여유를 검사한다. 경로점은 차체 기하 중심이며 예초 줄 간격은 0.65m 이하로 계산한다. 차체·격자 여유로 이동 가능 영역이 분리되면 임의 직선이나 일부 영역만 반환하지 않고 502 `CPP_FAILED`로 실패한다. 서버는 반환 경로선 전체가 저장 다각형 내부인지 검사하고 이탈·경계 접촉 결과를 `CPP_OUTPUT_INVALID`로 거부한다.
- **실기체 주행 승인, 실제 장애물 회피, 커버리지 90%, 장착 오프셋·추가 안전 여유·실제 회전 궤적·GPS 오차는 검증하지 않는다.** 사용자가 제공한 높이 0.600m는 제원에 보존하되 2D 경로 계산에는 사용하지 않는다. 실제 날 작동·예초 완료 면적은 집계하지 않는다. 다른 사용자의 저장을 실시간으로 웹에 알리는 기능은 없으며, 재조회 및 다음 생성 시 버전을 확인한다.

### 3.4 이력(History)

#### `GET /api/history?robotId=&from=&to=`

Jetson의 업로더는 `PUT /api/history/runs/{id}/lifecycle?robotId=`로 작업 세션 시작·종료를 보고한다. `control:write` 권한 또는 해당 로봇의 `edge:mission:upload` 권한을 사용한다. JSON 본문은 신호 UUID `id`, `kind`(`start` 또는 `end`), UTC 기준 `signalAt`으로 구성한다. 같은 신호의 재전송은 204를 반환한다. 시작이 저장되기 전 종료나 충돌한 신호는 409로 응답한다. r61 자동 등록의 완료 상태는 세션 마감을 의미한다.

Permission: `history:read`

기존 날짜별 API는 유지한다. 화면은 이 결과를 `작업 구분 전 기록`으로 표시하며 작업 시작·종료를 추정하지 않는다. 별도 `GET /api/history/runs?robotId=&from=&to=`도 같은 권한과 UTC Instant 조건을 사용한다. 새 조회는 기간에 걸쳐 있는 작업 전체를 반환하며 종료가 미확인인 작업은 시작 이후 기간의 조회에 포함될 수 있다. 기존 위치 조회와 새 작업 조회는 서로 다른 출처이며 작업에 GPS를 연결하기 전 과거 위치를 자동 복사·분할하지 않는다.

`PUT /api/history/runs/{id}/replay?robotId=`는 시작·종료 보고와 같은 권한으로 종료 확인된 작업의 gzip JSONL을 등록한다. 본문은 `application/gzip`이며 첫 행의 `server_run_id`가 URL의 작업 UUID와 같아야 한다. 무구동 로그, 종료 기록이 없는 로그, 형식 오류는 400으로 거부한다. 작업이나 로봇 불일치는 404, 종료 대기 또는 기존 파일과의 충돌은 409, 압축 16 MiB 초과는 413이다. 같은 파일을 다시 보내면 204를 반환하고 다른 파일로 덮어쓰지 않는다. 같은 URL의 GET은 `history:read` 권한으로 등록된 로그를 반환한다.

`accounts:write` 권한으로 `POST /api/robots/{robotId}/edge-work-zone-tokens`에 `label`과 `purpose: "mission-upload"`를 지정하면 두 작업 이력 PUT 전용 토큰을 발급한다. `purpose` 생략 또는 `"work-zone"` 지정은 기존 작업 구역 토큰을 발급한다. 업로드 토큰으로 다른 로봇을 요청하면 404를 반환한다.

작업별 조회 응답에는 `id`, `robotId`, `startedAt`, `endedAt`(미확인 시 null), `lastObservedAt`, `checkedAt`, `status`(`running|completed|unconfirmed`), `routeSegments`, `distanceMeters`, `hasGpsGap`, `distancePartial`, `coveragePercent`, `events`가 있다. 시각은 UTC다. 상태 신호의 최종 서버 관측 후 30초 이상이면 `unconfirmed`이며 실제 종료를 확정하지 않는다. 동일 작업의 새로운 신호를 확인하면 같은 ID로 이어 표시한다. 중복·역순 신호는 최종 관측 시각을 연장하지 않고 확인된 종료는 이전 상태로 되돌리지 않는다.

`routeSegments`는 각각 Point 또는 LineString인 Feature 배열이다. GPS가 없으면 빈 배열이며 작업 자체는 유지한다. 측정 시각의 간격이 3초 이상이거나 위치가 없으면 구간을 분리한다. 거리는 연속 측정 구간만 합산하고 구간이 없으면 null, 실제 정지는 0이다. 시작·종료 경계나 중간 위치가 부족하거나 아직 종료되지 않은 경우 `distancePartial`을 표시한다. GPS 오차·튀는 좌표의 현장 보정은 아직 없으므로 측정 경로의 계산값이며 검증된 실측 이동 거리로 보장하지 않는다. 커버리지는 null이다. 이벤트는 해당 작업에서 확인한 시작·종료만 포함하며 기존 오류 로그를 시간대만으로 결합하지 않는다.

2026-11-07 PC 준비: V12·V13과 내부 `AutonomousRunService`·`RunSignalPersistence`를 추가했다. 실제 신호 수신용 REST 쓰기 API·MQTT 구독은 제공하지 않는다. PC 내부 입력은 `InboundRecord.run`으로 기존 SQLite spool에 넣고 DB 복구 후 처리한다. 입력은 신호 ID·작업 ID·로봇 ID·종류(`start|state|end|gps`)·신호 시각과 좌표를 사용하며 최초 서버 관측 시각을 별도로 보존한다. 신호 ID 재전송은 DB 커밋 뒤 재처리에도 중복 반영하지 않고, 같은 ID의 다른 내용은 충돌로 표시한다. 실제 입력 경로의 인증·등록 확인과 MQTT 계약은 장비 확인 후 연결한다.

시작 없는 종료·상태·GPS 신호는 PostgreSQL의 별도 원본 기록으로 옮기므로 다른 로봇의 spool 처리를 막지 않는다. 조회 시 시작 시각과 거리는 null이며 `waitingSince`는 최초 서버 관측 시각이다. 즉시 `pending-start`, 24시간 이상이면 `start-unconfirmed`, 내용 충돌은 `conflict`로 반환한다. 24시간이 지나도 원본을 자동 삭제하지 않으며 유효한 시작이 나중에 오면 같은 로봇·작업 ID의 신호를 대조해 자동 연결한다. 시작·종료 역전, GPS 범위 밖 시각과 중복 좌표 충돌은 정상 완료로 만들지 않는다. 일반 telemetry·오류 관측 실행 ID를 작업 ID로 대신하지 않는다. 대기 시각·상태는 서버 재시작 후에도 저장된 최초 관측 시각으로 계산하며 DB 복구 시각을 새로운 관측으로 쓰지 않는다.

SQLite의 기존 주 파일 한도 32MiB를 공유한다. 한도 초과나 영구 오류는 기존 `recording.possibleGap`으로 누락 가능성을 표시한다. 디스크 오류나 서버 수신 전 유실까지 복구하지 못한다. DB가 사용 불가인 동안 이력 조회도 실패할 수 있어 즉시 표시란 조회 가능한 보관 기록의 상태를 뜻하며 장애 중 DB 조회 성공을 보장하지 않는다. 원본 신호의 PostgreSQL 장기 보관은 자동 삭제하지 않으며 별도 보관·정리 정책은 미정이다. 실제 GPS 측정 출처와 신호 인증·발행 주기·위치 이상치 처리는 미확인이다. 화면의 최신 상태는 재검색으로 확인한다.



- 화면의 시작일·종료일과 결과 시각은 한국 시간(KST)이다. 프론트는 해당 날짜의 시작과 끝을 UTC Instant로 변환해 `from`·`to`로 보내며 양쪽 경계를 포함한다. 누락·유효하지 않은 날짜·역전 범위는 조회 전에 거부한다.
- 응답의 offset 없는 `startedAt`·`endedAt`·이벤트 시각은 기존 UTC 계약으로 해석한다.
- 실제 이력의 거리·커버리지는 아직 집계하지 않으므로 `distanceMeters`, `coveragePercent`는 `null`을 반환한다. 화면은 이를 `미집계`로 표시하며 실제 숫자 `0`과 구분한다. 아래 숫자는 집계된 데이터의 형식 예시다.
- `route.geometry`는 좌표가 두 개 이상이면 `LineString`, 한 개이면 `Point`와 `[경도, 위도]`다. 저장된 텔레메트리가 없으면 빈 목록을 반환한다. 단일 좌표를 복제해 가짜 경로를 만들지 않는다.
- 개발 Mock은 `VITE_ENABLE_MOCK_HISTORY=true`일 때만 사용한다. 화면은 실제 로봇 store를 사용하고 실제·샘플 결과, 조회 중·실패·빈 결과를 구분한다. 새 검색·필터 변경·세션 변경 후 늦은 응답은 현재 결과에 반영하지 않는다.

Response `200`:

```json
[
  {
    "id": "history-001",
    "robotId": "<ROBOT_ID>",
    "startedAt": "2026-05-30T00:00:00.000Z",
    "endedAt": "2026-05-30T00:30:00.000Z",
    "route": {
      "type": "Feature",
      "geometry": {
        "type": "LineString",
        "coordinates": [
          [127.0001, 37.5001],
          [127.0002, 37.5002]
        ]
      },
      "properties": {
        "srid": 4326
      }
    },
    "events": [
      {
        "id": "event-001",
        "robotId": "<ROBOT_ID>",
        "occurredAt": "2026-05-30T00:10:00.000Z",
        "severity": "warning",
        "type": "obstacle-detected",
        "message": "Obstacle detected.",
        "location": {
          "type": "Feature",
          "geometry": {
            "type": "Point",
            "coordinates": [127.0002, 37.5002]
          },
          "properties": {
            "srid": 4326
          }
        }
      }
    ],
    "distanceMeters": 124.5,
    "coveragePercent": 87
  }
]
```

### 3.5 로그 및 스냅샷

#### `GET /api/logs?robotId=&from=&to=&severity=&text=`

Permission: `logs:read`

`severity`: `all | info | warning | critical`

- `robotId` 생략 시 전체 로봇을 조회한다. 날짜·심각도·검색어 조건은 로봇 선택과 독립적으로 함께 적용한다.
- `from`, `to`는 ISO-8601 UTC 시각이며 경계를 포함한다. `from`만 있으면 해당 시각 이후, `to`만 있으면 해당 시각 이전, 둘 다 없으면 날짜 제한 없이 조회한다.
- `from > to`는 `400 INVALID_REQUEST`로 처리한다. 날짜 조건은 DB 조회에 적용한다.
- `text`는 앞뒤 공백을 제거하고 message, eventType, source에서 대소문자 구분 없이 부분 문자열을 검색한다.
- 웹 날짜 선택은 시작일 `00:00:00.000Z`부터 종료일 `23:59:59.999Z`까지로 변환하며, 비운 날짜는 전송하지 않는다. 한국 시간 날짜로의 변환은 적용하지 않는다.

Response `200`:

```json
[
  {
    "id": "log-001",
    "robotId": "<ROBOT_ID>",
    "severity": "critical",
    "eventType": "estop",
    "message": "Emergency stop command acknowledged.",
    "occurredAt": "2026-05-30T00:10:00.000Z",
    "source": "server",
    "snapshot": {
      "id": "snapshot-001",
      "capturedAt": "2026-05-30T00:10:00.000Z",
      "contentType": "image/jpeg",
      "url": "/api/logs/snapshots/snapshot-001"
    },
    "metadata": {
      "commandId": "cmd-001"
    }
  }
]
```

`eventType`: `obstacle-detected | communication-lost | estop | sensor-fault | controller-error | job-event | manual-snapshot`

#### `POST /api/robots/{robotId}/snapshots`

Permission: `telemetry:read`

Content-Type: `multipart/form-data`

- `file`: 5MB 이하 JPEG
- `captureType`: 현재 `manual`만 허용
- `capturedAt`: ISO 8601 UTC 시각

Response `200`:

```json
{
  "snapshotId": "snapshot-001",
  "robotId": "<ROBOT_ID>",
  "captureType": "manual",
  "capturedAt": "2026-06-15T12:29:58.000Z",
  "contentType": "image/jpeg",
  "fileSize": 184320,
  "url": "/api/logs/snapshots/snapshot-001"
}
```

수동 저장 성공 시 `manual-snapshot`, `dashboard`, `info` 이벤트를 생성하고 저장한 스냅샷을 연결한다.

#### `GET /api/logs/snapshots/{snapshotId}`

Permission: `logs:read`

Response:

- `200 image/jpeg`
- `404` if missing
- 응답은 `Cache-Control: no-store`를 사용한다.

### 3.6 제어(Control)

All control endpoints must re-check RBAC and robot/control state server-side. Frontend checks are UI safety only.

Shared response:

```json
{
  "accepted": true,
  "robotId": "<ROBOT_ID>",
  "commandId": "cmd-20260530-0001",
  "commandType": "manual-command",
  "requestedAt": "2026-05-30T01:00:00.000Z",
  "acceptedAt": "2026-05-30T01:00:00.050Z",
  "lockState": "held",
  "controlOwner": "admin",
  "mode": "manual",
  "emergency": false,
  "lockVersion": 7
}
```

2026-09-15 제어권 보완: 제어 응답에 현재 `lockVersion`을 포함한다. manual·stop·mode·attachment·release 요청은 현재 제어권 버전과 일치해야 하며, 불일치는 HTTP 409 `CONTROL_VERSION_CONFLICT`로 거부한다. 같은 로봇의 소유권·버전 확인과 일반 명령 발행 호출은 하나의 모니터 안에서 수행한다. 강제 회수가 먼저 완료된 이전 명령은 발행하지 않는다. 이미 허용·발행된 명령의 소급 취소와 장비 실행 완료 보장은 포함하지 않으며 MQTT·STM32 계약은 변경하지 않는다. 새 응답 버전을 저장하는 웹과 버전을 검사하는 백엔드는 함께 배포해야 한다.

Shared rejection response should use the common error envelope. Important codes:

- `MISSING_CONTROL_PERMISSION`
- `MISSING_TAKEOVER_PERMISSION`
- `CONTROL_VERSION_CONFLICT`
- `CONTROL_LOCK_NOT_HELD`
- `CONTROL_OWNED_BY_OTHER_USER`
- `ROBOT_IN_EMERGENCY`
- `ROBOT_NOT_IN_EMERGENCY`
- `TRANSPORT_NOT_READY`
- `ROBOT_DISCONNECTED`
- `COMMAND_REJECTED_BY_EDGE`

#### `POST /api/control/{robotId}/claim`

Permission: `control:write`

Request:

```json
{
  "idempotencyKey": "uuid",
  "requestedMode": "manual"
}
```

Response: shared control response with `commandType: "claim-control"`.

#### `POST /api/control/{robotId}/release`

Permission: `control:write`

Only current owner can release unless backend allows admin override.

Request:

```json
{
  "idempotencyKey": "uuid",
  "lockVersion": 7
}
```

#### `POST /api/control/{robotId}/takeover`

Permission: `control:takeover`

Request:

```json
{
  "idempotencyKey": "uuid",
  "reason": "supervisor takeover"
}
```

#### `POST /api/control/{robotId}/mode`

Permission: `control:write`, current lock owner.

Request:

```json
{
  "action": "change-mode",
  "robotId": "<ROBOT_ID>",
  "mode": "autonomous",
  "idempotencyKey": "uuid",
  "lockVersion": 7
}
```

`mode`: `idle | manual | autonomous | emergency | home`

Frontend UI sends `autonomous` for AUTO and work start, `idle` for work stop, `manual` for MANUAL, and `home` for HOME.

#### `POST /api/control/{robotId}/manual`

Permission: `control:write`, current lock owner.

Request:

```json
{
  "action": "manual",
  "robotId": "<ROBOT_ID>",
  "direction": "forward",
  "speed": 0.6,
  "idempotencyKey": "uuid",
  "lockVersion": 7,
  "clientSentAt": "2026-05-30T01:00:00.000Z"
}
```

`direction`: `forward | reverse | left | right | rotate-left | rotate-right | stop`

Safety requirements:

- Do not queue stale manual commands.
- Joystick/manual commands should be best-effort/latest-wins.
- Backend-to-edge MQTT policy should map manual control to QoS 0 or equivalent latest-only handling, as SRS requires avoiding accumulated joystick commands.
- End-to-end target for manual control is 200ms.

#### `POST /api/control/{robotId}/stop`

Permission: `control:write`, current lock owner.

Request:

```json
{
  "action": "stop",
  "robotId": "<ROBOT_ID>",
  "direction": "stop",
  "speed": 0,
  "idempotencyKey": "uuid",
  "lockVersion": 7,
  "reason": "deadman-timeout"
}
```

This endpoint must be lightweight enough for deadman/page lifecycle stop attempts. Backend should also implement server/edge fail-safe because browser `beforeunload` completion is not guaranteed.

#### `POST /api/control/{robotId}/estop`

Permission: `control:write`.

E-Stop does not require current control ownership. It has highest priority over all normal commands.

Request:

```json
{
  "idempotencyKey": "uuid",
  "reason": "operator emergency stop"
}
```

Safety requirements:

- E-Stop must interrupt drive and mower attachment outputs.
- E-Stop command should map to QoS 1 or stronger delivery semantics toward edge/MQTT.
- Normal commands must be rejected while emergency is active.

#### `POST /api/control/{robotId}/reset-after-emergency`

Permission: `control:write`.

Request:

```json
{
  "idempotencyKey": "uuid",
  "reason": "operator verified safe state"
}
```

Safety requirements:

- Robot must currently be in emergency state.
- Reset returns robot to `idle`.
- Previous drive or mower commands must not auto-resume.
- Explicit new operator command is required after reset.

#### `POST /api/control/{robotId}/attachment`

Permission: `control:write`, current lock owner.

Request:

```json
{
  "action": "mower-attachment",
  "robotId": "<ROBOT_ID>",
  "attachmentAction": "blade-start",
  "idempotencyKey": "uuid",
  "lockVersion": 7
}
```

`attachmentAction`: `blade-start | blade-stop | raise | lower`

### 3.7 WebRTC 영상 시그널링

백엔드는 MediaMTX와 SDP를 중계하지 않는다. 인증된 사용자에게 로봇별 WHEP URL을 발급하고 논리적인 세션 상태만 관리한다. 브라우저는 발급받은 WHEP URL에 직접 SDP offer를 전송한다.

브라우저의 시그널링 요청은 10초, WHEP 연결 준비 전체(SDP 생성·ICE 수집·HTTP 응답 및 본문·실제 PeerConnection 연결)는 별도로 10초를 제한한다. 연결 중 취소할 수 있으며, 취소·실패·재연결 시 이전 시도의 응답과 이벤트는 새 연결 상태에 반영하지 않는다. 로컬 트랙·PeerConnection·영상 요소를 먼저 정리하고 WHEP DELETE와 백엔드 stop은 각각 10초 제한으로 별도 시도한다. 응답이 없거나 세션 ID/Location을 받지 못한 경우 원격 삭제 완료는 보장하지 않는다. 늦게 확인한 이전 세션은 삭제를 시도하되 새 로그인 세션의 권한으로 이전 백엔드 세션을 정리하지 않는다.

SDP 교환이나 ontrack만으로 연결 성공·프레임 수신을 확정하지 않는다. 연결 표시는 실제 PeerConnection 상태를 따르고, 프레임 표시는 영상 요소의 프레임 콜백을 기준으로 별도 관리한다. 프레임 콜백을 지원하지 않는 브라우저는 재생 시간 진행과 readyState를 사용한다. 1초 주기로 검사해 3초 이상 새 프레임이 없으면 수신 중단을 표시하고 새 프레임에서 복구한다. 이 값은 영상 표시 관측이며 네트워크 지연·FPS 측정값은 아니다. 샘플 세션에는 실제 프레임이 있다고 표시하지 않는다.

#### `POST /api/video/{robotId}/offer`

Permission: `telemetry:read` under the current frontend RBAC model.

Request:

```json
{
  "robotId": "<ROBOT_ID>",
  "width": 640,
  "height": 480,
  "fps": 15,
  "maxBitrateKbps": 500
}
```

Response `200`:

```json
{
  "sessionId": "video-session-001",
  "robotId": "<ROBOT_ID>",
  "whepUrl": "http://100.92.7.56:8889/mowers/<ROBOT_ID>/whep",
  "state": "connecting",
  "createdAt": "2026-06-13T08:00:00Z"
}
```

#### `POST /api/video/{robotId}/stop`

Permission: `telemetry:read`

Request:

```json
{
  "robotId": "<ROBOT_ID>",
  "sessionId": "video-session-001"
}
```

Response:

- `204 No Content`, or
- `200 {"stopped": true, "sessionId": "video-session-001"}`

#### `POST /api/video/{robotId}/reconnect`

Permission: `telemetry:read`

Request:

```json
{
  "robotId": "<ROBOT_ID>",
  "sessionId": "video-session-001"
}
```

Response:

- 기존 세션을 중지하고 새 `sessionId`와 동일한 로봇의 `whepUrl`을 반환한다.
- 프론트는 기존 로컬 연결을 즉시 닫고 WHEP resource의 `DELETE`를 별도로 시도하며, 삭제 응답을 기다리지 않고 새 WHEP 연결을 진행한다.

Open backend decisions:

- Snapshot capture owner: frontend frame capture, backend video frame capture, or robot-side JPEG capture.
- 인터넷 공개 시 TLS, TURN과 MediaMTX 인증을 적용할 방식.

## 4. STOMP Topic

Endpoint: `wss://{host}/ws`

Authentication: `CONNECT` header `Authorization: Bearer <accessToken>` unless backend chooses secure cookie session.

Frontend currently subscribes per selected robot. Backend should allow unsubscribe/re-subscribe without duplicate stream side effects.

클라이언트 입력 권한은 `StompJwtAuthenticationInterceptor`에서 브로커 진입 전에 검사한다. `CONNECT`의 기존 JWT 인증을 유지하며, 인증된 사용자에게 `telemetry:read` 권한이 있을 때만 아래 4.1~4.6의 로봇별 토픽 6개를 `SUBSCRIBE`하도록 허용한다. 로봇 ID는 비어 있지 않은 단일 경로 구간이어야 하며 와일드카드·경로 패턴 구독과 그 밖의 목적지는 거부한다. 제어 상태 토픽을 조회하는 데 `control:write`는 요구하지 않는다.

현재 클라이언트 발행 계약은 없으므로 `/topic/**`, `/app/**`를 포함한 모든 클라이언트 `SEND`를 거부한다. 서버의 토픽 발행, 구독 해제, 연결 종료와 heartbeat는 유지한다. 이 정책은 HTTP 로그인 방식이나 MQTT 브로커 인증을 변경하지 않는다.

DB 계정 조회 실패 시 사용자 권한 유예 없이 해당 소켓의 데이터 전달을 차단한다. 계정 조회·트랜잭션 장애는 1011로 연결을 종료해 재접속 시 현재 권한을 다시 검사한다. 실제 계정 무효·권한 만료는 1008로 종료해 기존 브라우저 세션 정리 절차를 따른다.

### 4.1 `/topic/robots/{robotId}/telemetry`

SRS 기준 약 1Hz로 전송한다. 서버 마지막 수신 후 3초 이상이면 `delayed`로 판정한다. 서버는 250ms 주기로 상태 전이를 검사하고, 브라우저도 추가 메시지 없이 경과 시간을 갱신한다.

2026-10-21부터 `latitude`, `longitude`, `batteryLevel`, `mode`, `workState`, `speedMps`, `signalStrength`는 각각 `null`을 허용한다. 서버는 측정 필드를 모두 포함해 보내며 `null`은 해당 시점의 미수신·미측정을 뜻한다. 위치는 두 좌표가 함께 있어야 하며 한쪽이 없으면 둘 다 `null`이다. 실제 `0%`·`0 m/s`와 구분하고, 이전 값을 자동으로 이어 붙이지 않는다. 기존의 모든 값이 있는 메시지도 유지한다.

부분 수신 메시지도 서버 수신 시각과 통신 감시에 반영한다. 수신 상태의 `normal`은 메시지가 최근에 도착했다는 뜻이며 모든 센서가 정상이라는 뜻은 아니다. 웹은 값이 없는 지표에 `미수신`을 표시하고, 모드가 `null`이면 기존 제어 모드·긴급 정지 상태를 변경하지 않는다. GPS가 없는 기록은 지도 위치나 작업 이력 경로의 임의 좌표로 바꾸지 않는다.

Payload:

```json
{
  "robotId": "<ROBOT_ID>",
  "latitude": 37.5001,
  "longitude": 127.0001,
  "batteryLevel": 82,
  "mode": "manual",
  "workState": "mowing",
  "speedMps": 0.4,
  "signalStrength": 92,
  "lastReceivedAt": "2026-05-30T01:00:00.000Z",
  "edgeSampledAt": "2026-05-30T00:59:59.900Z",
  "serverTimestamp": "2026-05-30T01:00:00.010Z",
  "errorState": null
}
```

`mode`: `manual | autonomous | emergency | idle`

`workState`: `idle | mowing | paused | error`

`errorObserved`는 전체 클라이언트가 이번 메시지에 오류 관측 실행 식별자를 제공했는지 나타낸다. 이전 서버의 필드 생략도 허용한다. 웹은 `emergency-stop-active`를 ‘비상 정지 활성화’로 표시하며 미지 코드는 ‘알 수 없는 오류’와 펼쳐 볼 수 있는 원문으로 표시한다. 상태 전용 메시지의 빈 오류값은 해제 근거가 없다.

`lastReceivedAt`은 서버의 MQTT 텔레메트리 처리 진입 시각이며 DB 기록에도 같은 값을 사용한다. `edgeSampledAt`은 MQTT `receivedAt`을 보존한 Edge 샘플 생성 시각이다. `serverTimestamp`는 서버 응답 생성 시각이며 브라우저는 서버 경과 시간과 브라우저 경과 시간을 합산한다. Edge 시각은 지연 판정에 사용하지 않는다.

### 4.2 `/topic/robots/{robotId}/status`

Payload:

```json
{
  "robotId": "<ROBOT_ID>",
  "connectionState": "online",
  "mqttState": "connected",
  "wssState": "connected",
  "edgeState": "connected",
  "lastSeenAt": "2026-05-30T01:00:00.000Z",
  "stale": false,
  "telemetryReception": {
    "state": "normal",
    "lastReceivedAt": "2026-05-30T01:00:00.000Z",
    "edgeSampledAt": "2026-05-30T00:59:59.900Z",
    "checkedAt": "2026-05-30T01:00:00.010Z",
    "recording": { "state": "available", "possibleGap": false }
  }
}
```

`connectionState`: `online | degraded | offline`

`telemetryReception`은 로봇 목록·상세 조회 응답에도 포함한다. `state`는 `never-seen | normal | delayed`이며 서버 프로세스 시작 후 수신 이력이 없으면 `never-seen`, 두 수신 시각은 null이다. `checkedAt`은 서버 판정 시각이다. 수신 상태는 현재 서버 메모리에 보관하며 재시작 후 첫 수신으로 다시 초기화한다.

Edge status의 `lastSeenAt`과 텔레메트리 마지막 서버 수신은 별개다. status heartbeat는 텔레메트리 수신 시각을 갱신하지 않는다. 지연·복구 전이만 각각 `telemetry-delayed`·`telemetry-recovered` 이벤트로 한 번 기록하고 발행한다. 같은 Edge 상태는 시각이 달라도 DB `status-update`를 중복 기록하지 않는다.

`recording`은 서버 전체의 기록 상태다. `unknown`은 기록 확인 전, `available`은 PostgreSQL 기록 가능, `buffered`는 재저장 대기 또는 저장 지연이다. 특정 샘플의 DB 저장 확인은 이력 조회로 한다. `possibleGap`은 로컬 보관 한도 초과 등으로 누락 가능성을 확인한 경우 복구 후에도 유지한다. WSS가 끊기면 화면은 현재 DB 상태를 확인 불가로 표시한다.

오류 관측 전이는 기존 이벤트 구독과 로그 API에서 `source=jetson-telemetry`, `eventType=emergency-stop-active | emergency-stop-recovered`로 조회한다. 발생은 `critical`, 해제 관측은 `info`이며 `occurredAt`은 해당 샘플의 서버 수신 시각이다. 장치가 보낸 사건 시각과 서버가 뒤늦게 재저장한 시각을 구분한다.

### 4.3 `/topic/robots/{robotId}/events`

Payload:

```json
{
  "id": "event-001",
  "robotId": "<ROBOT_ID>",
  "severity": "warning",
  "eventType": "obstacle-detected",
  "message": "Obstacle detected.",
  "occurredAt": "2026-05-30T01:00:00.000Z",
  "source": "edge",
  "location": {
    "type": "Feature",
    "geometry": {
      "type": "Point",
      "coordinates": [127.0002, 37.5002]
    },
    "properties": {
      "srid": 4326
    }
  },
  "snapshot": {
    "id": "snapshot-001",
    "capturedAt": "2026-05-30T01:00:00.000Z",
    "contentType": "image/jpeg",
    "url": "/api/logs/snapshots/snapshot-001"
  }
}
```

최근 경고 및 이벤트 패널은 기존 `GET /api/logs`의 선택 로봇 초기 목록에 이 topic의 이벤트를 합친다. 같은 `id`는 한 번만 표시하며 `occurredAt` 내림차순 최신 3건을 유지한다. `eventType`과 `source`는 서버가 제공하는 문자열이므로 `telemetry-delayed`·`telemetry-recovered`와 `telemetry-monitor`도 허용한다.

파서는 필수 필드·심각도·시각과 topic/payload 로봇 ID 일치를 확인한다. 로봇·세션 변경 후 도착한 이전 요청은 성공·실패 모두 현재 패널에 반영하지 않는다. 샘플 로그 모드에는 실제 STOMP 이벤트를 섞지 않는다. 기존 로그 API의 offset 없는 UTC LocalDateTime은 최근 목록에서만 UTC로 해석해 STOMP 시각과 함께 정렬한다. API 경로·조회 조건·응답 구조는 변경하지 않는다.

### 4.4 `/topic/robots/{robotId}/control-lock`

Payload:

```json
{
  "robotId": "<ROBOT_ID>",
  "lockState": "held",
  "controlOwner": "admin",
  "controlOwnerName": "ADMIN USER",
  "mode": "manual",
  "emergency": false,
  "lockVersion": 7,
  "expiresAt": "2026-05-30T01:05:00.000Z",
  "reason": "claim-control",
  "updatedAt": "2026-05-30T01:00:00.000Z"
}
```

`lockState`: `none | requesting | held | held-by-other | expired | revoked`

Server should publish this topic after claim, release, takeover, expiry, revocation, E-Stop, and reset-after-emergency.

### 4.5 `/topic/robots/{robotId}/control-events`

This topic is not currently in the frontend skeleton but is recommended for command ack/error separation.

Payload:

```json
{
  "robotId": "<ROBOT_ID>",
  "commandId": "cmd-20260530-0001",
  "commandType": "manual-command",
  "status": "accepted",
  "reason": null,
  "requestedBy": "admin",
  "serverTimestamp": "2026-05-30T01:00:00.050Z",
  "edgeAckAt": "2026-05-30T01:00:00.120Z"
}
```

`status`: `accepted | rejected | sent-to-edge | edge-ack | edge-timeout | failed`

### 4.6 `/topic/robots/{robotId}/video-status`

Payload:

```json
{
  "robotId": "<ROBOT_ID>",
  "sessionId": "video-session-001",
  "state": "connected",
  "fps": 15,
  "width": 640,
  "height": 480,
  "bitrateKbps": 480,
  "codec": "H264",
  "error": null,
  "updatedAt": "2026-05-30T01:00:00.000Z"
}
```

`state`: `idle | connecting | connected | reconnecting | disconnected | failed`

## 5. 백엔드 안전 책임

- 프론트엔드 RBAC와 상태 사전 점검은 UX 보조 수단일 뿐이다. 백엔드는 모든 제어 권한과 상태 전이를 반드시 강제해야 한다.
- 긴급 정지(E-Stop)는 일반 제어, 작업, 예초 장치, 모드 명령보다 항상 우선한다.
- 긴급 상태 초기화는 이전 명령을 재개하면 안 된다.
- 수동 조이스틱 명령은 queue에 쌓지 않는다.
- 정지 명령은 저지연 경로로 수락하고 server/edge fail-safe로 보강한다.
- 브라우저 lifecycle 때문에 정지 전달이 실패할 수 있으므로, server/edge는 세션 손실, lock 만료, 텔레메트리(Telemetry) 공백, 제어 heartbeat 손실 시에도 정지해야 한다.
- SRS의 Jetson/STM32 fail-safe는 여전히 필수다. 상위 제어 통신이 정의된 임계값을 넘겨 중단되면 STM32는 PWM을 정지해야 한다.

## 6. 미결정 사항

- Whether to add explicit `video:read` permission.
- Whether work-zone write should use `control:write` or a separate `work-zone:write`.
- Whether no work zone is represented as `200 null` or `404`.
- Whether WebRTC trickle ICE is required.
- Whether STOMP command ack uses a new `/control-events` topic or is folded into `/control-lock` and `/events`.
- Exact MQTT topic/QoS mapping between Spring Boot and Jetson.
- Exact command idempotency and sequence policy.

### 작업 8 ACK 추적과 웹 표시 보완 (2026-09-15)

- MQTT topic·QoS·payload·장비 ACK status 계약은 변경하지 않는다. 발행 전 PREPARED 등록을 커밋하고 발행 예외는 FAILED / publish-failed로 표현한다. MQTT 클라이언트의 연결·발행 완료 대기는 각각 최대 5초이며, 시간 초과가 실제 장비 미수신을 증명하지는 않는다.
- STOMP control-events의 `edge-ack`는 장비 수신 확인만 뜻한다. 기존에 구분하지 않던 `executing`, `completed`를 웹으로 전달하며 실제 해당 ACK가 수신된 경우에만 사용한다. 웹과 백엔드는 함께 배포한다. `accepted` ACK를 `completed`로 만들지 않는다.
- 저장된 명령과 ACK robotId 불일치, 알 수 없는 status, 중복·역순 전이를 무시한다. COMPLETED·FAILED·TIMED_OUT은 종결 상태이며 늦은 ACK로 재개하지 않는다.
- SENT만 5초 수신 ACK timeout 대상이다. ACKED·EXECUTING의 완료 기한은 새로 정의하지 않는다. 물리 완료 응답·명령 취소·재전송 계약은 팀원 협의 항목이다.

## 7. 계정·권한 설정 — 2026-10-05

사용자는 계정·권한 서버 설정의 설계를 먼저 선택한 뒤 구현을 요청했고, 신규 ID 최대 20자·새 비밀번호 최소 10자를 확정했다. 아래는 현재 구현된 계약이다. 기존 네 역할과 제어·MQTT 메시지 계약을 유지하며 인증에는 계정 상태와 세션 폐기를 적용한다. 작업 순서와 완료 기준은 [개발 로드맵](learning/12-development-roadmap.md)의 계정 설정 절에서 관리한다. 수행한 검증과 하드웨어 검증의 경계는 [개발 로그](development-log.md)를 따른다.

### 7.1 구현과 기존 계정 호환성

- `SettingsPage.tsx`에 내 계정·계정 관리·감사 조회·연결 상태를 구현했다. `GET /api/auth/me`를 재사용하고 `mustChangePassword`를 추가했다.
- V9는 `Admin`에 활성 여부·변경 버전·세션 버전·비밀번호 변경 필요 여부·수정 시각을 추가한다. 기존 ID·해시·역할·생성 시각은 보존하며 기존 계정은 활성·세션 버전 0·강제 변경 없음으로 시작한다. DB의 ID 50자 한도는 기존 계정을 위해 유지한다.
- 역할은 `read-only`, `operator`, `supervisor`, `admin` 네 가지다. 역할별 개별 권한 편집은 범위 밖이다.
- 모든 역할에 `settings:read`를 부여하도록 프론트를 서버와 맞췄다. 별도의 `accounts:read`, `accounts:write`는 admin만 가진다.
- JWT 인증, STOMP 연결·구독·송신은 최신 DB 상태를 확인한다. 변경 후 열린 WebSocket 종료와 기존 JWT 거부를 실제 PC 서버에서 확인했다. 다중 서버 운영 및 하드웨어 검증 완료를 의미하지 않는다.

### 7.2 화면과 관리 범위

설정 화면은 내 계정, 계정 관리, 계정 변경 기록, 연결 상태로 구성한다. 내 계정에는 ID·역할·권한·로그아웃·본인 비밀번호 변경을 표시한다. 연결 상태는 계정 API 조회 결과, STOMP 상태, 지도 설정 여부를 보여준다. 영상 연결은 기존 영상 패널에서 확인한다. 토큰, Client Secret, MQTT 비밀번호를 노출하지 않는다. 연결 주소와 TLS·데드맨·제어 정책을 일반 운용자 화면에서 변경하지 않는다.

계정 관리에는 ID 검색과 페이지 목록, 계정 생성, 역할 변경, 활성·비활성 전환, 비밀번호 재설정을 제공한다. 권한·상태 저장 전 대상 ID, 변경 전후 값, 기존 세션 종료 영향을 표시하고 확인을 받는다. 목록과 변경 폼은 같은 페이지에 있으며 실패 시 입력을 유지한다. 모바일에서는 각 행의 ID·역할·상태·동작 순서와 표 내부 스크롤을 유지한다. 성공 문구는 서버 응답 후에만 표시한다. 샘플 인증에서는 관리 API와 비밀번호 변경을 호출하지 않는다.

모든 인증 사용자는 자기 정보만 읽고 본인 비밀번호를 변경할 수 있다. 다른 계정 목록·감사 조회와 변경은 admin만 허용한다. `settings:read`로 계정 관리 권한을 얻지 못한다. supervisor의 제어권 강제 회수 권한도 별개다. 서버는 매 요청의 계정 상태와 권한을 검사하며 프론트의 버튼 숨김에만 의존하지 않는다. 기존 역할의 장비 제어 권한은 유지한다.

계정 물리 삭제, 사용자 정의 역할, 사용자별 임의 권한, 이메일 초대·복구, 조직별 장비 접근 정책은 별도 범위다. 비활성화를 사용해 과거 제어·감사 기록의 행위자 참조를 보존한다.

### 7.3 REST 계약

기존 `{success, data, error, timestamp}` 응답과 Bearer 인증 형식을 유지한다. 모든 시간은 UTC ISO-8601이며 비밀번호 해시와 토큰 원문을 계정 조회 응답에 포함하지 않는다.

| 메서드·경로 | 권한 | 요청·응답 요약 |
|---|---|---|
| `GET /api/auth/me` | 인증 사용자 본인 | ID, 역할, 실제 권한, 비밀번호 변경 필요 여부 |
| `GET /api/accounts?search=&page=0&size=20` | `accounts:read` | ID 검색, 기본 20·최대 100건, 안정적인 ID 정렬, 총 건수 포함 |
| `GET /api/accounts/{adminId}` | `accounts:read` | 충돌 이후 대상의 최신 정보·version을 정확한 ID로 재조회 |
| `POST /api/accounts` | `accounts:write` | `{adminId, role, temporaryPassword}` → 생성 계정의 ID·역할·활성 상태·version·생성 시각 |
| `PATCH /api/accounts/{adminId}` | `accounts:write` | `{role, enabled, expectedVersion}` → 변경된 계정 정보 |
| `POST /api/accounts/{adminId}/password-reset` | `accounts:write` 및 현재 관리자 비밀번호 재확인 | `{temporaryPassword, currentPassword, expectedVersion}` → 변경 계정의 새 version·mustChangePassword=true |
| `PUT /api/auth/password` | 인증 사용자 본인 | `{currentPassword, newPassword}` → 기존 세션 폐기 후 재로그인 |
| `GET /api/accounts/audit?page=0&size=20` | `accounts:read` | 행위자·대상 ID, 작업, 역할·상태 변경 전후, UTC 시각 |

신규 ID는 영문·숫자·점·밑줄·하이픈으로 1~20자이며 공백을 허용하지 않는다. 생성 후 ID는 바꿀 수 없다. 기존 20자 초과 ID는 로그인·검색·관리할 수 있도록 DB 50자 한도와 조회 경로를 유지한다. 역할은 기존 네 값만 허용하고 임의 권한 배열은 받지 않는다.

새 비밀번호와 임시 비밀번호는 Unicode 문자 수 기준 최소 10자, UTF-8 최대 72바이트다. 공백만으로 구성된 값은 거부하고 숫자·대소문자·특수문자 혼합을 강제하지 않는다. 기존 비밀번호를 자동 변경하지 않는다. BCrypt 입력 제한을 초과한 값을 묵시적으로 자르지 않으며 원문은 요청 처리 중에만 사용한다. 초기·재설정 비밀번호는 응답·로그·감사에 재출력하지 않는다.

목록은 `{items,page,size,totalElements,totalPages}`이고 page는 0 이상, size는 1~100이다. ID 검색은 최대 50자이며 대소문자를 구분하지 않는 부분 검색이다. 계정 응답에는 `{adminId,role,enabled,version,mustChangePassword,createdAt,updatedAt}`만 포함하고 세션 버전·해시는 노출하지 않는다. 본인 비밀번호 변경 성공은 `{requiresLogin:true}`를 반환한다.

### 7.4 동시 변경과 세션 처리

- V9는 계정 상태, `account_management_guard` 잠금 행, `account_audit`를 추가한다. 기존 계정의 강제 비밀번호 변경 전환은 적용하지 않는다.
- 계정 변경은 `expectedVersion`을 비교해 충돌을 409로 반환한다. 프론트는 편집 내용을 보존하고 최신 정보 재조회를 안내한다.
- 모든 계정 쓰기는 트랜잭션 시작 시 `account_management_guard.id=1`을 `FOR UPDATE`로 잠근 뒤 행위자 상태를 새로 읽는다. 마지막 활성 admin의 비활성화·권한 하향을 거부한다. 독립 서비스 인스턴스의 실제 PostgreSQL 동시 변경 테스트에서 활성 admin이 한 명 남는 것을 확인했다.
- 자기 계정 비활성화·역할 하향을 거부한다. 대상이 유효한 제어권을 보유하면 권한·상태 변경·비밀번호 재설정과 본인 비밀번호 변경을 409로 거부한다. 제어권 반납을 먼저 수행하며 계정 설정은 예초기 명령이나 강제 정지를 자동 발행하지 않는다. 단일 서버에서 계정 쓰기와 제어권 취득·인수를 같은 `AccountSessionCoordinator`로 조정하고 취득 직전 현재 계정 권한을 재검사한다. 현재 제어권은 메모리 저장소이므로 여러 서버의 제어권 동기화는 별도 구현·검증이 필요하다.
- JWT에 `sessionVersion`을 담고 REST 인증 시 DB의 활성 여부·현재 세션 버전을 검사한다. 역할·활성 상태 또는 비밀번호 변경·재설정 시 세션 버전을 증가시킨다. 이전 토큰은 401로 거부한다. 변경 없는 PATCH는 버전·감사·세션을 유지한다. **업데이트 배포 시 sessionVersion이 없는 기존 JWT는 일괄 재로그인이 필요하다.**
- STOMP CONNECT·SUBSCRIBE·서버 송신에도 같은 검증을 적용한다. 계정·감사 커밋 후 대상의 열린 연결을 1008로 종료하며 프론트는 자동 재연결을 중단한다. 다른 서버에서의 변경과 토큰 만료도 1초 주기 검사와 송신 검사로 감지한다. 이미 연결된 세션을 남겨두고 새 로그인만 차단하는 구현은 완료로 인정하지 않는다.
- 초기·재설정 비밀번호 로그인은 일반 관제 API와 STOMP를 이용할 수 없는 제한된 변경 절차로 연결한다. 비밀번호 변경 후 새로 로그인해야 한다.
- 프론트는 401과 세션 폐기 시 인증·장비·조회 캐시를 기존 `clearSession()` 흐름으로 비우고 로그인 화면으로 이동한다. 기존 세션에서 늦게 도착한 응답으로 데이터를 복원하지 않는다.

### 7.5 오류·감사 정책

401은 미인증·종료된 세션, 403은 권한 없음 또는 임시 비밀번호의 관제 접근, 404 `ACCOUNT_NOT_FOUND`는 없는 계정이다. 409는 `ACCOUNT_DUPLICATE`, `ACCOUNT_VERSION_CONFLICT`, `ACCOUNT_LAST_ADMIN`, `ACCOUNT_SELF_CHANGE`, `ACCOUNT_CONTROL_HELD`로 구분한다. 400은 잘못된 입력·역할, `PASSWORD_POLICY`, 현재 비밀번호 불일치 `PASSWORD_CURRENT_INVALID`이며 마지막 오류는 현재 로그인과 폼 입력을 유지한다.

계정 변경 감사는 로봇 이벤트와 별도 테이블에 기록한다. 변경 성공과 감사 기록은 같은 트랜잭션으로 저장하고 행위자·대상·작업·역할 및 상태 변경 전후를 포함한다. 비밀번호·해시·JWT는 남기지 않는다. 감사 저장 실패 시 계정 변경을 롤백하고 열린 세션도 종료하지 않는다. 조회는 admin만 허용하며 UTC 시각 내림차순·동률 ID 순으로 페이지화한다. 최초 관리자는 기존 수동 등록 절차를 유지하며 공개 가입·자동 기본 관리자 생성을 추가하지 않았다. 감사 기록은 자동 삭제하지 않고 보존 기간 확정·삭제 기능은 운영 후속 범위로 남긴다.

설계 참고: [OWASP 권한 검사 지침](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html), [세션 관리 지침](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html). 이 자료는 서버 권한 검사·세션 종료 원칙의 근거이며 프로젝트의 구현 완료 증거가 아니다.


### 확인한 예정 경로의 보관·조회

- `POST /api/robots/{robotId}/work-zone/cpp-preview/plans`: 기존 생성 요청 `{expectedVersion, cellSizeM}`을 받아 한 번 계산한 결과와 구역을 DB에 보관한다. `data`는 `{planId, sha256, preview}`이며 `preview`는 기존 CPP 응답이다. 웹은 이 응답의 `preview`를 표시하고 경로 ID를 보유한다. 기존 POST `/cpp-preview`는 보관 없는 호환 API로 유지한다.
- `GET /api/robots/{robotId}/work-zone/cpp-preview/plans/{planId}`: `{planId, sha256, payload}`를 반환한다. `payload`는 `{formatVersion:1, plannerProfile:"hd7000w-v1", workZone, preview}`의 JSON 원문 문자열이다. SHA-256은 이 문자열의 UTF-8 바이트를 대상으로 한다. 다른 로봇의 ID·존재하지 않는 경로는 404, 현재 구역 ID·버전 불일치는 409 `WORK_ZONE_CONFLICT`, 저장 원문 해시 불일치는 `CPP_OUTPUT_INVALID`다. 두 API는 기존 `robots:read` 권한과 인증을 요구한다.
- V15 `route_plan`은 구역 ID·버전·원문·해시·생성 시각을 보존하고 보관본을 수정하지 않는다. 생성 결과가 비어 있으면 웹은 준비용 ID를 활성화하지 않으며 Jetson 준비는 두 점 미만을 거부한다. 보관 기간·자동 삭제는 미구현이며 파일 준비 보고는 아래 계약을 따른다.
- GET의 최신성 확인은 조회 시점 기준이다. 수신 후의 구역 변경, 실제 실행 직전 재확인과 실행 중 교체 정책은 후속 계약이다. 경로 저장·조회나 해시 일치를 주행 승인·실제 작업 시작으로 해석하지 않는다. AUTO payload와 MQTT 계약은 이번에 바꾸지 않았다.


### 경로 파일 준비 보고

- `POST /api/robots/{robotId}/work-zone/cpp-preview/plans/{planId}/preparation`: `control:write`를 요구하며 본문은 `{sha256: "<64자리 소문자 16진수>"}`다. 서버가 경로·로봇·현재 구역 ID와 버전·원문 해시를 확인하고 두 점 미만 경로와 해시 불일치를 거부한다. V16 `route_plan_preparation`에 최초 서버 수신 시각과 인증 계정을 보존한다. 같은 경로 보고의 재전송은 최초 값을 유지한다. 클라이언트가 장비 신원·수신 시각·주행 준비 상태를 지정하지 않는다.
- `GET .../plans/{planId}/preparation`: `robots:read`를 요구하며 `{planId, sha256, reported, receivedAt}`를 반환한다. 보고가 없으면 `reported:false, receivedAt:null`이다. 오래된 구역은 GET·POST 모두 409, 다른 로봇·없는 경로는 404, 잘못된 해시는 400으로 거부한다. 이 응답은 준비 프로그램의 보고 수신 이력이며 장비 신원 인증·현재 파일 존재·연결 상태나 주행 준비 확인을 뜻하지 않는다.
- 웹은 명시적 버튼으로 조회하고 15초 제한·요청 취소·해제·구역/경로/세션 변경 후 늦은 응답 폐기와 한국 시간 표시를 적용한다. 확인 실패를 미수신이나 수신 성공으로 바꾸지 않는다. AUTO 명령이나 주행 허용 조건과 연결하지 않는다.


### 날 관측 기반 예초 추정 면적의 내부 준비

`GET /api/history/runs`에 nullable `mowingEstimate`를 추가했다. `{areaSquareMeters, coveragePercent, partial, evidence}`이며 evidence는 `rotation|power|mixed`다. 기존 `coveragePercent`의 실제 커버리지 의미를 바꾸지 않고 별도 추정 항목으로 표시한다. 작업에 고정한 경로/구역 연결 또는 유효 날 관측이 없으면 null로 유지하며 기존 작업에 최신 작업 구역을 자동 배정하지 않는다.

V17 `run_mowing_context`는 작업과 하나의 보관 경로를 연결하며 같은 작업의 경로 교체를 거부한다. `blade_observation`은 고유 신호 ID·작업·로봇·측정 시각·상태·출처를 보존한다. `MowingAreaService.bindPlan`과 `accept`는 장비 인증·운영 계약 연결 전 내부 호출용이며 공개 REST 쓰기 API나 MQTT 구독을 추가하지 않았다. 같은 ID의 동일 신호는 중복 반영하지 않고 다른 내용은 거부한다. 미래 측정과 다른 로봇의 관측도 거부한다.

날 관측은 주기적 실측 상태를 전제로 하며 측정 시각부터 3초가 되면 UNKNOWN이다. 상태 전환·만료 시각으로 GPS 선분을 나누고 구동 ON 구간만 폭 0.650m로 펼친 뒤 중복 영역을 합쳐 고정 작업 구역과 교차한 면적을 계산한다. OFF가 확인된 유효 구간은 0일 수 있지만 관측 가능한 구간이 전혀 없으면 null이다. GPS 인접 측정 간격이 3초 이상이거나 좌표가 누락되면 그 선분은 계산하지 않는다. 같은 시각의 상충하는 상태는 UNKNOWN으로 처리하며 늦은 관측도 측정 시각순으로 재평가한다. 누락·미확인 구간은 partial로 표시한다.

좌표는 지역 평면 근사이며 GPS 기준점이 날 중심으로 보정됐다는 기하 모델이다. 장착 오프셋·실제 신호·센서 지연·현장 오차·경사면의 실제 표면적·실제 절삭 여부는 미검증이다. 전원 관측을 회전 확인으로 승격하지 않는다. 추정 면적을 실제 예초 완료 영역이나 남은 영역 CPP의 입력으로 자동 사용하지 않는다. 대량 장기 이력의 계산 성능과 재계산 캐시는 별도 확인 대상이다.


### 작업 구역과 이동 가능 범위·진입 경로 (2026-11-08)

기존 GET work-zone 응답에 nullable `travelZone`을 추가한다. PUT `/api/robots/{robotId}/work-zone/travel-zone`은 기존 WorkZoneRequest `{robotId,expectedVersion,zone}` 형식으로 이동 가능 다각형을 저장하며 control:write 권한을 요구한다. 작업 구역이 먼저 있어야 하고 이동 가능 범위가 작업 구역 전체를 covers해야 한다. 기존 작업 구역 변경도 저장된 이동 가능 범위를 벗어나면 거부한다. V18 travel_polygon을 추가했으며 두 영역은 하나의 version을 공유한다. 기존 레코드에 이동 가능 범위를 자동 생성하지 않는다. 두 영역 중 어느 쪽을 수정해도 이전 보관 경로의 최신 버전 검사가 실패한다.

CPP 생성 요청의 선택적 `start:{lat,lon}`은 검토용 시작 좌표이며 실측 위치임을 보증하지 않는다. start가 있으면 저장된 travelZone 안에서 작업 경로 첫 점까지 진입 경로를 계산한다. C++가 차체 외접원·제외 고리와 정확한 시작/끝 연결을 검사하고 실패 시 직선으로 대체하지 않는다. 반환 `path`는 작업 경로, `transitPath`는 진입 경로다. origin/rows/columns는 작업 격자를 설명하며 진입 좌표도 WGS84 위경도다. 진입 경로를 담은 보관 원문은 formatVersion=2, plannerProfile=hd7000w-transit-v1을 사용한다. 기존 formatVersion=1은 진입 경로를 포함할 수 없다. Jetson 준비기는 두 경로와 각각의 경계 여유·연결점을 재검사한다.

웹은 작업 구역·이동 가능 범위를 선택해 편집하고 이동 가능 범위와 진입 경로를 주황색으로 구분한다. 두 영역 중 하나라도 편집 중이면 예정 경로 생성과 AUTO 요청을 막는다. 시작 위치는 검토용 입력이며 실제 AUTO에서는 현재 GPS·측정 시각·위치 오차를 별도로 확인해야 한다.

웹 AUTO 요청은 저장된 `workZoneId`와 `workZoneVersion`을 보낸다. 최초 경로 계산과 구역 안에서의 재계획은 Jetson이 담당하는 방향이며 운영자가 각 경로를 승인하는 절차는 요구하지 않는다. 서버는 제어권 소유자, 긴급정지 상태, 잠금 버전을 먼저 확인하고 요청 구역이 현재 저장본과 다르면 WORK_ZONE_CONFLICT로 응답한다. 구형 웹이 `planId`만 보낸 경우에는 기존 계획 조회로 현재 구역과 대조한다. MQTT 발행 성공은 감독 실행 요청 접수이며, 실제 주행 시작은 Jetson에서 별도로 판정한다.

Jetson은 같은 로봇의 전용 토큰으로 `GET /api/control/{robotId}/autonomy-authority?commandId=…&lockVersion=…`를 조회한다. 최초 브라우저 확인 전에는 `data.validForMs`가 -1이고, 확인 후에는 최대 4000ms 안에서 제어권과 브라우저 갱신의 남은 시간을 반환한다. 반납·만료·인수·정지·모드 변경·긴급 정지 후에는 값이 0이다. 응답은 캐시하지 않는다. Jetson은 확인 전 시작 프레임을 보내지 않으며, 권한 종료 시 감독 신호를 끊고 실행기를 종료한다. 제어권을 다시 얻어도 새 AUTO 요청이 필요하다.

웹은 AUTO 접수 후 `POST /api/control/{robotId}/autonomy-keepalive`에 `{commandId, lockVersion}`을 보낸다. 아래는 로컬 관제 환경에서 일시적인 통신 오류로 갱신이 자주 끊기던 상황을 줄이기 위해 조정한 기준이다.

| 구분 | 기준 시간 | 동작 |
|---|---|---|
| 최초 확인 | 3초 | 웹은 갱신 절차를 시작한 시점부터, 서버는 AUTO 명령을 기록한 시점부터 각각 3초 미만일 때만 최초 갱신을 시도하거나 수락한다. |
| 정상 갱신 | 750ms | 성공 응답을 받은 뒤 다음 요청을 예약한다. 개별 요청은 1초 후 취소한다. |
| 웹 재시도 | 250ms 간격, 기한 6초 | 네트워크·서버 오류가 나면 250ms 뒤 다시 시도한다. 최초 성공 전에는 3초 기한을 적용한다. 성공 후에는 마지막으로 성공한 요청을 **보낸 시점**부터 6초가 되면 새 요청을 시작하지 않는다. |
| 서버 만료 | 10초 | 서버가 마지막 갱신을 **수락한 시점**부터 10초가 되면 같은 명령의 갱신을 거부한다. 그 전에 제어권이 만료되거나 회수되면 즉시 권한이 끝난다. |
| Jetson 권한 조회 | 한 번에 최대 4초 | 서버는 최초 확인 후 제어권 잔여 시간, 브라우저 갱신 잔여 시간, 4초 중 가장 짧은 값을 반환한다. 다시 조회하면 남은 범위에서 새 값을 받을 수 있다. |

웹은 매 요청 전에 세션, 제어권 보유자·버전·보유 상태, 긴급 정지 여부와 해당 명령의 거부·실패·장비 응답 시간 초과를 확인한다. 조건이 맞지 않거나 페이지를 떠나면(`pagehide`) 갱신을 종료한다. `offline` 이벤트는 진행 중인 요청만 취소한다. 네트워크 오류로 처리되면 기한 안에서 재시도하며, 기한이 지난 뒤 연결이 복구돼도 웹은 종료한 갱신을 자동 재개하지 않는다.

웹의 재시도 종료 후에도 서버가 기존 권한을 유효하게 판단하는 구간이 생길 수 있다. 위 시간은 브라우저와 서버의 권한 관리 기준이다. [SRS N-01](../SRS.md)의 0.5초 통신 단절 시 STM32 구동 정지 요구는 그대로 적용한다. 브라우저 단절이 하위 제어기에 전달되는 경로와 실제 정지 시간은 별도로 검증해야 한다.
# 수동 시리얼 조작 재개와 입력 식별자 (개발 중)

### 웹에서 수동 제어부 준비 요청 — 2026-11-11

`POST /api/control/{robotId}/manual/prepare`는 재개 요청과 같은 `{robotId,idempotencyKey,lockVersion,clientSentAt,challenge}` 형식을 사용한다. `control:write`, 등록 로봇, 현재 제어권·버전과 비상 정지 상태를 검사하고, `purpose:"rearm"`으로 받은 일회용 확인값을 반드시 포함해야 한다. Jetson은 확인값을 자신의 단조 시계로 2초 미만·1회 사용인지 검사한다.

HTTP 성공은 준비 요청 접수다. 장비가 `manual-prepare`의 `executing`을 보고한 뒤 포트를 열고 새 중립 진단과 hold 종료를 확인한다. 준비를 위해 리모컨을 일부러 개입·해제하지 않는다. `completed`는 수동 제어부 준비 완료이며 이동 허가나 물리 동작 확인이 아니다. 웹은 완료 뒤 **새 확인값**으로 기존 `/manual/rearm`을 요청하고 해당 `edge-ack` 이후에만 방향 버튼을 활성화한다. 이동은 이후 별도의 버튼 누름이 필요하다.

장비 준비 대기는 최대 30초이고 웹도 준비 접수 후 30초를 기다린다. 최종 응답 유실 시 서버는 발행 후 35초가 지난 실행 중 준비를 `edge-timeout`으로 종결한다. 장비는 준비 완료 후 2초 안에 재개되지 않으면 포트를 닫는다. 취소·화면 이탈·연결 저하·제어권 버전 변경 시 웹은 정지를 시도하고 늦은 준비 완료를 무시한다. 정지 전달 성공을 보장하는 것은 아니므로 장비 자체 만료를 함께 적용한다.

새 웹·서버·Jetson은 함께 적용해야 한다. 준비 기능이 없는 이전 장비로 자동 우회하지 않는다. 2026-11-11 관제 대기 서비스 설치와 PC 백엔드 갱신을 수행했으며 웹 배포 버전·실제 장비 재개와 물리 동작 검증은 남아 있다. 설치 결과와 복구 절차는 Jetson README를 따른다.

`POST /api/control/{robotId}/manual/challenge`는 `control:write`와 현재 제어권·버전을 확인하고 MQTT 발행이 완료된 뒤 Jetson의 일회용 확인값을 최대 1초 기다린다. MQTT 발행 자체의 대기 시간은 별도다. 재개 요청은 `{lockVersion,purpose:"rearm"}`, 방향 입력은 `{lockVersion,purpose:"movement",armId,pressId,direction,speed}`를 보낸다. 응답은 `{challenge}`이며 서버는 응답 직전에 제어권을 다시 확인한다. 확인값은 재개 또는 동일한 방향 입력에만 사용하고 화면이나 로그에 표시하지 않는다.

웹은 재개 버튼을 누르거나 방향 버튼을 누르고 있는 동안에만 확인값을 요청한다. 방향 버튼 해제·세션 종료·제어권 상실 후 도착한 확인값은 버린다. 재개와 이동 요청에 `challenge`를 전달하면 Jetson은 발급부터 수신까지 자신의 단조 시계 경과 시간을 검사한다. 재개는 2초 미만, 이동은 400ms 미만이며 이동의 남은 입력 수명에도 그 경과 시간을 반영한다. 값은 한 번만 사용할 수 있고 로봇·사용자·제어권 버전·입력 값과 결합된다.

웹·서버·Jetson은 함께 배포해야 한다. 이전 클라이언트가 확인값 없이 보내는 명령은 기존 절대 시각 검사로 처리하며, 새 웹은 확인값이 없으면 이동 명령을 보내지 않는다. 지연이 크면 안전을 위해 거부된다. 실제 장비와 종단 지연·물리 정지 검증은 미완료다.

`POST /api/control/{robotId}/manual/rearm`은 `control:write`, 현재 제어권과 `lockVersion`을 확인하고 `manual-rearm`을 기존 mode MQTT 토픽에 보낸다. 요청의 `robotId`, `idempotencyKey`, `lockVersion`, `clientSentAt`이 필요하다. HTTP 성공은 발행 접수이며 Jetson 수신이나 물리 동작 확인이 아니다. 장비의 해당 commandId `edge-ack`을 받은 뒤에만 웹 방향 버튼을 활성화한다.

수동 이동과 포인터 해제 stop에는 재개 요청의 commandId인 `armId`와 해당 누름의 `pressId`를 전달한다. 새 시리얼 어댑터는 정지된 누름과 다른 재개 세대의 늦은 명령을 거부한다. 식별자가 없는 일반 정지·타임아웃은 전체 재개 상태를 해제한다. 기존 MQTT 경로의 ROS 브리지는 새 필드를 사용하지 않으며, 시리얼 모드가 명시적으로 설정되지 않은 장비는 재개 요청을 거부한다.

이 기능은 실제 Jetson 배포·리모컨 개입·시리얼 단절·웹 조작 및 현장 물리 검증이 아직 완료되지 않았다. 웹의 정지·비상 정지는 현장 리모컨 자체의 구동 차단을 보장하지 않는다.
