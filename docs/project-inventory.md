# 프로젝트 인벤토리

이 문서는 GitHub 공유와 팀원 온보딩을 위한 현재 코드 기준 기능 인벤토리이다.

**주행 제어 현황(2026-12-16 보완)** — 팀의 실장비 시험에서 관제 웹의 명령으로 예초기 주행 모터가 움직이는 것을 확인했다. 이 결과는 현장에서 관찰한 모터 동작에 한정된다. 소프트웨어 응답만으로 물리적 정지를 판단할 수 없으며, 자율주행 경로 완주와 예초 날 작동은 이 시험의 확인 범위에 포함하지 않는다.

기준:

- 확인일: 2026-06-15
- 확인 범위: `frontend/`, `backend/`, `edge/jetson-client/`, `edge/jetson-camera/`, `edge/jetson-video/`, `tools/edge-mock-client/`, `docker-compose.yml`, `docs/`, `.env.example`, `README.md`
- 실제 파일 기준으로 정리했다.
- 구현 여부가 불명확하거나 실제 장비 연동이 없는 부분은 `미구현/확인 필요` 또는 `Mock/Skeleton`으로 표시했다.

## Jetson 장비 경로와 연결 인계

### 팀원 온라인 CPP의 센서 입력 어댑터

2026-11-18 통합 시험기 cpp_trial은 팀원 `drive_ros.py --jsonl-preview`를 센서 입력으로 사용하고 관측기에 `--dual-gps --diagnostic-captures`를 추가하도록 조정해 Jetson에 배포했다. 기존 단독 cpp_sensor_input은 보존한다. 일반 근접 대기의 명시적 재개와 별도 안전 확인 잠금 구분을 제공한다. 관련 단위·배포 검사는 완료했으나 실제 센서 종단과 브라우저 자동 열기는 미검증이다. 앞선 미배포 설명은 초기 구현 당시 기록이다.

`cpp_trial.py`·`cpp_trial.html`과 PC의 `tools/pc-demo/cpp-trial.ps1`은 구역 조회·비전·CPP 미리보기와 별도 평면 지도를 묶는 실행 기반이다. PC 대역 시험과 구문 검사를 완료했으며 현재 Jetson 오프라인으로 배포·실제 센서와 브라우저 종단 시험은 미수행이다. 모터 출력이 없고 실제 주행 경로의 관제 보고 기능은 포함하지 않는다. 실행 방법은 아래 Jetson README의 한 명령 실행 절을 따른다.

`edge/jetson-client/jetson_mower_client/cpp_sensor_input.py`가 듀얼 GPS 위치·방향과 장애물 스냅샷을 팀원 `gps_cpp_web_integration/web_cpp.py`의 JSONL 입력에 연결한다. Jetson 별도 배포 경로는 `/home/jangwoo/cpp_sensor_bridge_20261117/`다. 각속도는 GPS 방향 차이의 시험용 추정이며 구동 출력은 없다. 단위 시험과 합성 입력의 실제 팀원 CPP 호출 및 실제 ROS 입력 구독을 확인했다. 현재 rotation_trial 관측은 구역 식별자가 없어 계획을 거부하며, 지리 좌표 관측과 서버 조회의 종단 연결·실제 주행은 미검증이다. 실행과 제한은 [Jetson README](../edge/jetson-client/README.md#팀원-온라인-cpp에-실제-센서-입력-연결)를 따른다.

### 2026-11-17 방향 입력 교환과 CPP 실행 연결의 한계

듀얼 GPS 실행기의 기본 논리 주 입력은 `/dev/gps_aux`, 전방 보조 입력은 `/dev/gps_main`으로 교환했다. udev 별칭은 유지하며 센서 배포본에도 적용했다. 입력 교환 계산과 서비스 정상 수신을 확인했고 현재 실제 기체 방위·물체 위치 비교는 남아 있다. 변경 전 저장 관측은 자동 보정되지 않는다.

현재 장비의 `path_follower.py`는 기본적으로 `boundary.json`을 사용하고 `/planned_path`를 무시한다. 관제 경로 파일 준비와 이 추종기의 실행 연결은 미구현이며 서버 AUTO도 실제 준비 확인 미연결로 차단한다. 웹 CPP에 비전 장애물을 반영하는 재계산과 최종 실제 추종 경로의 웹 보고도 아직 연결되지 않았다. 따라서 웹 CPP를 현재 Jetson의 실제 주행 경로로 설명하지 않는다. 이번 확인에서 주행 프로그램은 실행하지 않았다. 근거와 검증 범위는 [개발 로그](development-log.md#2026-11-17-듀얼-gps-입력-순서-교환과-실제-주행-경로-확인)를 따른다.

### 듀얼 GPS 기체 방향의 관제 표시

센서의 `headingDegrees`·`headingObservedAt`, 게이트웨이의 `telemetry_heading.py`, MQTT·STOMP의 nullable 방향 필드와 웹 마커를 연결했다. 변경 전 웹은 GPS 좌표 변화에서 방향을 추정했으며 IMU 기반이라는 이전 설명은 정정했다. Jetson과 백엔드는 적용하고 실제 MQTT 방향값을 확인했다. 새 프런트는 시험·빌드까지 완료했으며 운영 배포는 아직이다. 방향이 무효이거나 만료되면 위치는 유지하고 화살표·각도만 숨긴다. 실제 방위 비교와 방향 이력 저장은 미구현·미검증 범위를 구분해 API 계약과 Jetson README를 따른다.

### 2026-11-16 듀얼 GPS 센서와 RTK 자동 시작

`mower-dual-gps.service`와 `mower-dual-gps-rtk.service`를 Jetson에 설치해 active·enabled와 Linger=yes를 확인했다. 재시작 후 주 안테나의 `/fix` 수신 및 양쪽 Fixed의 듀얼 방향 유효 상태를 확인했다. 새 GPS 실행기는 전방 기준선 0.43m를 사용하고 비전용 Python 경로와 분리된다. 실제 재부팅·전원 재인가는 미시험이다. 자동 시작은 센서·보정에 한정하며 비전·관측 전송·주행은 추가하지 않았다. 후속 웹 기체 방향 연결은 위 절을 따른다. 파일 위치·확인·복구는 [Jetson README](../edge/jetson-client/README.md#전원-on-시-듀얼-gps-자동-시작)를 따른다.

### 2026-11-16 듀얼 GPS와 비전 전역 지도 시험 연결

`edge/jetson-client/jetson_mower_client/dual_gps_{heading,nmea,node,vision}.py`가 두 GPS 입력·측정 시각 결합·Fixed/43cm 기준선 검사와 팀원 비전 기록기의 별도 실행을 제공한다. `vision_web_bridge.py`와 `vision_web_sender.py`가 웹 다각형·버전 고정, 후보 영역 변환과 HTTPS 전송을 제공하고 `VisionObservationController/Service`가 기존 비전 지도 저장·조회로 연결한다. 실제 구역 버전 9와 Jetson 관측으로 저장·재조회한 `UNKNOWN` 영역 3개를 확인했고 사용자도 관제 네이버 지도에서 미확인 영역 표시를 확인했다. 작은 공분산은 드라이버의 추정값이며 실측 오차가 아니다. CPP 연결과 물체 위치 오차·이동 시험은 미검증이다. 비전·관측 전송의 상시 서비스 설치는 하지 않았다. 실행과 장비 파일 위치는 [Jetson README](../edge/jetson-client/README.md#듀얼-gps를-이용한-시험용-비전-전역-지도), 다음 절차는 로드맵을 따른다.

### 2026-11-15 하드웨어 인수인계 자료 대조

2026-11-09 인수인계 설명서와 전달된 STM32 `main.c`를 검토했다. 펌웨어의 500ms 통신 감시와 비상 모드 2는 릴레이를 리모컨 경로로 전환하며, 자료는 가솔린 엔진을 사람이 직접 켜고 끈다고 설명한다. 설치 버전·배선과 물리 정지는 미확인이다. 세부 근거와 SRS와의 차이는 [긴급 정지 흐름](learning/06-emergency-stop.md#2026-11-15-하드웨어-인수인계-자료-대조)을 따른다.

인수인계 자료의 예초 폭은 0.70m, 날 중심은 차체 중심보다 5cm 앞이다. 프로젝트에 사용자 제공값으로 반영된 예초 폭은 0.650m다. 서로 다른 수치의 측정 기준과 GPS 안테나·날 중심 오프셋은 담당자와 실측 확인이 필요하며 기존 계산값은 변경하지 않았다. 인계 자료의 2026-11-05 5×5m 시험은 날 ON·OFF 각각 17/17 구간 완주 기록이며, 면적은 1Hz 위치와 0.70m 폭으로 계산한 추정치다. 현재 웹 AUTO 연동이나 실제 절삭 완료의 검증 결과는 아니다.

PDF 9·13·24쪽에 따르면 당시 `path_follower`는 `boundary.json`의 사각형에서 직접 경로를 만들고 팀원 CPP의 `/planned_path`는 사용하지 않았다. PDF 24쪽은 웹 내보내기와 주행 스크립트가 같은 구역 파일을 덮어쓸 수 있다고 설명한다. 이는 2026-11-09 인계 당시 기록으로, 현재 장비의 파일 소유와 웹 경로 소비 여부는 재확인이 필요하다. PDF 24쪽은 주행과 웹 영상의 카메라 공유 방향을 제시하되 동시 실행·재연결은 미검증으로 적는다.

PDF 3·4·13쪽은 단일 안테나 GPS가 위치만 제공하며 D455의 6축 IMU와 GPS 이동 방향을 조합해 방향을 추정한다고 설명한다. 이 방향은 고정된 GPS 방위각이 아니므로 좌표계와 초기화·정확도를 확인한 뒤 관제 지도에 연결해야 한다. PDF 26쪽은 날 ON 시험의 전체 경계 대비 추정 커버리지를 약 64%로 기록하며, 계획 구역 기준 97.1%와 분모가 다르다.

### 웹 수동 출력 편차 변경과 Jetson 적용

사용자가 웹 수동 방향의 PWM 편차를 기존의 네 배인 최대 ±400으로 변경하기로 했다. 저장소의 수동 시리얼 명령과 패킷 범위를 변경했으며, 실제 속도 4배를 보장하지 않는다. 2026-11-12 Jetson의 별도 배포본에 적용하고 서비스 실행과 MQTT 연결을 확인했다. 현재 서비스 상태와 실제 속도·방향·정지 거리 및 리모컨 우선은 현장 재확인이 필요하다.

### 수동 조작 중 명령 상태 표시 안정화

웹은 수동 방향 누름부터 정지 요청 처리까지 다른 일반 제어 버튼을 일관되게 차단한다. 반복 이동 요청마다 차단 사유가 변하지 않고, 늦은 요청 완료가 다른 요청의 대기 표시를 지우지 않는다. 수동 이동의 일반 진행 상태는 고정 문구를 사용하며 실패·시간 초과와 정지 수신 미확인은 별도 표시한다. 이동 명령 거부의 사유를 구분하되 실제 장비에서 보고된 간헐적 잠금의 원인은 아직 확인하지 못했다. 실제 브라우저 배치·실장비 검증은 별도다.

### 수동 잠금 진단과 영상 3분 유예 — 코드 준비

**2026-11-12 Jetson 적용:** 바퀴·날 격리와 담당자 확인 후 커밋 `7971263`의 관제 클라이언트를 Jetson 서비스에 적용했다. 새 프로세스·MQTT 연결·구독 요청과 대기 중 포트 미점유를 확인했고 수동 상태·세션 단위 시험 12개가 통과했다. 실제 웹 조작 및 원인 표시·물리 정지는 미검증이며 백엔드와 웹 적용은 별도다. 복구 경로는 [Jetson README](../edge/jetson-client/README.md)를 따른다.

Jetson의 `manualLockReason`을 서버 실시간 상태·상태 이벤트와 웹에 전달해 리모컨 개입, 입력 만료, STM32 진단 중단·누적·처리 지연 등을 구분한다. 원인 필드가 없는 구버전은 원인 미확인으로 표시한다. 잠금 해제 조건은 바꾸지 않았다. 명령 대기·오류에는 고정 높이 표시 영역을 두었다.

`frontend/src/features/video/retainedVideoClient.ts`가 영상 연결을 화면 밖에서 보관해 탭 숨김·웹 내부 화면 이동 시 3분 유예하고 복귀 시 예약을 취소한다. 유예 중 연결 실패가 확인되면 복귀 시 재연결을 요청한다. 직접 종료·로봇 전환·로그아웃·권한 상실·브라우저 종료는 즉시 정리한다. 새로고침·브라우저 종료 후 연결 보존은 지원하지 않는다. 장비 배포와 실제 브라우저·네트워크 조건 검증은 별도다.

### 웹 수동 준비와 방향 변경 개선 — PC 코드

수동 준비는 포트를 연 뒤 수신한 최근 STM32 중립 진단과 hold 종료로 판단하며, 리모컨을 일부러 조작한 이력은 요구하지 않는다. 활성·상태 만료·시리얼 오류 시 웹 잠금과 기존 입력 만료는 유지한다. 서버는 정지 발행 성공 후 해당 누름의 데드맨 감시를 종료해 정상 버튼 해제 뒤 불필요한 추가 정지를 방지한다. 다른 누름의 늦은 정지는 현재 감시를 해제하지 않는다. 코드 작성 당시에는 Jetson·운영 서버에 배포하지 않았다. 이후 적용 결과는 아래 갱신 기록을 따른다.

**2026-11-12 Jetson 관제 서비스 갱신:** 사용자가 바퀴·날 격리와 담당자 동행을 확인한 뒤 커밋 `6a2ffa6`을 별도 배포 폴더에 준비하고 관제 서비스를 전환했다. 서비스 실행·MQTT 연결과 명령 구독 요청, 대기 중 시리얼 포트 미점유를 확인했다. 웹 준비·방향 명령·리모컨 우선·물리 정지는 이번에 시험하지 않았다. PC 백엔드 JAR에서 변경된 메서드를 확인했으나 실행 중 프로세스의 해당 코드 적용 여부는 별도 확인 대상이다. 설치·복구 정보는 [Jetson README](../edge/jetson-client/README.md)를 따른다.

### 관제 지도의 GPS 표시 완화

관제 작업 지도는 연속 수신 좌표의 최근 3개 평균을 마커와 화면 세션 경로에 표시한다. 수신 시각 간격이 3초 이상이거나 순서가 어긋나면 평균과 화면 경로를 새로 시작한다. 평균 좌표가 직전 표시값에서 1m 미만 변하면 방향을 표시하지 않는다. 이는 임시 화면 기준이며 GPS 정확도·정지 여부·안전거리 판정이 아니다. 실제 위치보다 늦거나 다를 수 있고, 원본 텔레메트리의 서버 저장과 장비 제어에는 적용하지 않는다. 실장비 정지·주행 비교와 임계값 검증은 남아 있다.

### 2026-11-11 비전 관측 지도 저장·조회 준비

**2026-11-12 사람 위치 표시 준비:** `VisionPersonPointAdapter`는 이미 검증된 WGS84 사람 위치 후보를 반경 1m의 지도 표시용 다각형으로 바꾼다. 현재 외부 수신기나 기존 저장 서비스에 연결되지 않은 내부 코드다. 입력 플래그만으로 센서 시간 정합·보정·위치 정확도를 검증하지 않으며 지도 표시와 CPP에 자동 반영되지 않는다. 팀원의 실제 출력과 좌표 유효성 기준을 확인한 후 연결해야 한다.

**팀원 관측 입력 준비:** `edge/jetson-client/jetson_mower_client/vision_observation.py`는 팀원 노드의 실험용 `0.1-experimental` JSON을 해석해 카메라 위치 후보, 깊이 없음, 잘못된 좌표, 사람 없음과 카메라·비전 시간 초과를 구분한다. 이 코드는 ROS 구독·지도 변환·전송에 연결되지 않았다. `valid_3d`와 검증되지 않은 ROS 촬영 시각만으로 위치 정확도나 센서 간 시간 정합을 보장하지 않는다.

**2026-11-12 웹 연결 확인:** 격리 PostGIS와 실제 인증 HTTP를 사용하는 시험 서버에 내부 관측을 저장하고, Mock을 끈 관제 웹의 실제 네이버 지도에서 현재 영역 2개·오래된 위험·위험 이력 1건과 오버레이 해제를 확인했다. 외부 장비 전송과 실제 좌표 변환·센서 정확도는 미검증이다. 재사용 가능한 격리 시험은 `VisionWebIntegrationTest`이며 상세 조건은 개발 로그를 따른다.

`backend/src/main/java/com/autonomousmower/vision/VisionMapService.java`와 V19가 관측의 부분 겹침·최신 영역 보존, 최초 수신 후 위험 이력 30일 보관과 정리를 제공한다. 조회는 `robots:read`의 GET `/api/robots/{robotId}/vision-map`, 관측 입력은 `control:write`의 POST `/api/robots/{robotId}/vision-map/observations`를 사용한다. `frontend/src/features/map/visionObservations.ts`, `components/VisionMapControls.tsx`와 네이버 지도 오버레이가 분류·5분 경과·위험 이력 페이지를 표시한다. 2026-11-11 격리 DB 시험 이후 11월 16일 듀얼 GPS 입력의 실제 저장·조회 및 사용자 지도 표시 확인까지 진행했다. CPP 반영은 미연결이다. 계약은 [API 문서](api-contract.md#듀얼-gps-비전-관측-입력--2026-11-16), 다음 단계는 로컬 로드맵, 검증 결과는 개발 로그를 따른다.

**관제 대기 설치 갱신: 2026-11-11 07시대 한국 시간.** 현장 격리 확인 후 커밋 `7b4da6d`를 `~/.local/share/mower-control-gateway/releases/7b4da6d/edge/jetson-client/`에 별도 배치했다. `mower-control-gateway.service`는 active·enabled이고 `Linger=yes`이며, 기존 `mower-telemetry.service`는 inactive·disabled다. MQTT 연결·명령 구독 요청과 대기 중 포트 미점유를 확인했다. PC 백엔드는 새 준비 API가 포함된 JAR로 갱신해 health `UP`을 확인했다. 새 서비스의 웹 준비·물리 출력·재부팅은 미검증이다. 설치·복구·줄바꿈 문제와 설정 보존은 [Jetson README](../edge/jetson-client/README.md)의 실제 설치 기록을 따른다. 아래 01시대 관찰은 당시 상태로 보존한다.

**확인 시각: 2026-11-11 01:36 한국 시간.** 아래는 해당 시점에 실제 Jetson을 읽기 전용으로 확인한 기록이다. 파일·서비스·포트 상태는 바뀔 수 있으므로 다른 채팅이나 작업에서 사용하기 전에 다시 확인한다. `~`는 Jetson 로그인 사용자의 홈 디렉터리이며 비밀번호와 토큰은 기록하지 않는다. 전체 변경 이력은 [개발 로그](development-log.md), 다음 작업의 순서와 차단 조건은 Git에서 제외된 로컬 `docs/learning/12-development-roadmap.md`를 따른다.

### 장비의 주요 폴더와 파일

| Jetson 경로 | 역할과 주의할 점 |
|---|---|
| `~/autonomous-mower/` | 관제 프로젝트의 Jetson 쪽 저장소. 확인 당시 HEAD `7cc0fbf`이며 로컬 수정·미추적 파일이 있다. |
| `~/autonomous-mower/edge/jetson-client/` | 상태 전송 및 제어 클라이언트가 들어 있는 경로. 현재 PC 저장소와 동일한 버전이라고 가정하지 않는다. |
| `~/mower_ws/` | 팀의 ROS 2 작업 공간. `src/`의 소스와 `install/`의 실제 실행 환경을 구분한다. |
| `~/mower_ws/src/autonomous-mower/` | 홈 저장소와 별개의 프로젝트 저장소. 확인 당시 HEAD `2923b2b`이며 로컬 변경이 있다. 두 저장소 중 어느 쪽을 운영 갱신할지는 담당자와 확인해야 한다. |
| `~/mower_ws/src/mower_control/launch/mower_full_launch.py` | GPS 등 여러 ROS 노드를 함께 실행하도록 구성한 launch 파일. GPS 확인을 위해 전체 launch를 실행하지 않는다. |
| `~/mower_ws/src/mower_control/mower_control/simple_gps_odom.py` | GPS 기반 위치 추정 관련 팀 코드. 실제 실행 여부와 출력 품질은 별도 확인한다. |
| `~/mower_ws/src/mower_control/mower_control/path_follower.py` | 기존 주행 경로 추종 코드. 현재 경계 처리는 사각형 전제가 있으므로 웹의 임의 다각형을 그대로 적용하지 않는다. |
| `~/mower_ws/src/mower_control/mower_control/cmd_vel_to_stm32.py` | 속도 명령과 STM32 사이의 팀 코드. 다른 시리얼 사용자와 동시에 실행하지 않는다. |
| `~/mower_ws/src/mower_controller/mower_controller/mower_node.py` | 별도의 STM32 브리지 코드. 현재 사용 경로인지는 실행 프로세스로 확인해야 한다. |
| `~/mower_ws/src/mower_vision_bridge/mower_vision_bridge/vision_node.py` | 비전 런타임의 결과를 ROS로 연결하는 코드. 영상 격자를 세계 좌표의 작업 구역 지도로 자동 변환하는 기능이 확인된 것은 아니다. |
| `~/afr_mower_runtime` | 확인 당시 팀 비전 런타임 폴더를 가리키는 심볼릭 링크. 실제 대상과 설정은 사용 전 다시 확인한다. |
| `~/mower_test.sh` | 기존 5×5 시험 주행 스크립트. GPS 실행 외에 프로세스 종료·경계 생성·전체 launch·사용자 입력이 포함되므로 GPS 전용 실행기로 사용하지 않는다. |
| `~/motor_key_test.py` | 팀의 시리얼 방향키 시험 프로그램. 실행하면 STM32를 직접 사용할 수 있으므로 시리얼 소유권과 현장 조건을 확인해야 한다. |
| `~/.local/share/mower-web-trial-20261109/`, `~/.local/share/mower-challenge-trial-20261111/` | 기존 파일을 덮어쓰지 않고 준비했던 수동 제어 시험 사본. 운영 배포본이 아니며 이후 소스 변경이 자동 반영되지 않는다. |

PC 저장소의 `edge/jetson-client/jetson_mower_client/`는 관제용 클라이언트 소스이고, Jetson의 팀 ROS 작업 공간과는 별개다. PC에서 커밋·푸시한 코드가 Jetson에 자동 설치되지는 않는다. 특히 2026-11-11의 ROS 종료 수정은 PC 저장소에 반영했으나 당시 Jetson 제어 서비스에 적용·재시험하지 않았다.

| PC 저장소에서 작성한 코드 | 역할과 적용 범위 |
|---|---|
| `edge/jetson-client/jetson_mower_client/monitor.py`, `telemetry.py` | 상태 전송 전용 모니터와 GPS 등의 텔레메트리 구성. 실제 Jetson의 별도 상태 모니터 코드·설정과 버전을 확인해야 한다. |
| `edge/jetson-client/jetson_mower_client/main.py`, `manual_serial_bridge.py`, `manual_serial_state.py`, `manual_serial_protocol.py` | MQTT 명령 처리와 별도 수동 시리얼 중재·패킷 생성. 실장비 일부 연결 시험은 했으나 실제 PWM·물리 정지는 미검증이다. |
| `edge/jetson-client/jetson_mower_client/manual_challenge.py` | 시계 차이에 영향을 덜 받도록 Jetson의 단조 시간으로 일회용 확인값을 검증한다. 시험용 사본에 적용했으며 영구 운용 배포는 확인되지 않았다. |
| `edge/jetson-client/jetson_mower_client/autonomy.py` | AUTO 프로세스 실행과 상태 관리를 준비한 코드. 실제 주행 준비 확인 및 팀 추종기 연결은 미완료다. |
| `edge/jetson-client/jetson_mower_client/web_work_zone.py`, `web_route_plan.py` | 웹 작업 구역과 예정 경로의 준비·검증에 사용하는 코드. 이 파일 준비가 실제 경로 적용이나 주행 허가를 뜻하지 않는다. |

### 서비스와 센서 확인 지점

| 항목 | 2026-11-11 확인 결과 및 해석 |
|---|---|
| `mower-telemetry.service` | 사용자 systemd의 상태 전송 전용 모니터가 실행 중이었다. MQTT 명령을 처리하거나 시리얼을 제어하는 서비스가 아니다. |
| `mower-camera.service`, `mower-video.service` | 사용자 서비스가 실행 중이었다. 서비스 실행만으로 영상 프레임·웹 재생이 보장되지는 않는다. [영상 흐름](learning/11-jetson-camera-video-flow.md)을 따른다. |
| `mower-gps-manual-20261111.service` | 사용자 요청으로 GPS 전용 NMEA 드라이버를 임시 실행했고 `/fix` 발행자 1개를 확인했다. 재부팅 자동 실행 설정은 아니다. |
| GPS `/dev/ttyCH341USB0`, `/fix` | 확인 당시 드라이버가 포트를 사용했지만 `/fix`의 `status: -1`로 위치를 확보하지 못했다. 포트명은 USB 재연결 시 바뀔 수 있다. RTK 보정용 `str2str` 실행은 확인되지 않았다. |
| STM32 `/dev/ttyACM0` | 확인 당시 포트를 사용하는 프로세스가 없었다. 장치가 보이거나 포트가 비어 있어도 물리 제어가 준비됐다는 뜻은 아니다. |
| `mower-challenge-trial-20261111.service` | 이전 수동 제어 시험의 임시 서비스다. 종료 시 ROS 중복 종료 예외로 failed가 기록됐고 상태 모니터는 복구됐다. 이 기록을 현재 운용 서비스로 취급하지 않는다. |

**추가 관찰: 2026-11-11 01:56 한국 시간.** 하늘이 보이는 곳에서 `/fix` 상태가 일반 수신 `0`으로 바뀌고 웹 지도와 서버의 위치 기록을 확인했다. 사용자 요청으로 기존 팀 스크립트의 설정을 이용해 보정 프로그램만 임시 사용자 서비스 `mower-rtk-correction-20261111.service`로 실행했다. GPS 드라이버와 `str2str`이 같은 GPS 포트를 사용했고 네트워크 연결이 ESTABLISHED였으며 `/fix` 상태는 다섯 차례 `1`이었다. 설치된 NMEA 드라이버에서는 이 상태를 차등 보정 위치로 매핑한다. 보정 데이터의 실제 전달량, RTK Float/FIX와 위치 정확도는 확인되지 않았다. GPS와 보정 서비스 모두 임시 서비스이며 재부팅 자동 실행 설정이 아니다.

**종료 확인: 2026-11-11 02:01 한국 시간.** 사용자가 지도상 위치의 미세한 움직임을 보고 보정 중지를 요청했다. Jetson 연결이 잠시 끊겨 최초 요청의 전달 여부는 확인하지 못했으나 재연결 후 `str2str` 프로세스가 없고 보정 서비스가 비활성임을 확인했다. GPS 드라이버는 계속 실행 중이었다. 중단 후에도 `/fix` 상태가 `1`로 관측돼, 상태값만으로 외부 보정이 지금도 들어오거나 RTK FIX 상태라고 판단하지 않는다. 움직임의 원인과 보정 전후 정확도는 미확인이다.

**추가 확인: 2026-11-11 06:32 한국 시간.** 재부팅 후 사용자의 요청으로 GPS 전용 임시 서비스를 다시 실행해 `/fix` 일반 위치 수신 상태 `0`을 확인했다. RTK 보정은 실행하지 않았다. 별도 시험 환경에서 사용자가 격리 상태로 웹 전진과 손을 놓은 뒤 정지를 확인했고 서버에도 명령·정지 ACK가 기록됐다. 첫 재개 요청 하나는 거부되고 이후 재개는 성공했으며 최초 거부 원인은 확인되지 않았다. 시험 뒤 제어 클라이언트를 종료하고 기존 상태 모니터와 PC 백엔드를 복구했으며 GPS는 계속 켜뒀다. 확인값 왕복 지연, 통신 단절과 계측된 PWM은 검증하지 않았다.

읽기 전용으로 재확인할 때는 Jetson에서 아래 명령을 사용할 수 있다. 토픽 이름만 보이는 것은 발행 중이거나 유효한 GPS 위치라는 뜻이 아니므로 발행자 수와 메시지 상태를 별도로 확인한다.

```bash
systemctl --user --no-pager --plain list-units --type=service --all
source /opt/ros/humble/setup.bash
ros2 topic info /fix -v
fuser -v /dev/ttyACM0 /dev/ttyCH341USB0
```

### 현재까지 확인한 경계와 다음 작업

- 수동 재개·방향 명령·정지의 Jetson ACK와 리모컨 조작 후 웹 버튼 잠금은 바퀴·날 격리 상태에서 확인했다. ACK는 물리 출력이나 정지 확인이 아니다. 확인값 왕복 지연, 통신 단절, 실제 PWM·릴레이와 물리 정지는 미검증이다.
- Jetson GPS는 드라이버 발행과 유효 fix, RTK 보정 수신을 구분한다. 유효 위치 확보 전 GPS 기반 주행 준비가 완료됐다고 판단하지 않는다.
- 웹 다각형 작업 구역·CPP 미리보기와 기존 Jetson의 실제 주행 경로는 아직 연결·일치 검증되지 않았다. 기존 시험 스크립트나 팀 코드의 경계 파일을 임의로 덮어쓰지 않는다.
- 실제 날 회전 신호는 Jetson으로 들어오지 않는다는 팀 확인을 받았다. 예초 폭은 사용자가 확인한 0.650m이며 실제 회전 관측과 안테나·날 중심 오프셋은 별도 확인 대상이다.
- 사용자는 **주행 관련 시험은 반드시 함께 진행**하기로 했다. 현장 담당자와 격리·리모컨 우선·비상 대응을 확인하기 전 주행 또는 시리얼 제어를 시작하지 않는다.

코드 준비와 검증 결과는 [Jetson 클라이언트 안내](../edge/jetson-client/README.md), [수동 조작 흐름](learning/05-manual-control-deadman.md), [개발 로그](development-log.md)를 함께 본다. 과거 기록과 현재 실행 상태가 다를 수 있다.

## 1. 전체 시스템 아키텍처 요약

현재 저장소는 자율주행 예초기 관제 시스템의 로컬 통합 환경을 구성한다.

```text
React Dashboard
  | REST API, STOMP/WebSocket, MediaMTX WHEP
  v
Spring Boot Backend
  | JPA/Flyway/PostGIS
  v
PostgreSQL/PostGIS

Spring Boot Backend
  | MQTT command publish / inbound subscribe
  v
Mosquitto MQTT Broker
  ^
  | telemetry/status/event/ack publish, command subscribe
Jetson Edge Client 또는 Edge Mock Client

RealSense D455
  | ROS 2 raw image
  v
Jetson Video Streamer
  | NVENC H.264 / RTSP
  v
MediaMTX
  | WHEP/WebRTC
  v
React VideoPanel
```

### Frontend

- 위치: `frontend/`
- 기술: React 19, TypeScript, Vite, Zustand, React Router, TanStack Query, 네이버 Maps JavaScript API, STOMP client, Vitest
- 역할:
  - 관리자 로그인 화면과 관제 대시보드 UI 제공
  - 로봇 선택, 지도, 텔레메트리, 작업 구역, 제어 패널, 히스토리, 로그, 영상 패널 표시
  - REST API 호출과 개발 모드 mock 데이터 처리
  - STOMP/WebSocket으로 실제 텔레메트리, 상태, 제어권과 제어 이벤트 반영
  - 백엔드 영상 세션 API와 MediaMTX WHEP를 통한 실제 WebRTC 영상 재생

### Backend

- 위치: `backend/`
- 기술: Spring Boot 3.3.7, Java 21, Spring Security, JPA, Flyway, Hibernate Spatial, PostgreSQL, Paho MQTT, WebSocket/STOMP, JJWT
- 역할:
  - JWT 기반 REST 인증과 RBAC 권한 검증
  - 로봇, 작업 구역, 히스토리, 로그, 제어 REST API 제공
  - PostgreSQL/PostGIS persistence
  - MQTT command bridge와 inbound telemetry/status/event/ack 처리
  - STOMP topic publish
  - 제어권 lock, E-Stop, Deadman timeout, command ack lifecycle 처리

### PostgreSQL/PostGIS

- 위치: `docker-compose.yml`, `backend/src/main/resources/db/migration/`
- 이미지: `postgis/postgis:16-3.4`
- 역할:
  - `robot`, `admin_account`, `work_zone`, `telemetry_log`, `robot_event`, `robot_snapshot`, `command_execution` 저장
  - `work_zone.zone_polygon geometry(Polygon, 4326)`
  - `telemetry_log.location_point geometry(Point, 4326)`
  - PostGIS spatial index 사용

### MQTT Broker

- 위치: `docker-compose.yml`, `docker/mosquitto/mosquitto.conf`
- 이미지: `eclipse-mosquitto:2`
- 기본 포트: `1883`
- 역할:
  - Backend -> Edge command topic 중계
  - Edge -> Backend telemetry/status/event/command ack topic 중계

### Edge Mock Client

- 위치: `tools/edge-mock-client/`
- 기술: Node.js 20+, `mqtt`
- 역할:
  - 실제 장비 없이 로컬 MQTT 통합 테스트 수행
  - command topic 구독
  - telemetry/status/event/ack publish
  - E-Stop, stop, mode command 수신 시 mock 상태 변경

### Jetson Edge Client

- 위치: `edge/jetson-client/`
- 기술: Python 3.10, ROS 2 Humble, Paho MQTT
- 역할:
  - backend command topic 구독과 payload 검증
  - 수동 명령 최신성 검사, QoS 1 중복 억제, 500ms 로컬 deadman 처리
  - `/cmd_vel`, `/mower/set_mode`, `/mower/engine` ROS 2 topic 발행
  - GPS/IMU topic 구독과 telemetry/status/command ACK 발행
- 제한:
  - STM32 USB CDC serial bridge와 attachment 실제 출력은 아직 구현되지 않았다.
  - battery, speed, signal strength 등 일부 telemetry 값은 기본값 또는 후속 구현 대상이다.

### Jetson Camera Scripts

- 위치: `edge/jetson-camera/`
- 기술: Bash, ROS 2 Humble, RealSense ROS, image_transport
- 역할:
  - RealSense D455를 컬러·깊이 640x480, 15fps로 수동 실행
  - RealSense 내부 compressed publisher 대신 별도 JPEG republisher 실행
  - USB, ROS 2 노드, 원본 해상도·주기와 JPEG payload 자동 검증
- 제한:
  - systemd 자동 실행은 아직 구성하지 않았다.
  - Foxglove 화면 확인은 아직 별도 검증이 필요하다.
  - 웹 WebRTC 송출은 `edge/jetson-video/`에서 별도 프로세스로 실행한다.

### STOMP/WebSocket

- Backend:
  - endpoint: `/ws`
  - topic prefix: `/topic`
  - 주요 파일: `backend/src/main/java/com/autonomousmower/config/WebSocketConfig.java`, `backend/src/main/java/com/autonomousmower/realtime/service/RealtimePublisher.java`, `backend/src/main/java/com/autonomousmower/realtime/service/RealtimeTopics.java`
  - JWT CONNECT 인증: `backend/src/main/java/com/autonomousmower/realtime/security/StompJwtAuthenticationInterceptor.java`
- Frontend:
  - 주요 파일: `frontend/src/shared/realtime/stompClient.ts`, `frontend/src/app/providers/RealtimeProvider.tsx`
  - 현재 mock realtime이 켜져 있으면 STOMP client는 실제 연결하지 않고 `mock` 상태로 처리한다.
  - 실제 topic message를 store에 반영하는 부분은 제한적이며 추가 연결 필요.

### MediaMTX WebRTC 영상

- Frontend:
  - `frontend/src/features/video/WebRtcClient.ts`
  - `frontend/src/features/video/WhepClient.ts`
  - `frontend/src/features/video/signalingApi.ts`
  - `frontend/src/features/video/videoStore.ts`
  - `frontend/src/features/video/components/VideoPanel.tsx`
- 기능:
  - 백엔드에서 로봇별 WHEP URL 발급
  - MediaMTX WHEP SDP 교환
  - WHEP resource 종료 시 `DELETE`
  - start/stop/reconnect와 현재 영상 프레임의 수동 JPEG 스냅샷 저장 UI
- Backend:
  - `/api/video/{robotId}/offer|stop|reconnect`
  - `telemetry:read` 권한 검증
  - `/topic/robots/{robotId}/video-status` 상태 발행
- Jetson:
  - `edge/jetson-video/`
  - ROS 2 raw image를 NVENC H.264로 인코딩
  - RTSP로 MediaMTX에 발행
  - MediaMTX WHEP로 브라우저에 전달
  - 새 시청자의 복호화 대기를 줄이도록 I 프레임·IDR 간격을 각각 약 1초로 지정하고 IDR에 SPS/PPS를 포함한다. 전체 연결 시간과 구분한다.
- 실제 검증:
  - RealSense 컬러 원본 640x480, 약 15fps 발행 확인
  - MediaMTX에서 H.264 Baseline 트랙 온라인 확인
  - Chrome WHEP 연결 상태 `connected` 확인
  - 8초 동안 119프레임, 629,869바이트 수신 확인
  - 2026-10-22: 실제 D455 원본 640×480 약 15fps와 Tailscale HTTPS/WHEP의 H.264 재생을 확인했다. 배포 관제 웹에서도 `프레임 수신 중`, 영상 요소 640×480·readyState 4와 재생 시간 증가를 확인했다.
  - 같은 날 웹 중지 후 MediaMTX의 reader·WebRTC 세션·RTSP source와 Jetson 송출 프로세스가 모두 없어지는 것을 확인했다. 카메라 원본과 MediaMTX는 대기 상태로 유지한다.
  - 같은 날 IDR 간격을 약 1초로 지정한 뒤 실제 배포 웹에서 시작 요청부터 프레임 수신 표시까지 3.614초·3.387초·3.332초를 확인했다. 각 측정 사이에 송출을 종료했으며 측정 환경 외의 시작 시간을 보장하지 않는다.
- 제한:
  - 수동 `run-video-demo.sh` 방식은 인코더를 계속 실행한다. 2026-10-22 적용한 전용 설정은 마지막 시청자가 종료하면 인코더·RTSP publisher를 중단한다.
  - 카메라·MediaMTX 사용자 서비스의 자동 시작과 Linger를 등록했지만 실제 전원 재인가 후 복구는 아직 확인하지 않았다.
  - 카메라 실행기는 원본 영상과 `/camera/camera/imu`를 함께 발행한다. 실제 웹 영상 시청 중과 중지 후 모두 IMU 약 200Hz를 확인했다. 현재는 주행과 분리한 영상·센서 시연이며 팀원 주행·비전과의 단일 카메라 공유·중복 기동 처리는 별도 합의가 필요하다.
  - 영상 HTTPS 8443과 미디어 8189는 Tailscale 내부 전용이며 현재 허용된 시청 PC만 읽을 수 있다. 비 Tailscale 기기·TURN·영상 인터넷 공개는 미적용이다. 실행·종료·설정 위치는 [영상 README](../edge/jetson-video/README.md#tailscale-https와-전원-on-자동-실행)를 따른다.
  - 수동 스냅샷은 WebRTC 영상이 연결된 상태에서만 캡처할 수 있다.
  - 2026년 6월 15일 검증에서는 원격 MediaMTX `100.92.7.56:8889`가 응답하지 않아 실제 프레임 캡처 통합 확인은 차단됐다.

## 2. 프론트엔드 기능 목록

### 구조

- 진입점: `frontend/src/main.tsx`
- App 구성:
  - `frontend/src/app/App.tsx`
  - `frontend/src/app/routes.tsx`
  - `frontend/src/app/providers/AuthProvider.tsx`
  - `frontend/src/app/providers/QueryProvider.tsx`
  - `frontend/src/app/providers/RealtimeProvider.tsx`
- 레이아웃:
  - `frontend/src/layout/AppShell.tsx`
  - 헤더, protocol indicators, global E-Stop, profile block, sidebar navigation, robot list, main outlet, status sidebar를 배치한다.
- 공통 UI:
  - `frontend/src/shared/ui/Button.tsx`
  - `frontend/src/shared/ui/Dialog.tsx`
  - `frontend/src/shared/ui/ErrorBoundary.tsx`
  - `frontend/src/shared/ui/PhasePlaceholder.tsx`
- 스타일:
  - `frontend/src/styles.css`
  - `frontend/src/light-theme.css`: 밝은 바탕·녹색 강조색, 장비 요약, 지도·제어 패널 및 작은 화면 배치를 적용한다.

### 인증/Login

주요 파일:

- `frontend/src/pages/LoginPage.tsx`
- `frontend/src/features/auth/api.ts`
- `frontend/src/features/auth/authStore.ts`
- `frontend/src/app/providers/AuthProvider.tsx`
- `frontend/src/app/RequireAuth.tsx`
- `frontend/src/features/auth/types.ts`
- `frontend/src/shared/api/httpClient.ts`

구현 내용:

- `/login` 라우트에서 로그인 폼 제공
- `login()`은 `/api/auth/login`으로 `adminId`, `password` 전송
- 응답의 `user`, `accessToken`을 Zustand auth store에 저장
- 실제 인증 세션은 `sessionStorage`에 저장되어 같은 탭의 새로고침 후 복원
- 보호된 화면은 `RequireAuth`가 인증 상태를 확인하고 미인증 사용자를 `/login`으로 이동
- 보호 API가 401을 반환하면 저장된 세션을 해제
- 개발 환경에서 `VITE_ENABLE_MOCK_AUTH=true`를 명시한 경우에만 Mock 관리자 초기 세션과 `Mock Admin Login`을 허용한다. 운영 빌드에서는 Mock 세션을 자동 생성하거나 저장소에서 복원하지 않는다.
- 로그아웃 시 로봇·텔레메트리·제어·작업 구역·영상 store와 React Query 캐시를 비우고 이전 세션의 늦은 응답을 무시한다.
- 현재 로그인 폼 기본 admin/password 값은 비워져 있다.
- 로그인 화면은 `light-theme.css`의 흰색 패널·진한 글자색과 세로 입력 배치를 사용한다. 입력 높이는 48px이며 아이디 아래에 비밀번호가 표시된다.

주의:

- 실제 admin 계정 seed는 제거되어 있다. 로컬 admin credential은 별도 provision 필요.
- refresh token과 자동 갱신은 구현되지 않았다. 만료된 JWT는 보호 API의 401 응답 시 정리된다.

### RBAC

주요 파일:

- `frontend/src/shared/lib/permissions.ts`
- `frontend/src/features/auth/guards.tsx`
- `frontend/src/features/auth/types.ts`
- 테스트: `frontend/src/shared/lib/permissions.test.ts`

역할:

- role별 permission mapping:
  - `read-only`: `robots:read`, `telemetry:read`, `history:read`, `logs:read`
  - `operator`: read 권한 + `control:write`
  - `supervisor`: operator 권한 + `settings:read`, `control:takeover`
  - `admin`: supervisor와 동일
- `PermissionGate`로 UI 노출 제어
- 제어 API 호출 전 client-side precheck에서도 권한 확인

주의:

- 프론트 RBAC는 UX/사전 차단용이다. 실제 보안은 백엔드 `@PreAuthorize`와 JWT 검증이 담당한다.

### Dashboard/AppShell

주요 파일:

- `frontend/src/layout/AppShell.tsx`
- `frontend/src/app/routes.tsx`

구현 내용:

- `/map`, `/history`, `/logs`, `/settings` route 구성
- sidebar:
  - Map View
  - History
  - Log Viewer
  - Settings
  - Robot List
- header:
  - 앱 타이틀
  - protocol 상태
  - global E-Stop
  - 사용자 표시
- right status area:
  - `TelemetryPanel`
  - `VideoPanel`

- `TelemetryPanel`은 지도 화면의 넓은 화면에서는 지도 옆, 좁은 화면에서는 지도 위에 표시하고 다른 화면에서는 상단에 표시한다. 미수신 상태에서는 안내와 수신 상태를, 수신 후에는 작업 상태·배터리·속도·마지막 수신 요약을 표시한다.

인증:

- `/map`, `/history`, `/logs`, `/settings`는 `RequireAuth` 아래에 구성되어 미인증 접근을 차단한다.

### 네이버 위성 지도

주요 파일:

- `frontend/src/pages/MapViewPage.tsx`
- `frontend/src/features/map/components/MapViewMap.tsx`
- `frontend/src/features/map/components/NaverOperationalMap.tsx`
- `frontend/src/features/map/naverMapsLoader.ts`
- `frontend/src/features/map/mockMapData.ts`
- `frontend/src/features/map/routeGeometry.ts`

구현 내용:

- 네이버 Dynamic Map의 Maps JavaScript API 사용
- `VITE_NAVER_MAP_CLIENT_ID`로 SDK를 비동기 로드하고 `SATELLITE` 지도 유형 사용
- 기본 지도 중심과 `MOWER-01` 샘플 위치: 경도 `127.45455324663685`, 위도 `36.6259428230794`
- 초기 줌 18, 최대 운용 줌 21로 설정하며 작업 지도와 이력 지도에 같은 확대 한도를 적용한다. 확대는 화면 표시 배율을 높이며 위성영상의 원본 해상도나 위치 정확도를 높이지 않는다.
- 작업 구역은 네이버 Polygon 오버레이로 표시
- 샘플 경로를 완료 구간과 예정 구간으로 분리해 서로 다른 Polyline 오버레이로 표시
- 텔레메트리의 명시적인 `dataSource`가 `mock`일 때만 샘플 위치·방향·경로를 표시하며 연결 상태 문자열로 추정하지 않는다.
- 실제 STOMP 연결에서 유효한 GPS 좌표가 수신되면 실제 Marker 표시
- 실제 GPS 좌표를 최대 500개까지 세션 완료 경로로 누적
- 연속된 두 좌표에서 북쪽 기준 진행 방향 계산
- telemetry 위치 변경 시 `panTo`로 지도 중심 이동
- Client ID 누락, SDK 초기화 실패 또는 인증 실패 시 fallback layer를 표시한다. 로딩 후 늦게 전달되는 인증 실패도 지도 준비 상태를 해제하며 실패한 SDK를 성공 상태로 재사용하지 않는다. 고정 경로와 샘플 Marker는 Mock 데이터에서만 표시한다.
- History 화면도 네이버 위성 지도에 과거 경로와 이벤트 위치를 표시

Mock/Skeleton:

- 지도 배경은 네이버 Dynamic Map과 브라우저에 전달되는 Client ID에 의존한다.
- 네이버 콘솔의 Web 서비스 URL에 실제 프론트 Origin을 등록해야 한다.
- Client Secret은 프론트에서 사용하지 않으며 Git 추적 파일에 기록하지 않는다.
- 작업 구역은 실제 조회 또는 명시적 개발 Mock을 사용하며, 예정 경로는 Mock 모드에서만 제공한다.
- 실제 모드의 GPS 미수신 상태에서는 샘플 위치·완료 경로·방향 Marker로 대체하지 않는다.
- 실제 거리, 작업 면적과 커버리지 계산은 구현하지 않았다.
- `VITE_ENABLE_MOCK_WORK_ZONE=false`이면 backend work-zone 조회 결과를 지도에 반영한다.

### 작업 구역 Polygon

Frontend 주요 파일:

- `frontend/src/features/map/components/WorkZoneEditor.tsx`
- `frontend/src/features/map/geojson.ts`
- `frontend/src/features/map/workZoneEditing.ts`
- `frontend/src/features/map/zoneApi.ts`
- `frontend/src/features/map/zoneStore.ts`
- `frontend/src/features/map/types.ts`

Backend 대응:

- `backend/src/main/java/com/autonomousmower/workzone/controller/WorkZoneController.java`
- `backend/src/main/java/com/autonomousmower/workzone/service/WorkZoneService.java`
- `backend/src/main/java/com/autonomousmower/workzone/service/GeoJsonPolygonMapper.java`
- `backend/src/main/resources/db/migration/V2__create_core_domain_tables.sql`
- `backend/src/main/resources/db/migration/V3__add_work_zone_version.sql`

구현 내용:

- Polygon validation:
  - type 확인
  - SRID 4326 payload 변환
  - 좌표 preview
  - validation error 표시
- 지도 클릭으로 로봇별 작업 구역 꼭짓점 추가
- 저장된 Polygon의 꼭짓점을 편집 초안으로 불러와 수정 시작
- 정상 네이버 지도에서 꼭짓점 드래그 이동 지원. fallback 편집은 명시적 개발 작업 구역 Mock에서만 허용
- 편집 취소 시 저장된 Polygon으로 복귀
- 저장된 구역이 있으면 `기존 구역 수정`과 `새 구역 다시 그리기` 액션 분리
- 꼭짓점 3개 이상 선택 시 닫힌 Polygon 미리보기 표시
- 마지막 점 취소, 전체 초기화, 샘플 구역 불러오기 지원
- 지도 오류 시 기존 편집 초안은 유지하지만 실제 모드의 편집·저장은 제한. fallback에는 저장 구역의 좌표 도식만 표시하고 정상 지도 복구 후 편집·저장 가능
- 편집 중인 꼭짓점을 드래그 가능한 Marker로 표시
- 저장 성공 시 편집 결과를 `zoneStore`에 반영
- `VITE_ENABLE_MOCK_WORK_ZONE=true`인 개발 환경에서는 실제 API 호출 대신 mock response 반환
- 실제 모드에서는 GET 응답의 Polygon과 version을 저장소에 반영
- 실제 저장 요청에는 현재 version을 `expectedVersion`으로 전달
- 404 조회 결과는 등록된 작업 구역 없음으로 처리
- 조회·저장 실패 시 사용자용 한국어 메시지를 표시하고 편집 내용을 유지
- 실제 모드에서는 샘플 구역 불러오기 액션을 숨겨 샘플 데이터 저장을 방지
- production 모드에서는 `/api/robots/{robotId}/work-zone` GET/PUT 사용
- backend는 PostGIS `geometry(Polygon, 4326)` 저장 및 version update 지원
- 7-1·7-2 수정 코드: JPA `@Version`과 robot_id 고유 제약으로 동시 수정·최초 생성 충돌을 제한하고 409로 응답한다. 프론트는 편집을 유지하고 명시적 재조회를 안내한다. 2026-09-12 관련 프론트 36개·백엔드 20개 테스트와 빌드·린트가 통과했다. 2026-09-15 격리된 PostgreSQL/PostGIS에서 실제 DB 동시성 2개도 skip 없이 통과했으며, 기존 행 보존과 중복 시 V8 적용 거부를 확인했다. 운영 DB의 데이터·잠금 시간은 미검증이다. 실행 방법과 검증 범위는 [작업 구역 책임 문서](learning/07-work-zone-postgis.md)에 정리했다.
- 실제 로그인 세션의 네이버 지도에서 기존 Polygon 꼭짓점을 이동하고 저장한 뒤 새로고침해 같은 좌표가 재조회되는 것을 확인
- 브라우저 저장 결과가 PostGIS version 증가, SRID 4326과 `ST_IsValid=true`에 반영되는 것을 확인

Mock/Skeleton:

- 개발 모드 저장 결과는 실제 DB에 반영되지 않으며 화면에서 이를 명시한다.
- 실제 API와 PostGIS 기준 최초 저장 version 1, 수정 version 2, 오래된 version 저장 HTTP 400 거부를 확인했다.
- 두 브라우저 세션의 동시 수정 version 충돌 메시지는 사용자 화면에서 추가 검증이 필요하다.

### History

Frontend 주요 파일:

- `frontend/src/pages/HistoryPage.tsx`
- `frontend/src/features/history/api.ts`
- `frontend/src/features/history/mockHistory.ts`
- `frontend/src/features/history/components/HistoryTimeline.tsx`
- `frontend/src/features/history/components/HistoryMap.tsx`
- `frontend/src/features/history/types.ts`

Backend 주요 파일:

- `backend/src/main/java/com/autonomousmower/history/controller/HistoryController.java`
- `backend/src/main/java/com/autonomousmower/history/service/HistoryService.java`
- `backend/src/main/java/com/autonomousmower/telemetry/repository/TelemetryLogRepository.java`
- `backend/src/main/java/com/autonomousmower/telemetry/entity/TelemetryLog.java`

구현 내용:

- Frontend:
  - 개발 환경에서 `VITE_ENABLE_MOCK_HISTORY=true`일 때만 샘플 이력을 사용하고, 그 외에는 빈 결과로 시작한다.
  - 실제 로봇 store를 사용하고 한국 시간 날짜 전체를 UTC ISO Instant 범위로 변환해 `/api/history?robotId=&from=&to=`에 전달한다. 결과 시각도 한국 시간으로 표시한다. 실제·샘플 표시와 로딩·오류·빈 결과를 구분하며 이전 검색·필터·세션의 늦은 응답을 무시한다.
  - timeline과 map 표시 component 존재
- Backend:
  - `history:read` 권한 필요
  - `telemetry_log`를 조회해 좌표 두 개 이상은 GeoJSON LineString, 한 개는 Point로 반환하며 화면은 단일 위치 마커로 표시
  - 현재 distance/coverage는 `null`로 반환하고 화면은 미집계로 표시
  - events는 현재 빈 배열 반환

Mock/Skeleton:

- coverage 계산 미구현
- 작업별 이력의 V12 저장 구조와 내부 `AutonomousRunService`, 읽기 전용 `/api/history/runs`, GPS 3초 구간별 거리·부분 거리와 화면 표시를 PC에서 준비했다. 기존 `/api/history`는 작업 구분 전 기록으로 함께 표시한다. V13과 내부 작업 신호의 spool 연결·원본 보관·24시간 시작 대기·늦은 시작 자동 연결을 PC에서 준비했다. 작업별 실제 GPS 입력은 미연결이며 일반 telemetry에서 작업을 추정 생성하지 않는다.
- `RunSignalPersistence`는 진행 중 작업의 GPS·상태 입력을 새 신호만 반영하며, 시작·종료와 지연 연결은 보존된 원본으로 재조정한다. V14는 기존 좌표를 보존하면서 위치 순번을 추가하고 `AutonomousRun`의 위치 추가 시 전체 삭제·재삽입을 피한다. V23은 작업별 순번과 신호 소유자·충돌 검사에 인덱스를 추가한다. 진행 중인 작업은 기존 경로가 로드되지 않았다면 작업 행을 잠그고 좌표를 직접 추가한다. 기간 조회는 DB에서 작업을 선별하며, 경로 전체를 요청하면 좌표 수에 따라 처리 비용이 늘어난다. [격리 DB 측정과 한계](development-log.md#2026-12-17-gps-저장과-기간-조회-성능-측정)를 참고한다.
- 작업 이력의 로봇 조회는 `RobotRepository`를 직접 사용해 상태·보관 서비스와의 순환 의존성을 제거했다. `RunHistoryApplicationTest`는 서비스 대역 없이 전체 서버 시작·로그인·HTTP 이력 조회를 검사하고, 명시적으로 선택하면 브라우저 확인용 모의 작업을 격리 DB에 보존한다. 재실행 방법은 [로컬 실행·디버깅](learning/09-local-run-debugging.md#작업-이력의-전체-서버-검증과-모의-작업-생성)을 따른다.
- 새 작업 이력은 확인된 시작·종료 이벤트만 표시한다. 기존 오류 이벤트의 작업별 연결은 미구현이다.
- 웹 AUTO가 관리한 r61 세션의 마감 로그는 `mission_upload.py`가 구역·첫 주행 허용 판단·마감 요약을 확인해 서버에 시작·종료와 재생 파일을 등록한다. 실제 위치의 작업별 GPS 입력과 실제 예초 면적 커버리지는 별도 범위다. 설치와 업로드 대상은 [Jetson README](../edge/jetson-client/README.md#r57-백업을-웹에서-재생)를 따른다.
- 웹 저장 작업 구역의 준비 파일은 `edge/jetson-client/jetson_mower_client/web_work_zone.py`와 `scripts/prepare-web-work-zone.sh`로 별도 생성한다. 기존 조회 API 응답의 로봇·버전·다각형을 검증하고 오목한 경계·내부 제외 구역을 보존하며 기존 파일을 덮어쓰지 않는다. 기존 5×5 시험 스크립트는 변경하지 않는다. 실제 주행·비전 지도·AUTO 적용과 연결하지 않았으며 [Jetson README](../edge/jetson-client/README.md#웹-작업-구역의-별도-준비-파일)에 실행·인증·미검증 범위를 기록했다.
- `edge/jetson-client/jetson_mower_client/autonomy.py`는 웹 AUTO 프로세스와 장비 확인 이벤트를 관리한다. 작업 이력 업로더는 마감 로그를 별도 서비스에서 확인한다. 검증·한계는 [Jetson README](../edge/jetson-client/README.md#auto-실행-관리의-pc-준비)를 따른다.

### Logs/Snapshot

Frontend 주요 파일:

- `frontend/src/pages/LogViewerPage.tsx`
- `frontend/src/features/logs/api.ts`
- `frontend/src/features/logs/mockLogs.ts`
- `frontend/src/features/logs/components/LogTimeline.tsx`
- `frontend/src/features/logs/components/RecentEventsPanel.tsx`
- `frontend/src/features/logs/recentEventsStore.ts`
- `frontend/src/features/logs/components/SnapshotViewer.tsx`
- `frontend/src/features/logs/types.ts`

Backend 주요 파일:

- `backend/src/main/java/com/autonomousmower/logs/controller/LogController.java`
- `backend/src/main/java/com/autonomousmower/logs/service/LogService.java`
- `backend/src/main/java/com/autonomousmower/logs/entity/RobotEvent.java`
- `backend/src/main/java/com/autonomousmower/logs/repository/RobotEventRepository.java`
- `backend/src/main/java/com/autonomousmower/logs/controller/SnapshotController.java`
- `backend/src/main/java/com/autonomousmower/logs/service/SnapshotService.java`
- `backend/src/main/java/com/autonomousmower/logs/service/SnapshotFileStorage.java`
- `backend/src/main/java/com/autonomousmower/logs/entity/RobotSnapshot.java`
- `backend/src/main/resources/db/migration/V7__create_robot_snapshot.sql`
- `backend/src/main/resources/db/migration/V5__create_robot_event.sql`

구현 내용:

- Frontend:
  - `VITE_ENABLE_MOCK_LOGS=true`일 때만 mock log 목록 사용
  - 로그 검색 조건을 상단에 배치하고 아래에 이벤트 타임라인과 선택 로그 상세를 표시한다. 타임라인은 날짜 구분·시간·한국어 심각도·메시지 요약을 제공하며 높이를 제한해 목록 내부에서 스크롤한다.
  - 선택 로그 상세에 전체 메시지·발생 시간·로봇·출처·스냅샷을 모으고 원본 JSON은 기본 접힘으로 표시한다. 본문 영역이 좁으면 목록과 상세를 세로로 배치하며 카메라·최근 이벤트는 유지한다.
  - RecentEventsPanel은 실제 모드에서 기존 로그 API로 선택 로봇의 초기 목록을 조회하고 STOMP events를 합쳐 최신 3건을 표시한다.
  - 이벤트 ID 중복을 제거하고 로봇·세션이 바뀐 뒤 도착한 이전 조회 응답을 무시한다. 조회 중 받은 실시간 이벤트는 늦은 초기 목록으로 덮어쓰지 않는다.
  - 로딩·조회 실패·빈 목록·명시적 샘플 모드를 구분한다. 로그아웃 시 최근 이벤트 store를 비우며 기존 Zustand를 사용한다.
  - 현재 WebRTC 영상 프레임을 Canvas에서 JPEG로 캡처하고 multipart로 업로드
  - SnapshotViewer가 인증된 JPEG 응답을 Blob으로 받아 미리보기 표시
- Backend:
  - `/api/logs`
  - `logs:read` 권한 필요
  - robotId, severity, date range, text 필터 지원
  - text 검색어는 message, eventType, source를 대상으로 대소문자 구분 없이 필터링
  - MQTT status/event를 `robot_event`로 저장 후 조회 가능
  - `POST /api/robots/{robotId}/snapshots`로 5MB 이하 JPEG 수동 스냅샷 저장
  - `GET /api/logs/snapshots/{snapshotId}`로 인증된 JPEG 조회
  - JPEG 파일은 `./data/snapshots` 아래에 저장하고 DB에는 메타데이터와 상대 경로 저장
  - 수동 저장 시 `manual-snapshot`, `dashboard`, `info` 이벤트를 생성하고 스냅샷과 연결

제한:

- 오류 발생 시 Jetson이 자동 업로드하는 흐름과 보관 기간 정리는 아직 구현하지 않았다.

### Control ownership

Frontend 주요 파일:

- `frontend/src/features/control/ControlPanel.tsx`
- `frontend/src/features/control/controlApi.ts`
- `frontend/src/features/control/controlStore.ts`
- `frontend/src/features/control/controlSelectors.ts`
- `frontend/src/features/control/types.ts`

Backend 주요 파일:

- `backend/src/main/java/com/autonomousmower/control/controller/ControlController.java`
- `backend/src/main/java/com/autonomousmower/control/service/ControlLockService.java`
- `backend/src/main/java/com/autonomousmower/control/model/ControlStateStore.java`
- `backend/src/main/java/com/autonomousmower/control/model/ControlLockSnapshot.java`

구현 내용:

- Claim control: `POST /api/control/{robotId}/claim`
- Release control: `POST /api/control/{robotId}/release`
- Takeover: `POST /api/control/{robotId}/takeover`
- lock state UI:
  - `none`
  - `requesting`
  - `held`
  - `held-by-other`
  - `expired`
  - `revoked`
- owner, mode, emergency state 표시
- backend는 in-memory `ControlStateStore` 기반 lock state 관리
- lock 변경 시 STOMP `/topic/robots/{robotId}/control-lock` publish

주의:

- control lock state는 현재 DB persistence가 아니라 backend process memory 기반이다.
- 로봇 상세 API의 `control`은 `telemetry:read` 권한이 있으면 이 서버 상태를 반환하며 권한이 없으면 `null`이다. 장비의 물리 실행 확인을 의미하지 않는다.
- 다중 backend instance 환경에서는 분산 lock 또는 DB/Redis 기반 state가 필요하다.

### E-Stop

Frontend 주요 파일:

- `frontend/src/features/control/EmergencyStopButton.tsx`
- `frontend/src/features/control/controlApi.ts`
- `frontend/src/features/control/controlSelectors.ts`

Backend 주요 파일:

- `backend/src/main/java/com/autonomousmower/control/service/EmergencyStopService.java`
- `backend/src/main/java/com/autonomousmower/control/controller/ControlController.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttCommandPublisher.java`

구현 내용:

- Header global E-Stop button 제공
- confirm dialog 후 `/api/control/{robotId}/estop` 호출
- active emergency 상태 표시
- reset endpoint: `/api/control/{robotId}/reset-after-emergency`
- E-Stop은 backend에서 MQTT `mowers/{robotId}/commands/estop`으로 publish
- E-Stop command QoS는 1
- reset은 backend state reset 중심이며 Jetson 실제 reset contract는 미구현/확인 필요

작업 8-2 제어권 보완(2026-09-15): 일반 명령·반납의 실제 lockVersion 전달·검사, 로봇별 소유권 확인과 발행 호출의 원자성, 오래된 HTTP·STOMP 제어권 응답 무시를 추가했다. 작업 8 통합 검증에서 프론트 55개·백엔드 55개와 빌드·린트가 통과했다. 실제 명령 발행은 하지 않았다. 상세 보장 범위와 한계는 [제어권 책임 문서](learning/04-control-lock-flow.md)를 따른다.

### Manual Joystick

2026-11-11 구현·설치: `수동 조작 재개`에서 `manual-prepare`를 요청하고 준비 완료 후 새 일회용 확인값으로 재개한다. 준비 중 방향 입력 잠금·취소·제어권 버전 변경과 늦은 완료 폐기를 제공한다. `ManualSerialSession`은 명시적인 준비 때만 포트를 열며, 새 중립 진단과 hold 종료 및 준비/재개 만료를 적용한다. `scripts/run-control-gateway.sh`와 `systemd/mower-control-gateway.service`가 상태 전송·명령 수신 대기를 제공한다. 장비의 별도 배포 폴더에 설치하고 서비스 시작·자동 실행·MQTT 연결·대기 중 포트 미점유를 확인했으며, 새 서비스의 웹 재개·물리 동작과 재부팅 시험은 미수행이다. 실행·복구는 [Jetson README](../edge/jetson-client/README.md), 계약은 [API 계약](api-contract.md#수동-시리얼-조작-재개와-입력-식별자-개발-중), 다음 단계는 [로드맵](learning/12-development-roadmap.md)을 따른다.

Frontend 주요 파일:

- `frontend/src/features/control/ManualJoystick.tsx`
- `frontend/src/features/control/DeadmanSwitch.ts`
- `frontend/src/features/control/controlApi.ts`

Backend 주요 파일:

- `backend/src/main/java/com/autonomousmower/control/service/ControlCommandService.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttCommandPublisher.java`

구현 내용:

- 방향 버튼:
  - `forward`
  - `left`
  - `stop`
  - `right`
  - `reverse`
- 누르는 동안 100ms마다 최신 입력 전송. 이동 HTTP 한 개만 진행하며 중간 입력 큐를 만들지 않음
- pointer up/cancel/capture 상실·비활성화·로봇 전환·해제 시 반복 중단 및 기존 로봇 stop 시도
- 작업 8 조이스틱 회귀 테스트는 제어권·ACK와 통합 검증을 완료함(프론트 55개·백엔드 55개, 가짜 전송 계층)
- blur/pagehide/beforeunload/visibility hidden 시 stop 시도
- command payload preview 표시
- backend manual command는 MQTT `mowers/{robotId}/commands/manual` QoS 0으로 publish

주의:

- docs MQTT contract는 manual direction 예시로 `backward`를 사용하지만 frontend type은 `reverse`를 사용한다. Jetson 구현 전 정합성 확인 필요.

### Deadman switch

Frontend:

- `frontend/src/features/control/DeadmanSwitch.ts`
- `frontend/src/features/control/ManualJoystick.tsx`
- 기존 500ms `DeadmanSwitch` 유틸리티는 보존돼 있으나 현재 조이스틱에서 사용하지 않음
- 조이스틱은 입력 반복 수명과 중단 이벤트를 관리하며 백엔드 데드맨은 유지함

Backend:

- `backend/src/main/java/com/autonomousmower/control/service/DeadmanService.java`
- scheduled fixed rate: 100ms
- timeout: 500ms
- timeout 발생 시 system stop MQTT command publish
- `ControlEventPublisher.publishSyntheticStop()` 호출

주의:

- 브라우저 lifecycle stop은 보장되지 않기 때문에 backend/edge fail-safe가 더 중요하다.
- 실제 STM32 PWM neutral fail-safe는 이 저장소에 미구현이다.

### WebRTC VideoPanel

주요 파일:

- `frontend/src/features/video/components/VideoPanel.tsx`
- `frontend/src/features/video/WebRtcClient.ts`
- `frontend/src/features/video/WhepClient.ts`
- `frontend/src/features/video/videoOperation.ts`
- `frontend/src/features/video/signalingApi.ts`
- `frontend/src/features/video/videoStore.ts`
- `frontend/src/features/video/types.ts`

구현 내용:

- `Start Stream`, `Stop Stream`, `Reconnect`, `Snapshot` 버튼
- telemetry 권한 필요
- default quality policy:
  - min 15fps
  - 640x480
  - max 500kbps
- 실제 영상 연결:
  - 백엔드 `/api/video/{robotId}/offer`에서 WHEP URL과 세션 ID 발급
  - `WhepClient`가 MediaMTX에 SDP offer를 전송하고 H.264 WebRTC stream 수신
  - 시그널링 10초, WHEP 연결 준비 전체 10초 제한과 AbortSignal 취소 처리
  - 중지·취소 시 로컬 트랙·PeerConnection·영상 요소를 즉시 정리하고 WHEP DELETE와 백엔드 stop을 각 10초 제한으로 별도 시도
  - 연결 시도·로봇·로그인 세션을 구분해 늦은 응답과 이벤트가 새 연결을 덮지 않도록 처리
  - 재연결 시 새 영상 세션과 WHEP 연결 생성, 로봇 전환 시 이전 클라이언트와 영상 요소 정리
  - 실제 PeerConnection 연결과 영상 프레임 수신을 구분하며 프레임 콜백·타이머로 수신 대기·수신 중·3초 이상 중단을 표시
- mock signalling:
  - `VITE_ENABLE_MOCK_VIDEO=true`이면 mock 영상 세션 사용
- snapshot은 연결된 `<video>` 현재 프레임을 JPEG로 캡처해 백엔드에 저장

제한:

- 수동 송출은 계속 실행되며, Tailscale 전용 온디맨드 구성에서는 마지막 시청자의 종료 후 Jetson 인코더·RTSP publisher도 종료한다. 카메라 ROS 원본 발행은 유지한다.
- 영상 품질 정책 값은 세션 상태에 표시되지만 네트워크 상태에 따른 자동 품질 조정은 구현되지 않았다.
- ICE는 MediaMTX의 WHEP 구현을 사용하며 별도 trickle ICE API는 제공하지 않는다.
- 원격 MediaMTX가 연결되지 않으면 영상 프레임이 없어 스냅샷 버튼이 비활성화된다.
- 원격 정리는 응답 유실·네트워크 실패·세션 식별자 미수신 시 완료를 보장하지 않는다. 로컬 종료는 원격 응답과 독립적으로 처리한다.

### API client/proxy/mock 처리

주요 파일:

- `frontend/src/shared/api/httpClient.ts`
- `frontend/src/shared/api/errors.ts`
- `frontend/src/shared/config/env.ts`
- `frontend/vite.config.mjs`

구현 내용:

- `httpClient`가 auth token을 Authorization Bearer로 첨부
- `env.ts`에서 Vite env 읽음:
  - `VITE_API_BASE_URL`
  - `VITE_WSS_URL`
  - `VITE_WEBRTC_SIGNALING_URL`
  - `VITE_ENABLE_MOCK_AUTH`
  - `VITE_ENABLE_MOCK_CONTROL`
  - `VITE_ENABLE_MOCK_ROBOTS`
  - `VITE_ENABLE_MOCK_REALTIME`
  - `VITE_ENABLE_MOCK_VIDEO`
- 모든 프론트 Mock은 `import.meta.env.DEV`와 해당 `VITE_ENABLE_MOCK_*=true`가 모두 충족돼야 사용한다. 미설정·false 및 운영 빌드는 실제 모드다. 이력은 `VITE_ENABLE_MOCK_HISTORY`로 구분한다.
- robot/telemetry store는 빈 상태로 시작한다. `RobotDataProvider` 조회 실패는 목록 오류로 표시하고 샘플로 대체하지 않는다. 목록에서 선택 로봇이 사라지면 첫 유효 로봇 또는 선택 없음으로 전환한다.
- `RealtimeProvider`가 명시적 개발 Mock에서만 샘플 텔레메트리를 채운다. 실제 모드에서는 수신 전까지 텔레메트리 대기 상태를 표시한다.

Mock 처리 예:

- `frontend/src/features/robots/api.ts`
- `frontend/src/features/history/api.ts`
- `frontend/src/features/logs/api.ts`
- `frontend/src/features/control/controlApi.ts`
- `frontend/src/features/video/signalingApi.ts`
- `frontend/src/features/map/zoneApi.ts`

### 테스트

Frontend test files:

- `frontend/src/shared/lib/permissions.test.ts`
- `frontend/src/features/control/controlSelectors.test.ts`
- `frontend/src/features/control/DeadmanSwitch.test.ts`
- `frontend/src/features/control/controlApi.test.ts`
- `frontend/src/features/video/videoStore.test.ts`
- `frontend/src/features/video/WebRtcClient.test.ts`
- `frontend/src/features/video/WhepClient.test.ts`
- setup: `frontend/src/test/setupTests.ts`
- helper stores: `frontend/src/test/testStores.ts`
- runner wrapper: `frontend/scripts/run-vitest.mjs`

명령:

```powershell
cd frontend
npm run test
npm run build
```

## 3. 백엔드 기능 목록

### Spring Boot 구조

주요 entry/config:

- `backend/src/main/java/com/autonomousmower/AutonomousMowerApplication.java`
- `backend/src/main/java/com/autonomousmower/config/SecurityConfig.java`
- `backend/src/main/java/com/autonomousmower/config/WebSocketConfig.java`
- `backend/src/main/java/com/autonomousmower/config/MqttConfig.java`
- `backend/src/main/java/com/autonomousmower/config/ClockConfig.java`
- `backend/src/main/resources/application.yml`
- build: `backend/build.gradle`

주요 package:

- `auth`: login, JWT, RBAC principal/permission
- `robot`: robot 목록/조회
- `workzone`: PostGIS Polygon 작업 구역
- `telemetry`: telemetry log entity/repository
- `history`: telemetry 기반 history 조회
- `logs`: robot event 조회
- `control`: control lock, command, E-Stop, deadman, command execution
- `mqtt`: MQTT transport, topic, inbound/outbound bridge
- `realtime`: STOMP topic publish/security
- `video`: WHEP 영상 세션 발급, 중지, 재연결과 상태 발행
- `common`: API response/error/exception

### JWT/RBAC

주요 파일:

- `backend/src/main/java/com/autonomousmower/config/SecurityConfig.java`
- `backend/src/main/java/com/autonomousmower/auth/security/JwtTokenProvider.java`
- `backend/src/main/java/com/autonomousmower/auth/security/JwtAuthenticationFilter.java`
- `backend/src/main/java/com/autonomousmower/auth/security/SecurityUser.java`
- `backend/src/main/java/com/autonomousmower/auth/security/RoleName.java`
- `backend/src/main/java/com/autonomousmower/auth/security/Permission.java`
- `backend/src/main/java/com/autonomousmower/auth/service/AuthService.java`
- `backend/src/main/java/com/autonomousmower/auth/controller/AuthController.java`

구현 내용:

- stateless session
- `/api/auth/login`, `/api/health`, actuator health/info, `/ws/**`는 HTTP security에서 permit
- 나머지 REST API는 authenticated 필요
- method security: `@EnableMethodSecurity`, `@PreAuthorize`
- JWT claim:
  - subject: admin id
  - name
  - role
  - permissions
- JWT secret은 `JWT_SECRET` 환경변수 필수
- password는 BCrypt 검증

주의:

- 현재 committed migration에는 admin seed가 없다. `admin_account` provision 방식은 별도 필요하다.

### REST API

구현 controller:

- Auth:
  - `POST /api/auth/login`
  - `GET /api/auth/me`
  - `backend/src/main/java/com/autonomousmower/auth/controller/AuthController.java`
- Robot:
  - `GET /api/robots`
  - `GET /api/robots/{robotId}`
  - `backend/src/main/java/com/autonomousmower/robot/controller/RobotController.java`
- Work Zone:
  - `GET /api/robots/{robotId}/work-zone`
  - `PUT /api/robots/{robotId}/work-zone`
  - `backend/src/main/java/com/autonomousmower/workzone/controller/WorkZoneController.java`
- History:
  - `GET /api/history?robotId=&from=&to=`
  - `backend/src/main/java/com/autonomousmower/history/controller/HistoryController.java`
- Logs:
  - `GET /api/logs?robotId=&from=&to=&severity=`
  - `backend/src/main/java/com/autonomousmower/logs/controller/LogController.java`
- Control:
  - `POST /api/control/{robotId}/claim`
  - `POST /api/control/{robotId}/release`
  - `POST /api/control/{robotId}/takeover`
  - `POST /api/control/{robotId}/manual`
  - `POST /api/control/{robotId}/mode`
  - `POST /api/control/{robotId}/stop`
  - `POST /api/control/{robotId}/attachment`
  - `POST /api/control/{robotId}/estop`
  - `POST /api/control/{robotId}/reset-after-emergency`
  - `backend/src/main/java/com/autonomousmower/control/controller/ControlController.java`
- Video:
  - `POST /api/video/{robotId}/offer`
  - `POST /api/video/{robotId}/stop`
  - `POST /api/video/{robotId}/reconnect`
  - `backend/src/main/java/com/autonomousmower/video/controller/VideoController.java`
- Health:
  - `backend/src/main/java/com/autonomousmower/health/HealthController.java`
- Mock realtime:
  - `backend/src/main/java/com/autonomousmower/realtime/controller/MockRealtimeController.java`

공통 응답:

- `backend/src/main/java/com/autonomousmower/common/api/ApiResponse.java`
- `backend/src/main/java/com/autonomousmower/common/api/ApiError.java`
- `backend/src/main/java/com/autonomousmower/common/exception/GlobalExceptionHandler.java`

### PostGIS Entity/Repository/Flyway

Migrations:

- `V1__enable_postgis.sql`: PostGIS extension 활성화
- `V2__create_core_domain_tables.sql`: `admin_account`, `robot`, `work_zone`, `telemetry_log`
- `V3__add_work_zone_version.sql`: work zone version/update timestamp
- `V4__seed_local_integration_data.sql`: 현재 `MOWER-01` robot만 seed
- `V5__create_robot_event.sql`: logs/event persistence
- `V6__create_command_execution.sql`: command ack lifecycle persistence

Entities:

- `backend/src/main/java/com/autonomousmower/auth/entity/Admin.java`
- `backend/src/main/java/com/autonomousmower/robot/entity/Robot.java`
- `backend/src/main/java/com/autonomousmower/workzone/entity/WorkZone.java`
- `backend/src/main/java/com/autonomousmower/telemetry/entity/TelemetryLog.java`
- `backend/src/main/java/com/autonomousmower/logs/entity/RobotEvent.java`
- `backend/src/main/java/com/autonomousmower/control/entity/CommandExecution.java`

Repositories:

- `AdminRepository`
- `RobotRepository`
- `WorkZoneRepository`
- `TelemetryLogRepository`
- `RobotEventRepository`
- `CommandExecutionRepository`

### History/Logs persistence

Telemetry persistence:

- MQTT telemetry inbound -> `MqttInboundHandler.handleTelemetry()`
- `TelemetryRegistration`에서 활성 로봇을 확인한다. DB 조회 장애 시 마지막 확인 후 5분 미만인 목록을 사용한다.
- `TelemetrySpool`은 MQTT 수신 시각과 메시지를 로컬 SQLite에 보관하고 별도 작업자가 PostgreSQL에 순서대로 기록한다. V11은 오류 원문, 재저장 식별자와 오류 관측 상태를 추가한다.
- DB -> `telemetry_log`
- STOMP publish -> `/topic/robots/{robotId}/telemetry`
- 전체 Jetson 클라이언트가 보낸 실행 식별자로 관측한 비상 정지 발생·해제는 기존 로그와 최근 이벤트에서 조회한다. 상태 전용·구버전 메시지는 오류 해제 근거로 사용하지 않는다. [등록·보존·복구 기준](learning/03-telemetry-flow.md#4-백엔드-처리)
- `TelemetryReceptionService`: 서버 수신 시각과 Edge 샘플 시각을 분리하고 로봇별 never-seen·normal·delayed 상태를 관리한다. 3초 이상 미수신 전이·복구를 status로 전달하고 이벤트를 한 번씩 기록한다.
- `useTelemetryReception`: 브라우저 메시지 중단 시에도 타이머로 지연 표시를 갱신한다. 수신 상태는 서버 프로세스 메모리에 보관하며 실제 장비 정지 기능과 별개다.

Status/event persistence:

- status inbound -> 이전과 상태 필드가 달라진 경우에만 `robot_event`에 `status-update` event 저장
- event inbound -> `robot_event` 저장
- logs 조회 -> `/api/logs`

History:

- `telemetry_log`를 시간순 조회해 GeoJSON LineString 생성
- route distance/coverage/events는 현재 제한 구현

### WebSocket/STOMP

주요 파일:

- `backend/src/main/java/com/autonomousmower/config/WebSocketConfig.java`
- `backend/src/main/java/com/autonomousmower/realtime/security/StompJwtAuthenticationInterceptor.java`
- `backend/src/main/java/com/autonomousmower/realtime/service/RealtimePublisher.java`
- `backend/src/main/java/com/autonomousmower/realtime/service/RealtimeTopics.java`

Topic:

- `/topic/robots/{robotId}/telemetry`
- `/topic/robots/{robotId}/status`
- `/topic/robots/{robotId}/events`
- `/topic/robots/{robotId}/control-lock`
- `/topic/robots/{robotId}/control-events`
- `/topic/robots/{robotId}/video-status`

인증/권한:

- STOMP CONNECT에서 `Authorization: Bearer <token>` 필요
- 위 로봇 토픽 6개만 인증된 사용자의 `telemetry:read` 권한으로 SUBSCRIBE 가능하며, 와일드카드와 나머지 목적지는 거부
- `/topic/**`와 `/app/**`를 포함한 클라이언트 SEND는 모두 거부하며 서버 발행은 유지

주의:

- HTTP security는 `/ws/**`를 permit하지만 STOMP inbound interceptor에서 CONNECT 인증을 수행한다.
- `/ws`의 브라우저 Origin은 REST와 같은 `APP_ALLOWED_ORIGINS` 허용 목록으로 제한한다. 기본 주소는 localhost·127.0.0.1의 5173 포트이며 다른 포트와 배포 주소는 명시적으로 추가한다.
- frontend의 실제 STOMP message store 반영은 추가 구현 필요.

### Control Lock

주요 파일:

- `ControlController.java`
- `ControlLockService.java`
- `ControlStateStore.java`
- `ControlLockSnapshot.java`
- `ControlRealtimeMapper.java`
- `ControlResponseFactory.java`

구현 내용:

- claim/release/takeover
- owner 검증
- lock state snapshot
- STOMP control-lock publish
- command response 생성

제약:

- in-memory store이다.
- process restart 시 control state는 사라진다.
- multi-instance 대응은 미구현이다.

### E-Stop

주요 파일:

- `EmergencyStopService.java`
- `MqttCommandPublisher.java`
- `ControlEventPublisher.java`

구현 내용:

- E-Stop active state 적용
- normal command 차단은 `state.requireNotEmergency()`로 일부 service에서 수행
- MQTT `commands/estop` QoS 1 publish
- reset-after-emergency로 backend state idle 복구
- reset 후 이전 command 자동 재개 없음

확인 필요:

- reset command를 edge/Jetson으로 전달하는 contract는 현재 미구현이다.

### Deadman timeout

주요 파일:

- `DeadmanService.java`

구현 내용:

- manual/stop command 기록
- 500ms timeout 기준
- 100ms 주기 scheduled evaluation
- timeout 시 system stop MQTT publish
- synthetic control event publish

주의:

- Jetson Edge Client의 500ms 로컬 timeout은 구현되어 있다.
- STM32 자체 TTL enforcement와 drive PWM 중립 복귀는 아직 구현 및 실장 검증이 필요하다.

### MQTT bridge

주요 파일:

- `backend/src/main/java/com/autonomousmower/config/MqttConfig.java`
- `backend/src/main/java/com/autonomousmower/mqtt/config/MqttBridgeProperties.java`
- `backend/src/main/java/com/autonomousmower/mqtt/transport/MqttTransport.java`
- `backend/src/main/java/com/autonomousmower/mqtt/transport/PahoMqttTransport.java`
- `backend/src/main/java/com/autonomousmower/mqtt/transport/NoopMqttTransport.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttTopicResolver.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttCommandPublisher.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttInboundSubscriber.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttInboundHandler.java`
- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttInboundPersistenceService.java`

환경:

- `MQTT_ENABLED=false`이면 Noop transport 사용
- `MQTT_ENABLED=true`이면 Paho MQTT 사용
- broker URL 기본: `tcp://localhost:1883`

Outbound command topics:

- `mowers/{robotId}/commands/manual`
- `mowers/{robotId}/commands/stop`
- `mowers/{robotId}/commands/estop`
- `mowers/{robotId}/commands/mode`
- `mowers/{robotId}/commands/attachment`

Inbound topics:

- `mowers/+/telemetry`
- `mowers/+/status`
- `mowers/+/events`
- `mowers/+/commands/ack`

### Command ACK lifecycle

주요 파일:

- `CommandExecutionService.java`
- `CommandExecution.java`
- `CommandExecutionStatus.java`
- `CommandExecutionRepository.java`
- `V6__create_command_execution.sql`
- `MqttCommandAckPayload.java`

구현 내용:

- 발행 전 별도 트랜잭션으로 `PREPARED` 추적 등록, 발행 호출 성공 시 아직 PREPARED이면 `SENT`로 변경
- 직렬화·발행 예외는 `FAILED / publish-failed`로 표현하며 호출자에게 전파함
- ack 수신 시 status mapping:
  - `accepted`, `acked` -> `ACKED`
  - `executing` -> `EXECUTING`
  - `executed`, `completed` -> `COMPLETED`
  - `rejected`, `failed` -> `FAILED`
  - timeout variants -> `TIMED_OUT`
- 5초 timeout scheduler는 오래된 `SENT`만 `TIMED_OUT` 처리하며 ACKED를 완료 미응답만으로 실패 처리하지 않음
- 저장된 명령과 ACK 로봇 일치 검사, 행 잠금·전이 검사로 중복·역순 응답을 무시함
- UI는 MQTT 발행·장비 수신·실행 중·완료 응답을 구분함. 자세한 한계는 [ACK 책임 문서](learning/08-mqtt-ack-lifecycle.md)를 따름
- control-events STOMP topic publish

2026-10-06 제어·ACK·구역 저장 PC 통합 검증을 완료했다. 실제 HTTP·전용 MQTT·PostgreSQL·STOMP 경로는 `tools/edge-mock-client/src/verify-control.cjs`, 실제 ACK 행 잠금 경쟁은 `CommandExecutionConcurrencyTest`, V9 뒤 V8 적용·데이터 보존은 `WorkZoneMigrationOrderTest`로 확인한다. 기본 제어 화면의 ACK·명령 오류도 개발 상세 밖에 표시한다. 재실행·완료 기준은 [로드맵](learning/12-development-roadmap.md), 결과·수치는 [개발 로그](development-log.md)를 따른다. 하드웨어와 다중 서버 제어권은 검증하지 않았다.

고도화 필요:

- idempotency duplicate handling은 DB index만 있고 실제 재사용/중복 응답 정책은 제한적이다.
- edge ack sequence를 실제 Jetson/STM32 확인 상태와 연결해야 한다.

### 환경변수/보안 설정

주요 파일:

- `.env.example`
- `backend/src/main/resources/application.yml`
- `docker-compose.yml`
- `README.md`

Backend env:

- `SERVER_PORT`
- `SPRING_DATASOURCE_URL`
- `SPRING_DATASOURCE_USERNAME`
- `SPRING_DATASOURCE_PASSWORD`
- `JWT_SECRET`
- `JWT_EXPIRATION`
- `APP_ALLOWED_ORIGINS`
- `MQTT_ENABLED`
- `MQTT_BROKER_URL`
- `MQTT_USERNAME`
- `MQTT_PASSWORD`
- `MQTT_CLIENT_ID`
- `MQTT_CA_CERT_PATH`
- `VIDEO_WHEP_BASE_URL`

보안 상태:

- `.env`는 `.gitignore` 대상
- JWT secret은 runtime env 필수
- committed admin password seed 없음
- 공개 문서의 자격 증명 예시는 `<DB_USERNAME>`, `<DB_PASSWORD>`, `<JWT_SECRET>` placeholder를 사용한다.
- `WebOriginProperties`가 REST와 WebSocket의 명시적인 HTTP/HTTPS Origin 목록을 공유한다. 경로·자격 증명·와일드카드·빈 목록은 시작 시 거부한다. `SecurityConfig`는 `/api/**`의 GET·POST·PUT·PATCH·OPTIONS와 Authorization·Content-Type 헤더를 허용하고 JWT·RBAC 검사를 유지한다.
- `docker-compose.yml`은 PostgreSQL의 호스트 바인딩을 `127.0.0.1`로 제한한다. 3-A에서는 설정만 준비했으며 실행 중인 컨테이너 재생성·바인딩 적용은 하지 않았다.
- `frontend/vercel.json`은 Vercel의 SPA 직접 접속·새로고침 경로를 처리한다. 실제 Vercel 배포와 외부 동작은 확인 필요다. 환경변수와 실행 설정은 [README](../README.md#vercel-프론트와-pc-백엔드의-접속-설정)를 따른다.
- 3-B-1에서는 Java `MqttConfig`·Node `mqtt-tls.cjs`·Python `mqtt_edge.py`에 선택적 CA 신뢰와 TLS 1.2 이상·호스트명 검증을 준비했다. `docker-compose.mqtt-security.yml`, `docker/mosquitto/mosquitto-security-test.conf`, `tools/mqtt-security/prepare.ps1`은 인증·로봇별 ACL을 검사하는 별도 loopback 브로커 구성이다. 실제 접속·거부 검사를 PC에서 통과했으며 루트 개발용 설정 파일에는 익명 접속 기본값이 남아 있다. 실행 방법과 검증 한계는 [README](../README.md#mqtt-인증acltls의-격리-검증)를 따른다.
- 2026-10-20의 3-B-2 PC 적용에서는 `docker-compose.pc-demo.yml`·`mosquitto-pc-demo.conf`·`tools/pc-demo/start.ps1`로 기존 DB 볼륨을 보존하면서 DB5432·API8080·MQTT TLS18883을 loopback에 제한했다. 실제 실행은 백엔드 계정만 허용하는 TLS 브로커를 사용하며, 루트 개발 Compose의 평문·익명 설정은 별도로 남아 있다. 재실행은 [README](../README.md#pc-시연-환경-재실행)를 따른다. 이후 `tools/pc-demo/funnel.ps1`로 웹 백엔드만 공개했고 실제 Stop·Start와 공개 중계 경로의 HTTPS·WSS 13개 검사를 통과했다. 외부 기기의 Vercel 브라우저와 실제 Jetson 검증은 남아 있다.
- 2026-10-21에는 PC Chrome의 고정 Production 도메인에서 실제 로그인·등록 로봇 조회·네이버 위성지도·HTTPS/WSS 연결 표시를 확인했다. 개별 배포 도메인은 허용 Origin과 달라 CORS 사전 요청이 403으로 거부됐다. 외부 휴대폰·실제 Jetson·텔레메트리 수신과 물리 동작은 미검증이다.
- 같은 날 Jetson SSH 읽기 점검과 대상 수정·설정 7개 파일의 비공개 백업을 완료했다. 실제 로봇 ID는 DB의 활성 ID와 일치하지만 Jetson의 예전 평문 MQTT 설정은 PC의 loopback TLS 브로커와 연결 조건이 다르다. 기본 ROS 도메인에는 센서·제어 노드와 `/fix`가 보이지 않았으며 실제 상태 수신은 미검증이다. 장비에는 홈·ROS 작업공간의 서로 다른 저장소와 두 STM32 모드 토픽 계약이 있다. 핵심 12개 파일 중 TLS 관련 2개를 갱신한 PC 후보본 단위 검사 22개는 통과했으나 장비 코드는 교체하지 않았다. 실제 점검 범위와 검증 한계는 [개발 로그](development-log.md)의 같은 날짜 기록을 따른다.
- 이후 승인된 3단계에서 장비 파일·설정 백업 후 TLS 관련 두 파일과 실제 장비 접속 설정·CA를 적용하고 로컬 Git 제외·파일 600 권한을 확인했다. `tools/pc-demo/mqtt.ps1`으로 기존 loopback TLS를 Tailscale Serve TCP 18883에 전달하고 Funnel 443은 보존한다. 장비 계정은 자기 telemetry·status 발행만 허용한다. 실제 Jetson TLS 1.3 접속·정상 전달·인증서/계정 거부·다른 로봇 및 event 권한 거부와 장비 단위 6개를 확인했고 DB 지문을 보존했다. 상시 ROS 클라이언트·실제 상태 수신·물리 동작은 검증하지 않았다. 실행·종료 경계는 [README](../README.md#jetson의-tailscale-전용-mqtt-접속)를 따른다.
- 센서별 미수신 코드에서는 측정 필드를 nullable로 확장하고 V10으로 기존 위치·배터리·요약 상태 열의 NOT NULL만 해제한다. Jetson의 기본 숫자 발행을 없애고 유효 GPS·소프트웨어 상태만 전달하며, 웹은 미수신과 실제 0을 구분한다. 위치 없는 기록은 경로에서 제외하고 모드 미수신은 제어·긴급 정지를 바꾸지 않는다. 전용 DB·PC 코드·로컬 화면 검증 대상이며 현재 운영 DB·서버·Vercel·Jetson 적용 완료를 뜻하지 않는다. 구체적인 결과는 [개발 로그](development-log.md)를 따른다.
- 이후 PC 백엔드의 V10 적용을 확인하고 Jetson 상태 전용 `monitor.py`·독립 경로 실행기·사용자 systemd 서비스를 적용했다. 실제 장비의 MQTT TLS 상태 전송·DB NULL 저장·배포 웹 정상 수신과 서비스 중단 시 지연·재시작 시 수신 복구를 확인했다. PC와 실제 Jetson에서 관련 32개 검사가 통과했으며 상태 전용 노드의 ROS 제어 publisher와 시리얼·영상 장치 접근이 없었다. 전원 ON 자동 실행은 enabled·Linger=yes로 등록했지만 실제 전원 재인가·GPS·배터리·속도·작업 상태·물리 동작은 검증하지 않았다. 실행·종료 방법은 [Jetson README](../edge/jetson-client/README.md#상태-전송-전용-실행과-전원-on-자동-시작)를 따른다.
- `tools/pc-demo/stop.ps1`은 Funnel 공개를 먼저 해제하고 실행 기록과 신원이 일치하는 백엔드만 종료한다. DB·MQTT는 유지하고 이미 종료된 상태의 재실행을 지원한다. `stop.test.ps1`의 모의 검사 10개가 PowerShell 5.1·7에서 각각 통과했고 실제 종료·재종료·재기동을 확인했다. 사용 순서는 [README](../README.md#pc-시연-환경-재실행)를 따른다.

Production 확인 필요:

- HTTPS/WSS/TLS termination
- MQTTS/TLS
- 실제 배포 Origin을 설정한 뒤 HTTPS/WSS 경유 CORS·Origin 제한 검증
- real secret 관리
- admin credential provision 절차

### 테스트

Backend test files:

- domain/repository:
  - `DomainEntityTest.java`
  - `RepositoryContractTest.java`
- auth/security:
  - `AuthControllerTest.java`
  - `AuthServiceTest.java`
  - `SecurityAccessTest.java`
  - `StompJwtAuthenticationInterceptorTest.java`
- control:
  - `ControlSafetyServiceTest.java`
  - `ControlControllerSecurityTest.java`
  - `CommandExecutionServiceTest.java`
- mqtt:
  - `MqttTopicResolverTest.java`
  - `MqttInboundPersistenceServiceTest.java`
  - `MqttBridgeServiceTest.java`
- history/logs:
  - `HistoryServiceTest.java`
  - `LogServiceTest.java`
- realtime:
  - `RealtimePublisherTest.java`
- work zone:
  - `GeoJsonPolygonMapperTest.java`
- common/health:
  - `ApiResponseTest.java`
  - `HealthControllerTest.java`
  - `BackendPhase4ControllerTest.java`
- video:
  - `VideoControllerSecurityTest.java`
  - `VideoSessionServiceTest.java`

명령:

```powershell
cd backend
.\gradlew.bat test
```

## 4. MQTT/Edge Mock 기능 목록

### Topic 구조

문서:

- `docs/mqtt-topic-contract.md`

Backend topic resolver:

- `backend/src/main/java/com/autonomousmower/mqtt/service/MqttTopicResolver.java`

Edge Mock topic 정의:

- `tools/edge-mock-client/src/index.js`

Backend -> Edge:

- `mowers/{robotId}/commands/manual` QoS 0
- `mowers/{robotId}/commands/stop` QoS 1
- `mowers/{robotId}/commands/estop` QoS 1
- `mowers/{robotId}/commands/mode` QoS 1
- `mowers/{robotId}/commands/attachment` QoS 1

Edge -> Backend:

- `mowers/{robotId}/telemetry` QoS 1
- `mowers/{robotId}/status` QoS 1
- `mowers/{robotId}/events` QoS 1
- `mowers/{robotId}/commands/ack` QoS 1

### command 수신

Edge Mock:

- command topics subscribe:
  - manual QoS 0
  - mode/attachment/stop/estop QoS 1
- command 수신 시 JSON log 출력
- estop 수신 시 `emergency=true`, `lastMode="emergency"`
- stop 수신 시 emergency가 아니면 `lastMode="idle"`
- manual 수신 시 emergency가 아니면 `lastMode="manual"`
- mode 수신 시 emergency가 아니면 payload mode 반영

### telemetry/status/event publish

Edge Mock:

- telemetry:
  - 기본 1000ms 간격
  - latitude/longitude tick 증가
  - battery 감소 mock
  - emergency 상태면 `errorState="emergency-stop-active"`
- status:
  - 기본 3000ms 간격
  - emergency 상태면 degraded/emergency
- event:
  - 기본 15000ms 간격
  - `job-event`, `obstacle-detected`, `communication-lost`, `sensor-fault`, `estop` mock

Backend:

- telemetry persist + STOMP publish
- status persist as robot event + STOMP status publish
- event persist + STOMP event publish

### ack publish

Edge Mock:

- command payload가 object이고 commandId가 있으면 ack publish
- topic: `mowers/{robotId}/commands/ack`
- QoS: 1
- status: `accepted`
- edgeNodeId: mock client id
- receivedAt/ackedAt 현재 시간

Backend:

- ack 수신 후 `command_execution` update
- control-events STOMP publish
- unknown commandId ack는 warning 후 무시

### QoS 정책

현재 구현:

- manual command: QoS 0
- stop: QoS 1
- estop: QoS 1
- mode: QoS 1
- attachment: QoS 1
- telemetry/status/event/ack inbound: QoS 1

정책 근거:

- manual joystick은 stale queue 방지를 위해 best effort/latest-wins
- stop/E-Stop은 안전 명령이므로 at-least-once

## 5. 실행 방법 요약

### Docker Compose

```powershell
docker compose up -d postgres mosquitto
docker compose ps
```

확인:

```powershell
docker compose logs -f postgres
docker compose logs -f mosquitto
```

종료:

```powershell
docker compose down
```

볼륨까지 삭제:

```powershell
docker compose down -v
```

### Backend

```powershell
cd backend

$env:SERVER_PORT="8080"
$env:SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5432/mower"
$env:SPRING_DATASOURCE_USERNAME="<DB_USERNAME>"
$env:SPRING_DATASOURCE_PASSWORD="<DB_PASSWORD>"
$env:JWT_SECRET="<JWT_SECRET>"
$env:MQTT_ENABLED="true"
$env:MQTT_BROKER_URL="tcp://localhost:1883"

.\gradlew.bat bootRun
```

주의:

- 현재 committed migration은 admin 계정을 seed하지 않는다.
- 로그인 테스트 전 `admin_account`에 BCrypt password hash를 가진 계정을 별도 provision해야 한다.

### Frontend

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

접속:

```text
http://localhost:5173/login
```

### Edge Mock

```powershell
cd tools\edge-mock-client

npm install
$env:MQTT_BROKER_URL="mqtt://localhost:1883"
$env:ROBOT_ID="<ROBOT_ID>"
npm start
```

## 6. 현재 실제로 동작 확인된 것

README와 현재 구현 기준으로 확인 가능한 local integration flow:

- Frontend -> Backend REST API 호출 구조
- Backend -> MQTT command publish 구조
- MQTT Broker -> Edge Mock command delivery
- Edge Mock -> MQTT telemetry/status/event/ack publish
- Backend MQTT inbound subscribe/persistence/STOMP publish 구조

기능별 상태:

- Login:
  - Backend `/api/auth/login` 구현됨
  - Frontend login form/API 구현됨
  - 단, admin 계정 provision 필요
- Claim Control:
  - Frontend button/API 구현됨
  - Backend endpoint/service 구현됨
  - STOMP control-lock publish 구현됨
- Manual command:
  - Frontend joystick 구현됨
  - Backend REST -> MQTT manual QoS 0 구현됨
  - Edge Mock command 수신/ack 구현됨
- Stop command:
  - Frontend pointer up/deadman/lifecycle stop 시도 구현됨
  - Backend REST -> MQTT stop QoS 1 구현됨
  - Edge Mock stop 수신/ack 구현됨
- E-Stop:
  - Frontend confirm button 구현됨
  - Backend REST -> MQTT estop QoS 1 구현됨
  - Edge Mock emergency state 변경/ack 구현됨
- WebRTC 영상:
  - Jetson RealSense 640x480 약 15fps 원본 발행 확인
  - NVENC H.264 -> MediaMTX RTSP publish 확인
  - Backend 영상 세션 API와 video-status STOMP 발행 구현
  - Frontend WHEP 수신과 Chrome WebRTC 연결 확인
- Telemetry persistence:
  - Edge Mock telemetry publish
  - Backend `MqttInboundPersistenceService.persistTelemetry()`
  - DB `telemetry_log`
- History/Logs 조회:
  - History는 `telemetry_log` 기반 route 조회 구현
  - Logs는 `robot_event` 기반 조회 구현

최근 검증 명령:

- `.\gradlew.bat test` 통과
- `.\gradlew.bat test --tests "com.autonomousmower.video.*"` 통과
- `npm run test`: 39개 테스트 통과
- `npm run build` 통과
- `python -m unittest discover -s edge\jetson-video\tests -v`: 5개 테스트 통과
- `npm run build`에서 Vite chunk size warning은 발생하지만 build 실패는 아님

## 7. 아직 mock/skeleton/TODO인 것

### 계정·권한 설정 구현과 후속 범위

- `frontend/src/pages/SettingsPage.tsx`와 `features/accounts/`는 내 계정·본인 비밀번호 변경, admin 전용 검색·생성·역할·활성 상태·재설정·감사 조회를 실제 API로 처리한다. `ChangePasswordPage.tsx`는 임시 비밀번호 사용자를 관제 진입 전 변경 절차로 연결한다. 샘플 인증에서는 실제 계정 쓰기를 차단한다.
- `backend/.../account/`의 `AccountController`, `AccountService`, `AccountAuditRepository`는 고정 역할·expectedVersion·마지막 관리자·자기 권한 하향·제어권 보유 검사를 수행한다. 계정과 감사는 하나의 트랜잭션으로 저장한다. 신규 ID 최대 20자·새 비밀번호 최소 10자이며 기존 계정 ID·해시를 유지한다.
- V9는 계정 상태와 DB 관리 잠금·감사 테이블을 추가한다. `JwtTokenProvider`는 DB의 최신 상태를 확인하고 `AccountWebSocketSessions`는 커밋 후 연결 종료·송신 차단을 수행한다. 단일 서버의 계정 변경과 제어권 취득은 `AccountSessionCoordinator`로 조정한다. 실제 PostgreSQL 동시 변경·감사 롤백과 API·WebSocket·브라우저 검증을 완료했다. 기존 JWT는 배포 후 재로그인이 필요하다.
- 사용자 정의 역할·계정 삭제·초대·복구·조직별 장비 권한, 최초 관리자 자동 등록·감사 삭제, 다중 서버 제어권 공유는 후속 범위다. [API 계약](api-contract.md#7-계정권한-설정--2026-10-05)과 [작업 순서·완료 기준](learning/12-development-roadmap.md#pc-백엔드-통합-검증과-계정-설정--2026년-10월-5일)을 따른다.
- 같은 날 프론트 Mock을 끈 전용 PC 환경에서 실제 로그인·장비 조회·상태 갱신·구역 저장·이력·로그를 확인했다. 상태의 원천은 PC MQTT 시뮬레이터이며 Jetson/STM32 실기 검증을 의미하지 않는다. [작업 시점의 증거](development-log.md)를 참조한다.

### Jetson client 후속 범위

- Phase 1 구현됨: `edge/jetson-client/`
- MQTT command 구독, ROS 2 주행·안전 출력, ACK, telemetry/status 발행, 중복 억제, stale manual 차단, 로컬 deadman을 제공한다.
- STM32 serial bridge, attachment 실제 출력, 완전한 센서 telemetry 계산은 후속 구현이 필요하다.
- 실제 장비가 없는 로컬 통합 테스트에는 `tools/edge-mock-client/`를 계속 사용한다.

### STM32 serial bridge

- 미구현
- `docs/mqtt-topic-contract.md`에 draft line protocol만 있음
- 실제 UART framing/checksum/CRC/ACK/timeout 구현 필요

### WebRTC 영상 후속 범위

- 실제 media source, MediaMTX WHEP와 NVENC H.264 송출은 구현 및 장비 검증을 완료했다.
- 후속 구현:
  - 2026-10-22 적용한 마지막 시청자 종료·온디맨드 재기동의 장시간 안정성 확인
  - 등록된 카메라·MediaMTX systemd 서비스의 실제 전원 재인가 후 복구 확인
  - 실제 fps, bitrate, 해상도와 오류 상태 수집
  - 네트워크 상태별 해상도, fps와 bitrate 자동 조정
  - 적용된 Tailscale HTTPS 외에 비 Tailscale 시청이 필요할 때 별도 인증·중계·TURN 경로 검토
  - Jetson 오류 이벤트의 자동 Snapshot 업로드와 보관 정책

### 실제 센서/GPS/IMU

- Jetson Edge Client는 GPS `/fix`와 IMU `/camera/imu` topic을 구독한다.
- GPS 수신값은 telemetry의 위도와 경도에 반영한다.
- IMU 기반 자세·속도 계산과 battery/signal 등 전체 telemetry 센서 연동은 아직 구현되지 않았다.
- Edge Mock 경로에서는 좌표와 상태를 synthetic publish한다.

### production 보안 설정

- 3-A 준비 완료: REST CORS와 WebSocket Origin 공통 허용 목록, 잘못된 Origin 설정 거부, DB loopback 바인딩 설정, Vercel SPA 경로 처리. 관련 백엔드 120개와 프론트 빌드·린트, Compose 정적 검사를 통과했다. 설정 파일과 테스트 결과이며 실행 중인 서비스·외부 접속의 적용 증거는 아니다.
- 3-B-1 준비 완료: 별도 로컬 TLS 브로커에서 Node 보안 검사 34개, Python 25개, Java 신규 9개를 확인했다. 인증·ACL·CA 검증은 격리 테스트 환경의 결과이며 아래 운영 보안 적용 항목은 남아 있다.
- 3-B-2 PC 적용 완료: 기존 계정 로그인·CORS·실제 STOMP·MQTT TLS/ACL 20개를 통과했고 기존 DB 내용 보존과 loopback 바인딩을 확인했다. Jetson 계정·Tailscale 리스너, 외부 HTTPS/WSS와 전원 OFF 연결 표시는 확인 필요다.
- 미구현/확인 필요:
  - HTTPS/WSS
  - MQTTS/TLS
  - 실제 배포 주소의 CORS·WebSocket Origin 및 외부 브라우저 검증
  - secret manager
  - admin credential bootstrap/provision
  - broker auth/TLS
  - token rotation

### command ack 고도화

- 일부 구현:
  - `command_execution` 저장
  - ack 수신/timeout 처리
  - control-events publish
- 고도화 필요:
  - idempotency duplicate replay policy
  - edge accepted/executing/executed/failed sequence 확정
  - STM32 ack와 command completion 연결
  - stale manual command rejection reason 처리

### 다중 인스턴스 대응

- 미구현/확인 필요
- 현재 in-memory:
  - `ControlStateStore`
  - Deadman tracked robot set
- 다중 backend instance에서는 DB/Redis/distributed lock 또는 단일 safety authority 필요
- 관련 문서: `docs/backend-phase6-safety-notes.md`

### 추가 확인 필요

- Frontend route-level auth guard
- Work zone map drawing/editing UX
- Snapshot 자동 업로드와 장기 보관 정책
- History distance/coverage/event aggregation
- MQTT contract의 `reverse` vs `backward` direction 정합성

## 8. 기능 시연 우선순위

시연까지 남은 기간에는 내부 구조 고도화보다 관람자가 화면에서 즉시 확인할 수 있는 흐름을 우선한다.

1. 실제 영상 재생 안정화
   - `run-video-demo.sh` 한 명령으로 카메라, MediaMTX와 송출기를 순서대로 실행하고 함께 종료하도록 구현했다.
   - `Start Stream`, `Stop Stream`, `Reconnect`를 반복해도 영상이 복구되는지 확인한다.
   - 영상 연결 실패 원인을 UI에 한국어로 표시한다.
2. 실시간 로봇 상태 시각화
   - 실제 Jetson telemetry와 status가 지도 위치, 배터리, 모드, 연결 상태에 즉시 반영되는지 검증한다.
   - 시연 중 값이 정지하면 명확한 통신 지연 또는 연결 끊김 상태를 표시한다.
3. 수동 주행과 긴급 정지 시연
   - 제어권 획득, 방향 제어, 데드맨 정지와 긴급 정지(E-Stop)가 화면과 실기체에서 같은 상태로 보이게 한다.
   - 긴급 정지 해제 후 재개 절차를 시연 전에 확정한다.
4. 지도와 주행 이력 시각화
   - 실제 위치 경로를 지도에 표시하고 시연 종료 후 History 화면에서 같은 이동 경로를 조회한다.
   - 현재 `0`으로 표시되는 거리와 커버리지 값은 실제 계산하거나 시연 화면에서 오해되지 않도록 구분한다.
5. 이벤트와 스냅샷
   - 장애물 또는 긴급 정지 이벤트가 Log Viewer에 즉시 나타나도록 한다.
   - 수동 스냅샷 저장·조회는 구현됐으며, Jetson 오류 이벤트 자동 업로드를 후속 연결한다.

시연 이후로 미뤄도 되는 항목은 다중 백엔드 인스턴스, secret manager, 외부 인터넷용 TURN, 완전한 자동 화질 조정과 STM32 serial protocol 고도화다. 다만 긴급 정지와 데드맨 스위치처럼 실기체 안전에 직접 관련된 기능은 시연 범위에서도 생략하지 않는다.

상세한 다음 작업 순서, 실행 명령, 완료 기준과 차단 조건은 로컬 인계용 문서 `docs/learning/12-development-roadmap.md`에서 관리한다. 이 파일은 private note로 Git 추적에서 제외되므로, 인벤토리에는 현재 구현 상태와 시연 우선순위 요약만 유지한다.

## 9. GitHub 공유 전 주의사항

### 커밋 금지

- `.env`
- `.env.local`
- `.env.*.local`
- 실제 secret/token/password/private key/credential
- `node_modules/`
- `dist/`
- `build/`
- `.gradle/`
- runtime logs

현재 `.gitignore` 관련 항목:

- `.env`
- `.env.local`
- `.env.*.local`
- `!.env.example`
- `node_modules/`
- `**/node_modules/`
- `dist/`
- `**/dist/`
- `.gradle/`
- `**/.gradle/`
- `build/`
- `**/build/`
- `*.log`
- `**/integration-*.log`

### Secret 관리

- `.env.example`은 placeholder/example 전용이다.
- 실제 `JWT_SECRET`, DB password, MQTT password는 `.env` 또는 배포 환경 secret으로 관리한다.
- 현재 backend `application.yml`은 `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET`을 runtime env에서 요구한다.
- committed migration에 실제 admin password hash를 넣지 않는다.

### 공유 전 확인 명령

```powershell
git status --short
git status --short --ignored frontend/node_modules tools/edge-mock-client/node_modules frontend/dist frontend/build backend/build dist build node_modules
git ls-files -- node_modules dist build frontend/node_modules frontend/dist frontend/build backend/build tools/edge-mock-client/node_modules
```

민감 문자열 검색:

```powershell
rg -n -i "\.env|secret|password|token|jwt|key|credential" --glob "!**/node_modules/**" --glob "!**/dist/**" --glob "!**/build/**"
rg -n "(ghp_|github_pat_|sk-[A-Za-z0-9]|AKIA[0-9A-Z]{16}|-----BEGIN|xox[baprs]-|eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)" --glob "!**/node_modules/**" --glob "!**/dist/**" --glob "!**/build/**"
```

테스트/빌드:

```powershell
cd backend
.\gradlew.bat test
```

```powershell
cd frontend
npm run test
npm run build
```

Edge Mock 최소 실행 확인:

```powershell
docker compose up -d postgres mosquitto
cd tools\edge-mock-client
npm start
```

## 10. 문서 인벤토리

기존 문서:

- `SRS.md`: 프로젝트 요구사항 원문. 현재 파일은 일부 환경에서 인코딩이 깨져 보일 수 있다.
- `docs/api-contract.md`: REST/STOMP/WebRTC contract 초안. 일부 항목은 추정 계약 또는 미구현 skeleton을 포함한다.
- `docs/backend-masterplan.md`: backend 설계/계획 문서. 일부 예시는 placeholder 값이다.
- `docs/backend-phase6-safety-notes.md`: safety authority, lock/deadman 관련 주의사항.
- `docs/development-log.md`: 개발 로그.
- `docs/frontend-masterplan.md`: frontend 설계/계획 문서.
- `docs/mqtt-topic-contract.md`: MQTT topic/payload/QoS contract. Edge Mock과 Backend 구현 기준.
- `docs/task-breakdown.md`: 작업 분해 문서.

이 문서:

- `docs/project-inventory.md`: 현재 코드 기준 기능 인벤토리와 온보딩 요약.

## 2026-09-23 오프라인 CPP 모듈 반입

- `edge/mower-navigation/src/mower_map`: 받은 GPS 경계 기반 C++ 경로 생성 소스와 테스트를 반입했다. 웹 미리보기는 아래 구현으로 연결했으며 ROS 주행·STM32 연결은 없다.
- `edge/mower-navigation/scripts/verify_offline.py`: 장비 없이 g++로 빌드하고 두 C++ 테스트 및 CLI 정밀도 테스트를 실행한다.
- 2026-11-07 다각형 연결 보완: 오목한 외곽과 내부 제외 고리를 유지하고 경계를 가로지르지 않는 인접 격자로 연결한다. 연결 불가능한 영역은 실패로 처리한다. 사용자 제공 HD-7000W 길이 1.150m·폭 1.030m와 예초 폭 0.650m를 적용했으며 높이 0.600m도 제원에 보존한다. 장착 오프셋·추가 안전 여유·실제 회전·위치 오차와 실제 장애물 대응은 미검증이므로 실기체 주행용 완성 경로로 취급하지 않는다.
- 실행 방법은 모듈 README, 후속 순서와 차단 조건은 `docs/learning/12-development-roadmap.md`의 2026-09-23 절을 참고한다.

## 2026-09-23 CPP 예정 경로 웹 미리보기

- 서버: `workzone/controller/CppPreviewController`, `service/CppPreviewService`, `service/CppProcessRunner`, `dto/CppPreview*`. 기존 저장 구역 조회와 버전을 활용해 제한된 C++ 프로세스를 실행한다.
- 웹: `frontend/src/features/map/cppPreview.ts`, `components/CppPreviewControls.tsx`, 기존 `MapViewMap`·`NaverOperationalMap`. 명시적 생성, 시작·끝·순서·방향, 대체 좌표 도식 및 오래된 응답 제거를 구현했다.
- C++가 차체 외접원 반경 약 0.772m로 연속 경로 여유를 검사하고 예초 줄 간격을 0.65m 이하로 계산한다. 웹 기본 격자는 0.2m, 웹·API 허용 범위는 0.2~0.65m다. 서버가 CLI 결과의 경로선 전체를 저장 다각형으로 재검사해 이탈·경계 접촉을 거부한다. 외곽과 내부 고리의 닫는 점 제외 총 500점 제한을 적용한다.
- 미구현/미검증: 결과 영속화, 다른 사용자의 구역 변경 실시간 통지, 실제 주행, 실기체의 경로 추종 안전성과 커버리지 보장. 실제 DB와 네이버 실 SDK를 포함한 전체 연결 검증은 별도다.
- 실행·제약·검증 범위는 [작업 구역 흐름](learning/07-work-zone-postgis.md#cpp-예정-경로-미리보기), 계약은 [API 문서](api-contract.md)를 따른다.


## 2026-11-07 확인한 경로의 보관과 Jetson 파일 준비

`RoutePlanService`와 V15 `route_plan`은 웹에서 생성·표시한 경로와 같은 원문을 구역 ID·버전·경로 ID·SHA-256과 함께 보관한다. 기존 CPP 컨트롤러에 `/plans` 생성·조회 API를 추가했으며 웹은 구역·선택·편집·실패에 따라 준비용 ID를 해제한다. `edge/jetson-client/jetson_mower_client/web_route_plan.py`는 인증된 조회 또는 오프라인 응답에서 원문을 검증하고 별도 파일에 보존한다. 실행 방법과 상태의 의미는 [Jetson README](../edge/jetson-client/README.md#웹에서-확인한-예정-경로의-준비)를 따른다.

격리 PostgreSQL에서 새 테이블의 저장·조회·서비스 재생성·로봇과 구역 버전 거부를 확인했다. 준비 프로그램의 파일 준비 보고·웹 조회는 아래 후속 구현을 따른다. AUTO 경로 ID 연결·실제 추종기·장비 인증 운영·보관 기간과 실기체 검증은 남아 있다. 구역 조회와 C++ 생성은 신규 저장 서비스 검사에서 대역을 사용했으며 실제 장비 연결 결과는 아니다.


## 2026-11-07 경로 파일 준비 보고·조회

기존 HTTPS `control:write`로 준비 프로그램의 보고를 받고 `robots:read`로 조회한다. V16에 최초 서버 수신 시각·인증 계정을 기록하며 경로 해시·현재 구역 버전을 확인한다. `web_route_report.py`는 준비 파일을 재검증하고 최신 서버 원문을 확인한 뒤 보고하며 재시도해도 파일과 최초 수신 기록을 유지한다. 웹 미리보기 패널에서 해당 경로의 보고를 명시적으로 조회하고 미수신·실패·수신과 한국 시각을 표시한다.

장비 전용 인증·현재 파일 존재·장비 연결·주행 준비를 증명하는 상태가 아니며 AUTO에는 사용하지 않는다. 실행 방법은 Jetson README를 따른다. 실제 장비·HTTPS·브라우저·배포는 미검증이며 AUTO 경로 연결과 실행 직전/중 변경 정책은 후속 범위다.


## 2026-11-07 날 관측과 예초 추정 면적의 내부 준비

2026-11-13 사용자는 가솔린 엔진의 날 상태를 자동 수신할 수 없어 관제 날 제어를 제외하고, 운전자가 날 구동 확인 버튼을 누른 시점부터 예초 구역을 추정하기로 했다. 현재 코드는 기존 날 관측 기반 내부 준비 상태이며 버튼과 새 집계 방식은 미구현이다. 후속 결정과 작업은 [로드맵](learning/12-development-roadmap.md)을 따른다.

`BladeObservation`은 실제 회전·전원·확인 불가 출처와 ON/OFF/UNKNOWN·측정 시각을 구분한다. V17과 `MowingAreaService`는 고정한 보관 경로의 구역과 관측을 저장하며 `MowingAreaEstimator`는 상태 전환·3초 만료와 GPS 끊김을 반영해 폭 0.650m의 중복 제거·구역 절단 면적을 계산한다. 작업 이력의 별도 mowingEstimate와 웹의 예초 추정 면적·추정 커버리지·부분 집계·출처 표시를 연결했다.

실제 센서 입력과 작업-경로 연결 어댑터가 없으므로 현재 실제 작업은 미집계다. 구동 명령 수락을 날 상태로 사용하지 않으며 제어 명령·실제 장비·기존 5×5는 변경하지 않았다. 팀원에게 확인할 신호·주기·측정 시각·배선/펌웨어·장착 보정 항목은 Jetson README, 입력·계산 계약은 API 문서를 따른다. 실제 절삭 완료와 재경로 생성 반영은 미구현·미검증이다.


## 2026-11-08 이동 가능 범위·진입 경로와 AUTO 차단

V18과 WorkZone.travelPolygon, 공유 version, 이동 가능 범위 저장 API와 포함 검사를 추가했다. 웹은 두 영역을 선택 편집하고 이동 가능 범위·진입 경로를 주황색으로 표시한다. C++는 start/goal 연결을 지원하며 서버 보관본과 Jetson 준비기에서 두 경로·연결·경계를 보존/검사한다. start는 검토용 입력이다.

웹 AUTO는 확인한 경로 ID를 전달하고 서버는 현재 버전을 재검사한다. 실제 준비 어댑터가 없어 AUTO를 409로 거부하며 구동 MQTT는 발행하지 않는다. mission.py에 정지 확인 후 최신 경로 재생성과 명시적 재확인·AUTO 재시작의 내부 상태 계약을 추가했다. 상태 계약을 실제 저장 이벤트·중단 명령·정지 신호에 연결하는 운영 어댑터는 미구현이다. 실제 장비 동작·장애물·회전·자동 진입과 현장 검증·배포는 남아 있다. 상세 계약은 API 문서와 Jetson README를 따른다.
## 2026-11-09 웹 수동 시리얼 연결 준비

방향 버튼의 재개 요청과 누름 식별자, Jetson의 별도 시리얼 패킷·중재 코드를 추가했다. 직전 실제 장비에서 리모컨 상태 진단 문장이 주기적으로 수신되는 것은 확인했지만, 리모컨 개입을 직접 관찰하거나 실제 명령을 보내지는 않았다. 새 코드는 기본 비활성이며 실장비·웹 종단 검증과 배포는 미완료다. 상세 입력 및 한계는 [API 계약](api-contract.md#수동-시리얼-조작-재개와-입력-식별자-개발-중)과 [Jetson 안내](../edge/jetson-client/README.md#웹-수동-시리얼-연결-준비)를 따른다.


## 2026-11-09 수동 조작 시험 적용 상태

2026-11-11 기준 웹·서버·Jetson 코드에 수동 재개·이동을 위한 일회용 확인값을 연결했다. Jetson은 자신의 단조 시계로 확인값의 경과 시간을 검사하고 로봇·조작자·제어권·누름 및 이동 값을 결합한다. 이전 클라이언트의 확인값 없는 명령은 기존 시각 검사로 처리한다. 격리된 시험에서 재개·방향·정지 ACK와 리모컨 개입 시 웹 잠금을 확인했으나 영구 배포와 통신 단절·물리 출력 검증은 미완료다. 계약은 [API](api-contract.md)와 [MQTT](mqtt-topic-contract.md) 문서를 따른다.

같은 날 MQTT 수신 실패 로그에서 메시지 원문과 예외 본문을 제거했다. 관련 회귀 시험과 제한은 [개발 로그](development-log.md#2026-11-11--mqtt-수신-오류-로그-보호)를 따른다.

2026-11-11 Jetson 시험 서비스 종료 시 ROS 중복 종료와 실행기의 종료 예외가 확인돼 제어 클라이언트의 정리 경로를 보완했다. 격리된 Jetson 시험에서 종료 후 상태 모니터 복구와 시리얼 포트 해제를 확인했고 기존 예외 traceback은 재발하지 않았다. 다만 종료 로그에 이미 종료된 ROS 컨텍스트에 로그를 발행하지 못했다는 메시지가 남았으며, 임시 서비스가 곧바로 해제되어 종료 코드는 별도 보존하지 못했다. 상세 결과는 [개발 로그](development-log.md#2026-11-11--ros-종료-오류-보완과-gps-전용-노드-확인)를 따른다.

첫 시험 출력은 모든 방향과 패킷 생성 단계에서 PWM 편차 ±100 이하로 제한했다. PC 백엔드를 갱신하고 기존 관제 웹의 재개 코드 배포를 확인했다. Jetson은 별도 경로의 임시 제어 서비스로 전환했으며 10분 실행 제한과 종료 후 기존 상태 모니터 복구를 설정했다. 해당 로봇의 명령 읽기·ACK 쓰기 권한을 적용한 뒤 실제 웹 정지 ACKED를 확인했다. 재개는 시각 조건에서 거부돼 PC 시간 동기화를 진행했으며 이동·실제 정지·리모컨 우선권 검증은 아직 완료되지 않았다. 현재 시험 결과와 후속 상태는 개발 로그를 따른다.
