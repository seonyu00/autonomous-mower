![Autonomous Mower — 예초기의 작업 구역과 주행 경로를 표현한 개념도](docs/mower-banner.svg)

# 자율주행 예초기 관제 시스템

[관제 데모 열기](https://autonomous-mower.vercel.app/demo/index.html) · [포트폴리오 PDF](docs/mower-portfolio.pdf) · [설계와 데이터 흐름](#데이터와-명령-흐름) · [문제 해결 기록](#트러블슈팅)

## 프로젝트 소개

**2026 충북대학교 소프트웨어학부 캡스톤디자인 · Autonomous Mower · 3인 팀**

리모컨으로 반복 조작하던 HD-7000W 예초기에 자율주행 기능을 더했습니다. 작업자가 지도에서 구역을 지정하면 예초기가 왕복 경로를 계산하고 따라갑니다.

저는 **관제 웹과 서버를 개발하고 Jetson에 연결했습니다.** 웹에서 보낸 명령으로 주행 모터가 움직이는 것을 확인했고, 현장 영상을 보면서 위치를 추적하고 작업 후 경로를 다시 볼 수 있게 했습니다.

| 직접 해결한 문제 | 확인한 결과 | 검증 근거 |
| --- | --- | --- |
| GPS 좌표를 추가할 때 기존 경로까지 다시 저장 | 300개 입력 시 위치 행 삽입 300건, 삭제 0건 | [DB 트리거로 집계한 테스트](backend/src/test/java/com/autonomousmower/history/service/AutonomousRunIncrementalTest.java#L81-L112) |
| 스트림 연결 후 첫 영상 수신 지연 | 배포 웹에서 수신 표시까지 3회 평균 3.444초 | [인코더 변경과 측정 조건](https://github.com/seonyu00/autonomous-mower/commit/8624947) |
| 두 사용자의 편집이 서로 덮어쓰이는 문제 | 동시 수정·최초 생성 모두 한 요청만 저장 성공 | [PostgreSQL 동시성 테스트](backend/src/test/java/com/autonomousmower/workzone/repository/WorkZoneConcurrencyTest.java) |

![야간 주행 중 예초기의 GPS 이동 궤적과 현장 촬영 영상 비교](docs/showcase/field-run.gif)

**야간 주행 시연** · 왼쪽은 주행 로그로 재현한 계획 경로와 GPS 이동 궤적입니다. 오른쪽은 예초기가 수풀 근처에서 방향을 바꾸는 실제 촬영 장면입니다. 원본의 슬로모션을 유지했습니다.

| HD-7000W 예초기 | 관제 지도에서 지정한 작업 구역 |
| :---: | :---: |
| ![궤도형 HD-7000W 예초기](docs/showcase/mower.jpg) | ![네이버 지도 위에 녹색 다각형으로 지정한 작업 구역](docs/showcase/map.jpg) |

[담당 업무](#담당-업무-및-기여도) · [주요 기능](#주요-기능) · [주행 원리](#주행-원리) · [시스템 구성](#시스템-구성) · [기술 스택](#기술-스택) · [핵심 코드](#핵심-코드) · [트러블슈팅](#트러블슈팅) · [현장 시험](#구현과-검증-범위) · [상세 문서](#상세-문서) · [로컬 실행](#로컬-개발-환경-실행)

## 로그인 없이 관제 체험하기

[체험 페이지](https://autonomous-mower.vercel.app/demo/index.html)를 열거나 저장소를 내려받아 [데모 폴더](frontend/public/demo/)의 `index.html`을 브라우저에서 엽니다. 같은 폴더에 `field.mp4`를 두면 현장 영상도 볼 수 있습니다.

1. **로그 재생**에서 속도 그래프를 클릭합니다. 선택한 시점의 위치와 누적 이동 거리가 함께 바뀝니다.
2. **기록 탐색**에서 이전·다음을 눌러 경로 버전이 바뀐 지점들을 비교합니다. 점선은 전체 이동 기록, 실선은 해당 시점까지의 궤적입니다.
3. **가상 운전**에서 방향을 바꾸고 경계까지 전진해 보세요. **현장 녹화**는 별도로 촬영한 영상이며 지도와 시간이 동기화되어 있지 않습니다.

첫 화면에는 Jetson의 한 세션에서 약 1초 간격과 경로 버전 변경 시점에 추린 **13분 55초 분량의 위치 표본 840개**를 사용했습니다. 출발점 기준 상대 좌표만 담았으며, 이동 거리와 속도는 표본에서 추정합니다. 가상 경로 두 개는 별도로 표시합니다. 데모는 운영 로그인, API, MQTT에 연결하지 않습니다.

## 담당 업무 및 기여도

팀원 한 명은 비전 인식과 작업 구역을 덮는 경로 계획(CPP)을, 다른 한 명은 하드웨어·펌웨어와 센서·경로 추종 통합을 담당했습니다. 저는 이들이 만든 모듈을 관제 웹과 연결했습니다.

| 담당 영역 | 직접 구현한 내용 |
| --- | --- |
| **웹 대시보드** | React와 TypeScript로 지도 기반 작업 구역 편집, 실시간 상태 표시, 주행 이력 재생 화면을 구현했습니다. |
| **백엔드** | Spring Boot에서 사용자 인증과 로봇별 제어권을 관리하고, WebSocket과 STOMP로 장비 상태를 웹에 전달했습니다. |
| **데이터베이스** | PostgreSQL과 PostGIS에 작업 구역과 GPS 이력을 저장하고, 좌표 추가 시 기존 경로 전체를 다시 쓰지 않도록 개선했습니다. |
| **MQTT 통신** | 서버와 장비 사이의 명령·상태 메시지를 연동하고, 장비가 보낸 응답(ACK)으로 명령 처리 상태를 추적했습니다. |
| **웹–Jetson 제어 연동** | 웹의 수동 주행 요청을 Jetson의 제어 인터페이스에 연결하고, 실장비에서 주행 모터의 동작을 확인했습니다. |
| **실시간 영상** | Jetson 카메라 영상을 MediaMTX와 WebRTC로 브라우저에 전송하고 첫 영상이 표시되기까지의 지연을 줄였습니다. |
| **서버·네트워크 구축** | Vercel에 배포한 웹과 PC 서버를 Tailscale Funnel로 연결하고, Jetson과 서버 간 MQTT 통신에 TLS와 접근 제어를 적용했습니다. |

## 주요 기능

| 단계 | 관제 화면에서 할 수 있는 일 |
| --- | --- |
| **작업 준비** | 지도에서 작업 구역의 경계를 편집하고 선택한 예초기의 위치와 센서 상태를 확인합니다. |
| **원격 제어** | 제어권을 획득한 뒤 수동 주행 명령을 보냅니다. 필요할 때 긴급 정지(E-Stop)를 요청합니다. |
| **주행 모니터링** | Jetson이 보낸 경로와 장애물 위치를 지도에서 확인하고 좌우 모터의 PWM 명령값을 살펴봅니다. |
| **실시간 영상** | 카메라 영상을 브라우저에서 재생하고 필요한 장면을 스냅샷으로 저장합니다. |
| **작업 복기** | 이동 이력과 이벤트, 스냅샷을 조회하고 저장된 AUTO 세션의 주행 경로를 지도에서 재생합니다. |

### 관제 웹에서 주행 이력 재생

![관제 웹 지도에서 작업 구역과 시간에 따라 달라지는 주행 경로를 재생하는 화면](docs/showcase/web-replay.gif)

작업 이력에서 저장된 세션을 선택하면 지도 위에 당시 경로와 예초기 위치가 표시됩니다. 하단 재생 막대로 원하는 시점의 주행 상황을 다시 확인할 수 있습니다.

## 주행 원리

이 절의 GIF는 팀 발표 영상에서 발췌한 **동작 원리 애니메이션**입니다. 실제 주행 로그는 [현장 시험 결과](#구현과-검증-범위)에서 볼 수 있습니다.

<table>
<tr>
<td width="44%"><img src="docs/showcase/route.gif" alt="작업 구역 안에서 직진과 회전을 반복하는 예초기"></td>
<td>

**1. 위치와 방향 파악**<br>
RTK GPS와 IMU로 예초기의 위치와 진행 방향을 추정합니다.

**2. 왕복 경로 계산**<br>
작업 구역 안에 평행한 주행선을 배치하고, 예초 폭보다 선 간격을 좁혀 인접한 구간이 겹치도록 합니다.

**3. 경로 추종과 관제**<br>
예초기는 계획한 경로를 따라가고, 관제 웹은 장비가 보낸 위치와 경로를 지도에 표시합니다.

</td>
</tr>
</table>

<details>
<summary>센서에서 관제 웹과 모터까지의 신호 흐름 보기</summary>

![센서 입력을 Jetson이 처리해 관제 웹과 STM32로 전달하는 과정](docs/showcase/pipeline.gif)

![예초기에 장착한 제어함 내부의 Jetson과 STM32 및 배선](docs/showcase/controller.jpg)

</details>

<details>
<summary>현장 리모컨의 수동 조작 우선 설계 보기</summary>

![자율주행 중 현장 리모컨 입력으로 수동 조작으로 전환하는 설계 예시](docs/showcase/remote.gif)

이 장면은 제어 우선순위를 설명합니다. 실제 전환 시간과 물리적 정지 성능은 별도 시험이 필요합니다.

</details>

## 시스템 구성

웹에서 보낸 명령은 관제 서버와 MQTT 브로커를 거쳐 장비로 전달됩니다. 장비가 보고한 위치와 상태는 반대 방향으로 돌아오고, 카메라 영상은 별도의 WebRTC 연결로 전송됩니다.

![관제 웹과 서버, 예초기 사이의 제어 명령과 상태 및 영상 전송 구조](docs/mower-architecture.svg)

[구성도 크게 보기](docs/mower-architecture.svg) · [장비 없이 시험하는 Edge Mock](tools/edge-mock-client/)

## 데이터와 명령 흐름

<details>
<summary>ERD · 작업 구역은 로봇별로 하나만 유지하고 주행 이력은 작업별로 저장합니다.</summary>

![관제 데이터베이스의 주요 테이블과 관계](docs/mower-erd.svg)

로봇별 작업 구역은 `robot_id` 고유 제약으로 보호합니다. 주행 위치는 작업 ID와 측정 시각으로 식별하고 저장 순번을 별도 관리합니다. [Flyway 마이그레이션](backend/src/main/resources/db/migration/)

</details>

<details>
<summary>시퀀스 · 수동 주행 명령이 서버에서 장비까지 전달되는 과정을 살펴봅니다.</summary>

![서버의 요청 검사와 명령 등록, MQTT 발행, 비동기 장비 응답](docs/mower-sequence.svg)

[MQTT 발행기](backend/src/main/java/com/autonomousmower/mqtt/service/MqttCommandPublisher.java)는 별도 트랜잭션에서 명령 이력을 먼저 등록합니다. 장비가 바로 응답해도 [명령 처리 서비스](backend/src/main/java/com/autonomousmower/control/service/CommandExecutionService.java)가 같은 `commandId`로 이력을 찾을 수 있습니다.

</details>

## 기술 스택

**[관제 웹](frontend/)** · 지도, 제어 패널, 영상과 이력 재생

![React · TypeScript · Vite](docs/stack/web.svg)

**[관제 서버](backend/)** · 인증, 제어권 관리, 명령 발행과 실시간 상태 전달

![Java 21 · Spring Boot](docs/stack/server.svg)

**[데이터 저장](backend/src/main/resources/db/migration/)** · 작업 구역의 공간 정보와 위치 이력 저장

![PostgreSQL · PostGIS](docs/stack/data.svg)

**[장비 연동](edge/jetson-client/)** · 명령 검증, 주행 제어기 연동과 상태 보고

![Python · MQTT · ROS 2](docs/stack/edge.svg)

**[영상 전송](edge/jetson-video/)** · 카메라 영상의 실시간 전송

![MediaMTX · WebRTC](docs/stack/video.svg)

**[개발 환경](tools/edge-mock-client/)** · 실제 장비 없이 MQTT 메시지 흐름 확인

![Docker Compose · Eclipse Mosquitto · Node.js](docs/stack/dev.svg)

## 핵심 코드

**한 대의 예초기를 여러 사람이 동시에 조작하면 어떻게 될까요?**

[웹 제어 API](frontend/src/features/control/controlApi.ts)에서 로봇별 제어권을 요청합니다. 서버는 제어권과 요청의 유효성을 검사하고 [MQTT 발행기](backend/src/main/java/com/autonomousmower/mqtt/service/MqttCommandPublisher.java)를 통해 장비에 명령을 보냅니다. [제어권 처리 흐름](docs/learning/04-control-lock-flow.md)에서 획득과 만료 과정을 볼 수 있습니다.

**지도 위 위치와 카메라 영상은 어떻게 갱신될까요?**

[텔레메트리](docs/learning/03-telemetry-flow.md)는 서버가 MQTT로 수신해 저장하고 웹 구독자에게 전달합니다. [카메라 영상](docs/learning/11-jetson-camera-video-flow.md)은 MediaMTX에서 브라우저로 전송합니다. 위치가 갱신돼도 영상이 보이지 않는 경우 두 연결을 따로 점검할 수 있습니다.

**주행이 끝난 뒤 어떤 경로를 지났는지 어떻게 확인할까요?**

[서버의 주행 기록 API](backend/src/main/java/com/autonomousmower/history/controller/RunReplayController.java)와 [웹 이력 화면](frontend/src/pages/HistoryPage.tsx)이 저장된 세션을 연결합니다. [지도 재생 레이어](frontend/src/features/history/components/HistoryReplayLayer.tsx)에서 시간에 따른 이동을 확인할 수 있습니다.

## 트러블슈팅

### 1. WebRTC 연결 후에도 첫 영상이 늦게 표시되는 문제

스트림을 시작하고 약 18초가 지나야 영상이 보인다는 현장 보고가 있었습니다. WebRTC 연결 과정과 영상 복호화 과정을 나눠 살펴보니, Jetson 인코더에서 새 시청자가 복호화를 시작할 수 있는 기준 프레임(IDR)의 기본 간격이 256프레임이었습니다. 15fps에서는 다음 IDR까지 약 17초를 기다릴 수 있었습니다.

IDR 간격을 초당 프레임 수와 같게 설정해 약 1초마다 기준 프레임을 보내도록 했습니다. 실제 배포 웹에서 스트림 시작 요청부터 프레임 수신 표시까지 세 번 측정한 결과는 **평균 3.444초**였습니다. 기존 18초는 현장 관찰값이라 개선율은 계산하지 않았습니다. [인코더 설정과 측정 기록](https://github.com/seonyu00/autonomous-mower/commit/8624947)

### 2. GPS 좌표 하나를 추가할 때마다 전체 경로를 다시 저장하는 문제

주행이 길어질수록 새 좌표를 저장할 때 기존 위치 행을 모두 삭제하고 다시 삽입하는 비용이 커졌습니다. JPA 컬렉션을 `Set`으로 바꾼 뒤에도 DB에서 같은 동작을 확인했습니다.

위치를 저장할 순서와 지도에서 재생할 순서를 분리했습니다. [JPA 저장 순번](backend/src/main/java/com/autonomousmower/history/entity/AutonomousRun.java#L42)으로 기존 행을 유지하고, 늦게 도착한 좌표는 측정 시각순으로 재생합니다.

최종 행 수만 세면 삭제 후 재삽입을 놓칩니다. 그래서 격리한 PostgreSQL/PostGIS에서 트리거로 각 행의 변경을 기록했습니다. GPS 300건을 입력해 **위치 행 삽입 300건, 삭제 0건**을 확인했고, 같은 시각과 좌표를 다른 신호 ID로 다시 보내도 삽입 건수가 늘지 않았습니다. [저장 방식 변경과 회귀 검사](https://github.com/seonyu00/autonomous-mower/commit/db68f30)

**후속 성능 검증**에서 좌표 한 건을 추가할 때 기존 경로 전체를 읽는 비용도 확인했습니다. 현재는 진행 중인 작업의 행을 잠그고 인덱스로 다음 저장 순번을 찾습니다. 격리 DB에 합성 좌표 10만 건을 준비한 뒤 30회 측정한 **한 건 추가 저장 중앙값은 197.1ms에서 9.4ms**로 줄었습니다. 소규모 경로의 전체 조회는 일부 구간에서 더 느렸습니다. [측정 결과와 재현 방법](docs/development-log.md#2026-12-17-gps-저장과-기간-조회-성능-측정)

### 3. DB 중단 중 수신한 작업 기록을 복구하는 문제

PostgreSQL이 중단되면 그동안 받은 위치와 작업 종료 신호를 저장할 수 없었습니다. 서버가 신호를 로컬 SQLite에 보관하고, DB가 복구되면 중복을 확인하며 다시 저장하도록 했습니다.

격리한 PostgreSQL을 중단하고 중복 GPS를 포함한 모의 신호 6건을 보냈습니다. SQLite 파일을 닫고 다시 열어도 **6건이 모두 남아 있었고**, DB 복구 후에는 대기열이 비었습니다. 기존 기록을 포함해 고유 신호 7건이 저장됐고 중복 좌표는 추가되지 않았습니다. [임시 저장 구현](https://github.com/seonyu00/autonomous-mower/commit/29853fb) · [장애 복구 시험](https://github.com/seonyu00/autonomous-mower/commit/4c79678)

### 4. 두 사용자가 같은 작업 구역을 저장할 때 발생하는 충돌

서버가 조회한 버전만 비교하면 두 요청이 동시에 같은 버전을 읽고 모두 검사를 통과할 수 있었습니다. 수정에는 JPA `@Version`으로 낙관적 잠금을 적용하고, 최초 생성에는 로봇별 고유 제약을 추가했습니다. 충돌 시 서버는 HTTP 409를 반환하고 웹은 사용자가 편집한 꼭짓점을 유지합니다.

PostgreSQL에서 두 트랜잭션으로 동일 버전 수정과 최초 생성을 각각 시험했습니다. **두 경우 모두 한 요청만 저장에 성공**했습니다. [동시성 처리와 통합 시험](https://github.com/seonyu00/autonomous-mower/commit/02cbd36)

## 구현과 검증 범위

### 팀 현장 주행 시험

| 시험 조건 | 완주 구간 | 경로에서 벗어난 거리의 RMS |
| --- | ---: | ---: |
| 7 × 7 m 구역 · 엔진 OFF · 결과보고서와 포스터 | 20 / 20 | 7.3 cm |
| 11월 5일 · 예초 날 OFF · 주행 로그 | 17 / 17 | 7.9 cm |

아래는 **11월 5일에 199초 동안 주행한 기록**입니다. 왼쪽은 계획 경로와 실제 궤적을 겹친 그림이고, 오른쪽은 직진 중 기준선에서 좌우로 얼마나 벗어났는지를 시간순으로 보여줍니다.

![11월 5일 예초 날을 끈 시험의 계획 경로와 실제 궤적 및 횡방향 오차 그래프](docs/showcase/track.png)

완주 구간 수는 계획한 주행 구간을 끝까지 따라간 횟수입니다. 실제로 풀이 깎인 면적이나 웹에서 작업을 시작해 예초까지 마친 횟수를 뜻하지 않습니다.

### 관제 시스템 검증 범위

**작업 이력 API 부하 시험** · 격리된 로컬 서버에서 읽기 전용 사용자 100명이 각자 GPS 3,600개를 담은 동일한 경로를 반복 조회했습니다. 약 10초 동안 6,270건이 모두 성공했고, 초당 618건을 처리했으며 응답시간 p95는 271ms였습니다. [사용자 수별 결과와 측정 한계](docs/development-log.md#2026-12-17-작업-이력-api-동시-조회-부하-시험)

개발 설정에 따라 일부 화면과 데이터는 Mock을 사용합니다. [프로젝트 인벤토리](docs/project-inventory.md)에서 기능별 구현 범위를 확인할 수 있습니다.

- 관제 지도에서는 웹 CPP 예정 경로 미리보기를 제공하지 않습니다. Jetson 경로 표시는 별도로 제공하며 주행 승인이나 실제 주행 검증을 의미하지 않습니다.
- 웹 제어 시험에서는 관제 명령에 따른 주행 모터 동작을 확인했습니다. 위 팀 주행 시험과는 별개이며, 물리적 긴급 정지와 예초 날 작동은 이 결과만으로 판단할 수 없습니다.
- Edge Mock은 실제 장비 없이 통신과 화면 흐름을 시험하는 데 사용합니다.
- 실제 Jetson 상태 전송과 카메라 영상은 특정 시연 환경에서 확인한 기록이 있습니다. 장비·네트워크·센서별 검증 범위와 남은 과제는 [개발 로그](docs/development-log.md)와 [프로젝트 인벤토리](docs/project-inventory.md)에서 확인하세요.
- 영상, 제어 및 장비 연결은 각 서비스와 네트워크 설정이 준비되어야 합니다. 웹 화면이 열리거나 백엔드 health가 정상이어도 전체 장비가 정상 동작한다는 뜻은 아닙니다.

## 상세 문서

[로봇 조회 OpenAPI 명세](docs/robots.openapi.yaml)는 목록과 상세 조회 두 경로를 Swagger Editor에서 열어 볼 수 있는 발췌본입니다. 전체 계약은 아래 API 문서를 참고하세요.

[GitHub Actions 검증](.github/workflows/verify.yml)은 푸시와 PR에서 웹 전체 테스트와 빌드, 서버 테스트와 패키징, Edge Mock 테스트를 실행합니다. 별도 PostGIS에서 GPS 증분 저장·작업 구역 충돌·명령 동시성을 검사하고 개발용 Mosquitto에서 인증 성공과 익명·오인증 거부를 확인합니다. 서버의 다른 조건부 통합 시험은 전용 환경이 없으면 건너뜁니다. 실제 장비에는 연결하지 않습니다.

- [프로젝트 인벤토리](docs/project-inventory.md) — 구성 요소별 구현 상태와 제한 사항
- [요구사항 명세](SRS.md) — 시스템 요구사항과 안전 조건
- [기능별 코드 흐름](docs/learning/README.md) — 구조와 실행 방법 학습
- [API 계약](docs/api-contract.md) · [MQTT 토픽 계약](docs/mqtt-topic-contract.md) — 인터페이스와 메시지 규칙
- [개발 로그](docs/development-log.md) — 작업 시점별 변경과 검증 기록

## 로컬 개발 환경 실행

인프라는 Docker Compose로 띄우고, Spring Boot 백엔드, React 프론트엔드, Edge Mock은 각각 로컬 프로세스로 실행합니다. 문서의 `<...>` 값은 실제 로컬 환경값으로 교체해야 하는 placeholder입니다.

PC 시연용 보안 설정을 적용한 환경은 아래 [PC 시연 환경 재실행](#pc-시연-환경-재실행)을 따른다. `docker compose up`만 실행하는 기존 절차는 인증이 필요한 로컬 개발용이다. 평문 MQTT는 호스트 내부 시험에만 사용하고 장비 연결에는 TLS와 별도 계정을 사용한다.

<details>
<summary><strong>개발 환경 준비와 실행 순서 펼치기</strong> · 인프라 → 서버 → Edge Mock → 웹</summary>

## 준비물

- Docker Desktop
- Java 21
- Node.js 20+
- PowerShell 7.1 이상 (비밀번호 입력에 `-MaskInput` 사용)

## 환경 파일

기존 `.env`가 없을 때만 `.env.example`을 `.env`로 복사합니다. 아래 값은 저장소에 올리지 않습니다.

- `POSTGRES_PASSWORD`는 필수입니다. 기존 DB 볼륨이 있으면 현재 DB 비밀번호를 사용합니다. 이 값만 바꿔도 기존 DB 비밀번호가 변경되지는 않습니다. 백엔드의 `SPRING_DATASOURCE_PASSWORD`에도 같은 값을 입력합니다.
- `MQTT_USERNAME`은 기본 예시 `mower-local`을 사용하거나 영문·숫자·점·밑줄·하이픈으로 설정합니다. `MQTT_PASSWORD`에는 DB와 다른 임의의 한 줄 비밀번호를 설정합니다. 개발 브로커는 두 값이 없으면 시작하지 않습니다. 백엔드와 Edge Mock에도 같은 계정을 입력합니다.
- `JWT_SECRET`은 별도로 생성한 32바이트 이상의 난수로 설정합니다. 예를 들어 비밀번호 관리자로 64자리 임의의 16진수 문자열을 생성해 보관합니다.
- Compose가 읽는 `.env`는 새 PowerShell의 환경변수로 자동 전달되지 않습니다. 아래 예시는 백엔드와 Edge Mock을 실행할 때 각각 입력받습니다. 영상 서버가 다른 장비에 있으면 백엔드 실행 전에 `VIDEO_WHEP_BASE_URL`을 지정합니다. 기본 주소는 `http://127.0.0.1:8889`입니다.

기본 통합 테스트용 로봇:

- Robot ID: `<ROBOT_ID>`

Flyway migration `V4__seed_local_integration_data.sql`에는 로봇 seed 데이터만 들어 있습니다. 로컬 관리자 계정은 커밋된 migration에 넣지 말고 별도 절차로 준비합니다.

## 1. Docker 의존성 실행

PostgreSQL/PostGIS와 Mosquitto를 먼저 띄웁니다.

```powershell
docker compose up -d postgres mosquitto
docker compose ps
```

필요할 때 로그는 이렇게 확인합니다.

```powershell
docker compose logs -f mosquitto
docker compose logs -f postgres
```

Mosquitto는 `127.0.0.1:1883`에서 동작합니다. 백엔드는 기본적으로 `tcp://127.0.0.1:1883`에 연결하고, Node MQTT 클라이언트는 `mqtt://127.0.0.1:1883`을 사용합니다.

## 2. 백엔드 실행

새 PowerShell 터미널에서 실행합니다.

```powershell
cd backend

$env:SERVER_PORT="8080"
$env:SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/mower"
$env:SPRING_DATASOURCE_USERNAME="<DB_USERNAME>"
$env:SPRING_DATASOURCE_PASSWORD=Read-Host "DB 비밀번호" -MaskInput
$env:JWT_SECRET=Read-Host "JWT 서명키" -MaskInput
$env:MQTT_ENABLED="true"
$env:MQTT_BROKER_URL="tcp://127.0.0.1:1883"
$env:MQTT_USERNAME="mower-local"
$env:MQTT_PASSWORD=Read-Host "개발용 MQTT 비밀번호" -MaskInput

.\gradlew.bat bootRun
```

Health check:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

MQTT 명령 publish 로그는 `MqttCommandPublisher`에서 확인할 수 있습니다.

## 3. Edge Mock 실행

새 PowerShell 터미널에서 실행합니다.

```powershell
cd tools\edge-mock-client

npm install
$env:MQTT_BROKER_URL="mqtt://127.0.0.1:1883"
$env:MQTT_USERNAME="mower-local"
$env:MQTT_PASSWORD=Read-Host "개발용 MQTT 비밀번호" -MaskInput
$env:ROBOT_ID="<ROBOT_ID>"
npm start
```

Edge Mock은 아래 topic을 구독합니다.

- `mowers/<ROBOT_ID>/commands/manual`
- `mowers/<ROBOT_ID>/commands/stop`
- `mowers/<ROBOT_ID>/commands/estop`

MQTT 명령을 받으면 JSON 로그로 출력합니다.

## 4. 프론트엔드 실행

새 PowerShell 터미널에서 실행합니다.

```powershell
cd frontend

npm install
$env:VITE_API_PROXY_TARGET="http://localhost:8080"
$env:VITE_ENABLE_MOCK_AUTH="false"
$env:VITE_ENABLE_MOCK_CONTROL="false"
$env:VITE_ENABLE_MOCK_ROBOTS="false"
$env:VITE_ENABLE_MOCK_REALTIME="true"

npm run dev
```

브라우저에서 다음 주소로 접속합니다.

```text
http://localhost:5173/login
```

로컬 관리자 계정으로 로그인한 뒤 지도 보기의 제어 패널에서 흐름을 확인하면 됩니다.

</details>

## Vercel 프론트와 PC 백엔드의 접속 설정

<details>
<summary>배포 주소와 인증 설정 펼치기</summary>

REST API와 `/ws`는 `APP_ALLOWED_ORIGINS`의 허용 목록을 공유한다. 기본값은 `http://localhost:5173,http://127.0.0.1:5173`이다. 다른 로컬 포트나 실제 Vercel 주소를 사용하면 해당 Origin을 목록에 추가한다. Origin은 `https://` 또는 `http://`로 시작하며 경로·끝 슬래시·와일드카드를 포함하지 않아야 한다. 브라우저가 생략하는 기본 포트(HTTP의 `:80`, HTTPS의 `:443`)도 생략한다. 빈 포트와 65535를 넘는 포트를 포함한 잘못된 목록은 백엔드 시작 시 거부한다.

실제 로그인은 허용 목록에 등록한 고정 Production 도메인으로 접속한다. Vercel의 개별 배포에서 생성되는 긴 주소는 같은 프로젝트라도 별도 Origin이다. 고정 도메인만 허용한 상태에서 개별 배포 주소를 열면 계정 정보가 맞아도 CORS 사전 요청이 거부돼 `Failed to fetch`가 표시될 수 있다. 이때 허용 범위를 넓히기 전에 브라우저 주소가 등록된 고정 도메인인지 확인한다.

백엔드 실행 PowerShell에서 설정하는 예시는 다음과 같다. `<FRONTEND_ORIGIN>`을 실제 프론트의 `https://...` Origin으로 교체한 뒤 사용한다. 주소가 아직 없으면 로컬 기본값을 유지한다.

```powershell
$env:APP_ALLOWED_ORIGINS='http://localhost:5173,http://127.0.0.1:5173,<FRONTEND_ORIGIN>'
```

이 목록에는 웹 화면의 주소를 넣는다. API·WSS의 연결 대상 주소는 프론트 빌드 환경에 별도로 지정한다.

```dotenv
VITE_API_BASE_URL=https://<BACKEND_HOST>
VITE_WSS_URL=wss://<BACKEND_HOST>/ws
```

- API 주소 끝에 `/api`를 붙이지 않는다. 현재 HTTP 클라이언트의 요청 경로에 이미 포함돼 있다.
- 백엔드 환경변수는 실행 프로세스에 주입한다. 루트 `.env`를 작성하는 것만으로 `bootRun`에 자동 전달되지는 않는다.
- `VITE_*`는 빌드에 포함되므로 변경 후 재배포가 필요하다. JWT secret·DB/MQTT 비밀번호는 넣지 않는다.
- Vercel은 Framework Preset `Vite`, Root Directory `frontend`, Build Command `npm run build`, Output Directory `dist`로 준비한다. `frontend/vercel.json`은 `/login`, `/map`의 직접 접속·새로고침을 처리한다.
- 네이버 지도 콘솔에도 실제 프론트 Origin을 등록한다. 외부 접속 검증에서는 모든 `VITE_ENABLE_MOCK_*`를 `false`로 둔다.
- CORS 허용과 별도로 REST JWT·역할 권한 및 STOMP CONNECT·SUBSCRIBE 검사가 적용된다. CORS는 비브라우저 클라이언트에 대한 접근 제어나 사용자 인증을 대체하지 않는다.

Compose의 PostgreSQL 호스트 포트는 `127.0.0.1`에 바인딩한다. 백엔드는 같은 PC의 로컬 포트로 접속하고 다른 기기의 직접 DB 접속은 제한한다. 이 설정은 컨테이너 재생성 시 적용되므로 파일 수정만으로 실행 중인 DB의 바인딩이 바뀌지는 않는다. 기존 데이터 볼륨을 유지하며 적용 전 별도 확인이 필요하다.

2026-10-19의 3-A에서는 위 코드·설정을 준비했고, 3-B-1에서는 아래 격리 브로커로 MQTT 보안을 검증했다. 2026-10-20에는 PC 서비스 보안 설정과 Funnel 공개를 적용하고 공개 중계 서버를 거친 HTTPS·WSS 검사를 통과했다. 2026-10-21에는 Vercel 빌드의 환경변수 반영과 PC Chrome의 고정 도메인 로그인·지도 표시, 실제 Jetson의 상태 전송을 확인했다. 2026-10-22에는 Tailscale에 연결된 PC의 배포 관제 웹에서 실제 카메라 WebRTC 재생을 확인했다. Tailscale을 사용하지 않는 외부 기기의 영상 시청은 별도 범위다. 상세 결과는 [개발 로그](docs/development-log.md)의 해당 날짜 항목을 참고한다.

</details>

## MQTT 인증·ACL·TLS의 격리 검증

<details>
<summary>테스트 브로커 구성과 검증 절차 펼치기</summary>

`docker-compose.mqtt-security.yml`은 기존 개발 Compose와 별도 프로젝트로 동작한다. 호스트의 `127.0.0.1:18886`에서만 TLS를 받고 익명 접속을 거부한다. 기존 `1883` 브로커·DB·실제 로봇에는 연결하지 않는다. 이 구성은 테스트 전용이며 로컬 개발 브로커와 별도의 인증서와 계정을 사용한다. 기존 개발 구성을 그대로 외부에 공개하면 안 된다.

PowerShell 7, Docker Desktop, Java 21, OpenSSL과 Node·Python 의존성이 필요하다. 저장소 루트에서 다음과 같이 준비한다. OpenSSL 위치가 다르면 `prepare.ps1 -OpenSslPath '<OPENSSL_PATH>'`로 지정한다.

```powershell
$configPath = & ./tools/mqtt-security/prepare.ps1
$testConfig = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
$env:MQTT_SECURITY_CONFIG = $configPath
$env:MQTT_SECURITY_DIR = Split-Path $configPath
$env:MQTT_SECURITY_CONTAINER = $testConfig.containerName
docker compose -f docker-compose.mqtt-security.yml up -d
```

스크립트는 `.local-docs/mqtt-security/<실행 ID>/`에 무작위 비밀번호, 해시 파일, CA·서버 인증서와 개인키를 만든다. 해당 폴더는 Git 제외 여부를 검사하고 Windows에서 현재 사용자와 SYSTEM만 접근하도록 설정한다. 비밀번호를 명령행 인자로 넘기거나 화면에 출력하지 않는다. Windows bind mount의 Linux 권한 경고를 피하도록 브로커는 필요한 파일만 컨테이너 tmpfs에 복사해 소유자와 권한을 제한한다.

인증서는 2일짜리 테스트용이며 서버 SAN은 `localhost`뿐이다. 테스트 클라이언트는 `localhost`로 연결하고 `127.0.0.1`은 호스트명 불일치 거부 검사에만 쓴다. 만료되면 준비 스크립트로 다시 생성한다. 운영 호스트 인증서와 실제 로봇 계정은 별도로 준비해야 한다.

ACL은 다음 방향만 허용한다. `commands/#` 전체의 쓰기를 허용하면 ACK까지 위조할 수 있으므로 명령 5개를 개별 지정한다.

| 계정 | 읽기 | 쓰기 |
|---|---|---|
| 테스트 백엔드 | 두 테스트 로봇의 telemetry·status·events·commands/ack | 두 로봇의 manual·stop·estop·mode·attachment 명령 |
| 테스트 Edge 1·2 | 자기 로봇의 명령 5개 | 자기 telemetry·status·events·commands/ack |
| 테스트 observer | 테스트 브로커의 `mowers/#` | 없음 |

준비한 같은 PowerShell에서 각 검사를 실행한다. Python 전용 가상환경은 최초 한 번 생성한다. `MQTT_SECURITY_CONFIG`가 없으면 Java·Python의 실브로커 검사는 skip되고 Node 보안 검사는 실행을 거부한다.

```powershell
npm --prefix tools/edge-mock-client test
npm --prefix tools/edge-mock-client run verify:mqtt-security

Push-Location backend
./gradlew.bat test --tests 'com.autonomousmower.config.MqttTls*Test'
Pop-Location

python -m venv .local-docs/mqtt-security-venv
& ./.local-docs/mqtt-security-venv/Scripts/python.exe -m pip install -r edge/jetson-client/requirements.txt
Push-Location edge/jetson-client
& ../../.local-docs/mqtt-security-venv/Scripts/python.exe -m unittest discover -s tests -v
Pop-Location
```

Node 검사는 인증·TLS 거부와 토픽/QoS·ACL을, Java는 실제 백엔드 연결 옵션과 전송 계층의 명령·ACK 왕복을, Python은 실제 `MqttEdgeClient`의 CA·호스트명 검증을 확인한다. Mosquitto의 읽기 ACL은 SUBACK 뒤 메시지 전달 시점에 적용될 수 있다. 다른 로봇 접근 차단은 동일 연결의 전후 정상 통신, 고유 메시지의 미수신, 정상 수신자의 수신과 브로커 감사 로그로 확인하며 SUBACK 거부로 표현하지 않는다. 발행 차단은 `Denied PUBLISH` 로그도 확인한다. MQTT 3.1.1의 발행 성공 응답만으로 권한을 판정하지 않는다.

검사 후 전용 서비스만 종료한다. 다른 Compose 파일이나 `--remove-orphans`, `down -v`를 사용하지 않는다. 생성한 비밀 파일은 Git 제외 폴더에 남는다.

```powershell
docker compose -f docker-compose.mqtt-security.yml down
Remove-Item Env:MQTT_SECURITY_CONFIG, Env:MQTT_SECURITY_DIR, Env:MQTT_SECURITY_CONTAINER
```

클라이언트의 선택적 CA 설정은 다음과 같다. CA를 지정하고 평문 URL을 사용하면 실패하며, 잘못되거나 읽을 수 없는 CA를 기본 신뢰로 우회하지 않는다. TLS에서는 인증서·호스트명을 검증하고 TLS 1.2 이상을 사용한다. CA를 생략한 TLS 연결은 시스템 신뢰 저장소를 사용하고, 기존 평문 로컬 개발 기본값은 유지한다.

| 클라이언트 | TLS URL | CA 파일 설정 |
|---|---|---|
| Java 백엔드 | `MQTT_BROKER_URL=ssl://<BROKER_HOST>:8883` | `MQTT_CA_CERT_PATH=<ABSOLUTE_CA_PEM_PATH>` |
| Node Edge Mock | `MQTT_BROKER_URL=mqtts://<BROKER_HOST>:8883` | `MQTT_CA_CERT_PATH=<ABSOLUTE_CA_PEM_PATH>` |
| Python Jetson | YAML `mqtt.broker_url: mqtts://<BROKER_HOST>:8883` | YAML `mqtt.ca_cert_path: <ABSOLUTE_CA_PEM_PATH>` |

이 검사는 PC의 소프트웨어 통신 검증이다. REST→DB→STOMP 전체 흐름, 팀원 장비의 실제 설정, Jetson·STM32·물리 동작, 시연 브로커 전환과 외부 통신 암호화를 검증한 결과는 아니다. `verify:control`의 익명 loopback 전제를 풀어 운영 브로커에 사용하지 않는다.

</details>

## PC 시연 환경 재실행

<details>
<summary>PC 서비스와 Jetson 연결 절차 펼치기</summary>

3-B-2의 PC 적용은 기존 PostgreSQL 볼륨을 유지하고 DB·API·MQTT를 PC 내부에만 연다. 기존 개발 설정에 `docker-compose.pc-demo.yml`을 함께 적용하며, 포트 목록을 `!override`로 교체하므로 Compose 2.24.4 이상이 필요하다.

Compose 실행 전에 기존 DB 계정과 일치하는 `POSTGRES_PASSWORD`를 설정한다. PC 시연 브로커는 개발용 MQTT 계정을 상속하지 않고 별도의 TLS 인증서와 계정 파일을 사용한다.

| 서비스 | PC 접속 주소 | 적용 범위 |
|---|---|---|
| PostgreSQL | `127.0.0.1:5432` | 기존 DB·계정·데이터 유지 |
| MQTT | `ssl://localhost:18883`(Java), `mqtts://localhost:18883`(Node·Python) | TLS 1.2 이상, 백엔드 전용 계정, 상태·ACK 쓰기 금지 |
| 백엔드 | `http://127.0.0.1:8080`, `ws://127.0.0.1:8080/ws` | 배포 프론트 Origin 허용, JWT·STOMP 권한 유지 |

Docker Desktop을 실행한 뒤 저장소 루트의 Windows PowerShell 5.1 또는 PowerShell 7에서 다음을 실행한다. Java 21과 사전에 준비된 `.local-docs/pc-demo/runtime.json`이 필요하다. 이 JSON에는 실제 접속 비밀값이 있으므로 Git이나 채팅에 공유하지 않는다. 파일이 없는 다른 PC에서는 해당 PC의 인증서·계정 준비가 먼저 필요하다.

```powershell
./tools/pc-demo/start.ps1
Invoke-RestMethod http://127.0.0.1:8080/actuator/health
```

실행기는 비밀번호를 CLI 인자로 넘기지 않고 백엔드 프로세스 환경에 전달한다. 프로세스는 별도 창 없이 실행되며 로그와 PID는 로컬 설정의 `runDirectory`에 저장된다. 이미 8080을 사용 중이면 기존 서버를 자동 종료하지 않고 중단한다. `.env` 파일만 수정하는 것으로 실행 중인 백엔드 설정이 바뀌지는 않는다.

`start.ps1`은 PC 내부의 DB·MQTT·백엔드를 켠다. 외부 웹에서 접속하려면 health가 UP인 것을 확인한 뒤 `funnel.ps1 -Action Start`로 HTTPS·WSS 공개 경로를 연다. Funnel의 백그라운드 설정이 이미 남아 있으면 백엔드 기동만으로 접속이 복구될 수 있으므로 공개 상태도 함께 확인한다.

```powershell
# 백엔드 준비 후 인터넷 접속을 연다.
./tools/pc-demo/funnel.ps1 -Action Start
# 시연 종료: 외부 접속을 닫고 백엔드 프로세스까지 종료한다.
./tools/pc-demo/stop.ps1
```

`stop.ps1`은 Funnel을 먼저 닫고 실행 기록의 PID·Java 경로·JAR 인자·생성 시각이 일치하는 백엔드만 종료한다. 공개 해제에 실패하면 백엔드를 유지하고 오류를 표시한다. 기록과 프로세스가 다르면 자동 종료하지 않으며, 이미 종료된 상태에서는 완료 메시지만 표시한다. DB·MQTT 컨테이너와 데이터·실행 기록은 유지한다. 장비 제어 명령을 발행하는 스크립트는 아니다.

DB·MQTT까지 중지하려면 백엔드 종료 후 `docker stop autonomous-mower-mosquitto autonomous-mower-postgres`를 별도로 실행한다. 다음 시연에는 Docker Desktop을 켜고 위 `start.ps1`을 사용한다. 종료 경계의 모의 검사는 `powershell -NoProfile -File tools/pc-demo/stop.test.ps1` 또는 `pwsh -NoProfile -File tools/pc-demo/stop.test.ps1`로 실행하며 실제 Tailscale·프로세스·포트를 변경하지 않는다.

MQTT의 컨테이너 내부 포트는 8883이지만 PC 호스트 포트는 18883이다. 적용 PC에서 8883이 Windows 예약 포트에 포함된 것을 확인해 변경했으며, 다른 PC에서도 예약 포트·실제 바인딩을 확인해야 한다. 브로커는 과거 retained 메시지가 남은 개발 볼륨 대신 별도 `mosquitto-pc-data` 볼륨을 사용한다. 기존 `mosquitto-data`와 DB 볼륨은 보존한다. `down -v`나 volume prune을 실행하지 않는다.

현재 PC용 서버 인증서는 90일, CA는 365일이며 SAN에 localhost와 해당 PC의 Tailscale DNS 이름이 들어 있다. 만료일과 CA 배포를 확인한 뒤 갱신한다. 브로커의 Docker 포트는 loopback 전용으로 유지한다. Jetson 접속은 아래 Tailscale 전용 경로를 사용한다.

### Jetson의 Tailscale 전용 MQTT 접속

센서별 미수신 지원 코드에서는 기존 `telemetry` 토픽의 1Hz 메시지에 각 측정값 또는 `null`을 보낸다. GPS만 수신하면 위치부터 표시하고 속도는 `미수신`으로 둔다. 배터리 값이 없으면 일반 화면과 요약 화면 모두 `미수신`으로 표시한다. 실제 `0%`·`0 m/s`는 숫자로 표시한다. 이 변경을 배포하려면 백엔드의 V10 마이그레이션과 프론트·장비 코드를 함께 적용해야 하며, 아래 MQTT 접속 경로만 켜는 것으로 코드가 갱신되지는 않는다. 필드 규칙은 [MQTT 계약](docs/mqtt-topic-contract.md#telemetry-payload)과 [실시간 API 계약](docs/api-contract.md#41-topicrobotsrobotidtelemetry)을 따른다.

PC와 Jetson에서 Tailscale이 연결된 상태로 PC의 TLS 브로커를 먼저 기동한다. 장비 계정·로봇별 ACL·CA와 Jetson의 실제 설정을 준비한 PC에서 다음 명령으로 내부 접속 경로를 관리한다. `mqtt.ps1` 자체가 계정이나 인증서를 발급하지는 않는다.

```powershell
./tools/pc-demo/mqtt.ps1 -Action Start
./tools/pc-demo/mqtt.ps1 -Action Status
# 시연 종료: MQTT 내부 접속 경로를 닫고 기존 웹·백엔드 종료를 진행한다.
./tools/pc-demo/mqtt.ps1 -Action Stop
./tools/pc-demo/stop.ps1
```

이 경로는 [Tailscale Serve](https://tailscale.com/docs/reference/tailscale-cli/serve)의 TCP 18883 전달로 PC 내부 `127.0.0.1:18883`에 연결한다. 브로커까지 TLS를 유지하며 같은 Tailscale 네트워크의 접근 정책이 허용하는 기기만 접속할 수 있다. 인터넷 공개용 Funnel 443은 별도로 유지하고 MQTT 포트에는 Funnel을 사용하지 않는다. 다른 서비스가 18883을 사용하거나 MQTT 포트가 Funnel 공개 상태이면 스크립트가 변경을 거부한다. `stop.ps1`만 실행하면 MQTT 경로와 브로커는 유지되므로 MQTT 경로도 닫으려면 위 Stop을 먼저 실행한다.

Jetson의 접속 URL은 `mqtts://<PC_TAILSCALE_DNS>:18883`이며 인증서 SAN과 이름이 일치해야 한다. 초기 장비 계정에는 해당 `<ROBOT_ID>`의 `telemetry`·`status` 발행만 허용한다. 명령 수신·발행과 ACK·event 권한은 이 단계에 포함하지 않는다. 실제 자격 증명은 Git 제외 설정 파일에 보관하고 소유자만 읽도록 제한한다. CA 공개 인증서만 Jetson에 복사하며 CA·서버 개인키는 복사하지 않는다.

2026-10-21 실제 Jetson에서 TLS 1.3·정상 계정 접속, 허용 토픽 전달과 익명·잘못된 비밀번호·CA·호스트명 거부를 확인했다. 다른 로봇 토픽·이벤트 발행은 MQTT 5 진단 PUBACK의 Not authorized(135)와 수신 측 미전달로 대조했다. 실제 클라이언트 접속은 기존 MQTT 3.1.1을 유지한다. 전송 표식에는 위치·배터리 등 상태 필드를 넣지 않았고 DB 내용 지문을 보존했다. 상시 상태 발행 프로그램·ROS·주행 노드는 실행하지 않았으므로 실제 센서와 웹 상태 수신은 별도 단계다.

접속 경로의 모의 검사 7개는 `powershell -NoProfile -File tools/pc-demo/mqtt.test.ps1` 또는 `pwsh -NoProfile -File tools/pc-demo/mqtt.test.ps1`로 실행한다. 실제 Tailscale·브로커·포트를 변경하지 않는다.

이후 상태 전송 전용 `jetson_mower_client.monitor`와 사용자 서비스 `mower-telemetry.service`를 적용해 실제 Jetson → MQTT TLS → DB → WSS → 배포 웹의 최근 수신을 확인했다. 이 프로그램은 명령을 구독하거나 ROS 제어 출력을 만들지 않으며 센서값이 없으면 `null`을 보낸다. Jetson 전원 ON 자동 실행을 등록했으므로 PC 서비스·MQTT 내부 경로·웹 Funnel이 준비되면 연결을 시도한다. 등록 상태 확인·수동 중지·자동 실행 해제와 기존 제어 클라이언트와의 중복 실행 제한은 [Jetson 상태 전용 실행 안내](edge/jetson-client/README.md#상태-전송-전용-실행과-전원-on-자동-시작)를 따른다. 실제 전원 재인가와 센서 측정값 검증은 별도다.

백엔드는 실제 배포 프론트 Origin을 `APP_ALLOWED_ORIGINS`에 포함한다. 이 단계의 HTTP·WS 검증은 PC 내부 검증이며 HTTPS·WSS의 외부 접속 검증이 아니다. Funnel을 준비·검증한 뒤 Vercel의 `VITE_API_BASE_URL`과 `VITE_WSS_URL`을 등록하고 다시 배포한다. 실제 공개 주소가 준비되기 전에는 위 loopback 주소를 Vercel에 넣지 않는다.

</details>

## Funnel로 웹 API 공개

<details>
<summary>외부 접속 설정과 종료 절차 펼치기</summary>

Funnel은 인터넷의 HTTPS·WSS 요청을 PC의 HTTP·WebSocket 백엔드로 전달한다. 웹 화면은 Vercel에 있고 데이터 처리와 로그인은 PC가 담당한다. DB와 MQTT 포트를 Funnel 대상으로 지정하지 않는다. PC·Tailscale·백엔드가 실행 중이어야 요청을 처리할 수 있다.

PC 적용 환경에서 다음과 같이 사용한다. 최초 실행 시 Tailscale 계정의 HTTPS·Funnel 활성화 링크가 나오면 계정 소유자가 로그인해 설정을 완료한다. 설정은 명령 실행 결과와 실제 공개 주소의 접속 결과를 확인해야 완료한 것으로 판단한다.

```powershell
./tools/pc-demo/funnel.ps1 -Action Start
./tools/pc-demo/funnel.ps1 -Action Status
# 시연 종료 시 공개를 해제한다.
./tools/pc-demo/funnel.ps1 -Action Stop
```

실행기는 PC 실행기의 PID 기록과 127.0.0.1:8080 리스너·health를 확인하고, HTTPS 443을 해당 백엔드로만 연결한다. 443에 다른 서비스가 설정되어 있으면 자동으로 덮거나 제거하지 않는다. `--bg` 설정은 재부팅 뒤에도 복구될 수 있으므로 시연을 마치면 Stop으로 공개를 해제한다. Stop은 백엔드·DB·MQTT 프로세스를 종료하는 명령이 아니다.

공개 주소의 HTTPS 로그인·조회, CORS·인증 거부, WSS CONNECT를 검증한 뒤 Vercel Production 환경변수에 다음 실제 값을 넣고 Redeploy한다. `<BACKEND_HOST>`는 Funnel이 확인해 준 DNS 이름이며 임의로 추측해서 입력하지 않는다.

```dotenv
VITE_API_BASE_URL=https://<BACKEND_HOST>
VITE_WSS_URL=wss://<BACKEND_HOST>/ws
```

`VITE_NAVER_MAP_CLIENT_ID`에는 기존 지도용 Client ID를 별도로 등록한다. 프론트 배포 주소의 네이버 지도 Web 서비스 URL 등록과 브라우저의 실제 지도 표시도 확인한다. PC에서 공개 호스트 이름으로 접속한 결과와 Tailscale을 사용하지 않는 외부 휴대폰·브라우저 결과는 구분해서 기록한다. 영상의 WebRTC 미디어 경로와 실제 Jetson의 Tailscale/MQTT 연결은 이 웹 공개 설정과 별도 검증 대상이다.

실제 카메라의 Tailscale HTTPS·전원 ON 자동 시작은 [Jetson 영상 실행 안내](edge/jetson-video/README.md#tailscale-https와-전원-on-자동-실행)를 따른다. PC 백엔드의 `VIDEO_WHEP_BASE_URL`은 `https://<JETSON_TAILSCALE_HOST>:8443`을 사용한다. 이 서버 설정만 바꿀 때는 백엔드를 재시작하고 Funnel을 다시 열면 되며 프론트 코드가 같다면 Vercel 재배포는 필요 없다. Jetson에서는 카메라·MediaMTX가 자동 대기하고 웹의 `스트림 시작`·`스트림 중지`로 인코딩·전송을 시작·종료한다. 현재 시청 PC도 Tailscale에 연결되어야 한다.

2026-10-20에는 Start·Stop과 공개 중계 경로의 HTTPS·WSS 13개 검사를 통과했다. 같은 PC에서는 DNS가 내부 Tailscale 주소를 반환할 수 있어 공개 DNS-over-HTTPS 응답의 중계 주소로 연결하고 원래 호스트명·SNI·인증서 검증을 유지했다. 외부 기기의 Vercel 브라우저 검증은 별도로 진행한다.

</details>

## 통합 Smoke Flow

<details>
<summary>Edge Mock 명령 확인과 개발 환경 종료 펼치기</summary>

UI로 확인하거나 프론트엔드 개발 서버 proxy를 통해 직접 호출할 수 있습니다.

```powershell
$base="http://localhost:5173"
$login = Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -ContentType "application/json" -Body (@{adminId=$env:LOCAL_ADMIN_ID; password=$env:LOCAL_ADMIN_PASSWORD} | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.data.accessToken)" }

Invoke-RestMethod -Method Post -Uri "$base/api/control/<ROBOT_ID>/claim" -Headers $headers -ContentType "application/json" -Body (@{idempotencyKey="smoke-claim"; requestedMode="manual"} | ConvertTo-Json)
Invoke-RestMethod -Method Post -Uri "$base/api/control/<ROBOT_ID>/manual" -Headers $headers -ContentType "application/json" -Body (@{action="manual"; robotId="<ROBOT_ID>"; direction="forward"; speed=0.6; idempotencyKey="smoke-manual"; lockVersion=0; clientSentAt=(Get-Date).ToUniversalTime().ToString("o")} | ConvertTo-Json)
Invoke-RestMethod -Method Post -Uri "$base/api/control/<ROBOT_ID>/stop" -Headers $headers -ContentType "application/json" -Body (@{action="stop"; robotId="<ROBOT_ID>"; direction="stop"; speed=0; idempotencyKey="smoke-stop"; lockVersion=0; reason="smoke-test"} | ConvertTo-Json)
Invoke-RestMethod -Method Post -Uri "$base/api/control/<ROBOT_ID>/estop" -Headers $headers -ContentType "application/json" -Body (@{idempotencyKey="smoke-estop"; reason="smoke-test"} | ConvertTo-Json)
```

정상 동작 시 확인할 수 있는 내용:

- 백엔드 로그에 manual, stop, 긴급 정지(E-Stop) MQTT publish가 남습니다.
- Edge Mock 로그에 manual, stop, 긴급 정지(E-Stop) `command-received`가 남습니다.
- Mosquitto 로그에서 백엔드와 Edge Mock 클라이언트 연결을 확인할 수 있습니다.

## 종료

백엔드, 프론트엔드, Edge Mock은 각 터미널에서 `Ctrl+C`로 종료합니다.

Docker 의존성은 다음 명령으로 내립니다.

```powershell
docker compose down
```

의존성 volume까지 함께 지울 때만 아래 명령을 사용합니다.

```powershell
docker compose down -v
```

</details>
