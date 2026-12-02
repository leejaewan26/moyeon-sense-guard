# 감각 가드 (Sense Guard)

척수장애처럼 감각이 없는 부위를 위해 열선·실내 온도에 **내 몸 기준 상한**을 두고, 주행 중엔 풀리지 않게 지키는 Pleos Connect 차량 앱입니다. 사람 프로필을 한 번 만들어 두면, 탈 때는 앉는 자리만 고르면 차가 알아서 지킵니다.

현대 기본 열선 자동 하강은 시간 기준이고 누구나 다시 올릴 수 있습니다. 감각 가드는 이렇게 다릅니다.

| | 기본 열선 하강 | 감각 가드 |
|---|---|---|
| 기준 | 시간 (누구나 같음) | 내 몸 (자리마다 최대 단계·멈춤 단계, 자동 하강 시간, 실내 온도 상한) |
| 누가 풀 수 있나 | 누구나 언제든 | 주행 중(기어 P 아님)엔 못 풂, P단에서 본인만 "이번 주행만 풀기" |
| 끝까지 내려가면 | 꺼져서 춥고 다시 켜야 함 | 실내가 추운 동안은 멈춤 단계(기본 1단)에서 유지, 실내가 22°C가 되면 알아서 끔, 20°C 아래로 다시 추워지면 알아서 다시 켬 |

화면을 닫아도 상시 서비스가 지킵니다(알림 줄 «감각 가드 지키는 중»). 차가 켜지면(부팅 완료) 앱을 열지 않아도 저절로 시작합니다.

## 화면

| 화면 | 하는 일 |
|---|---|
| 홈 | 지금 지키고 있는지 한 문장, 위에서 내려다본 차 그림에 네 자리의 열선 단계·상한·자동 하강까지 남은 시간·착석 여부, 지금 실내 온도, "이번 주행만 풀기"(P단에서만), "내릴 때 원래 값으로" |
| 프로필 | 사람 프로필 만들기·고치기: 이름, 추천값으로 채우기, 열선 최대 단계, 내리는 간격, 추울 때 멈출 단계, 앉는 자리. 공통: 실내 온도 상한, 알림 방식(말로도 알림 / 화면으로만). 홈에서 자리를 눌러도 누가 앉는지 고를 수 있음. 기기 안(SharedPreferences)에만 저장, 서버 없음. 주행 중엔 바꿀 수 없음 |
| 기록 | 가드가 한 일(낮춤·자동 하강·멈춤·풀기)과 차와 주고받은 Vehicle SDK 호출 기록(실패 포함) |

## 동작 규칙

- 상한을 넘는 값이 들어오면 되돌리지 않고 **상한까지 낮춥니다**(clamp). 화면에 이유를 띄웁니다: "내 설정 · 열선 최대 2단".
- 우리가 쓴 값의 메아리 콜백은 거릅니다.
- 같은 항목을 **60초에 3번** 낮추면 그 항목 가드를 멈추고 화면에 알립니다("다시 지키기" 버튼).
- 규칙은 사람 프로필에 있고, 자리에는 누가 앉는지만 배정합니다. 기본은 네 자리 모두 «기본» 프로필이고, 비워 둔 자리는 건드리지 않습니다.
- 추천 프로필 3개가 들어 있습니다(아래 표).
- 실내 설정 온도 상한은 지키는 앞자리(운전석·조수석) 구역에 겁니다.
- 지키는 자리의 열선이 켜지면 N분마다 한 단씩 자동 하강. 자리마다 따로 잽니다.
- 알림은 언제나 화면에 띄우고, «말로도 알림»(기본)이면 Pleos TextToSpeech 로 같은 문장을 말합니다. 같은 문장은 30초에 한 번만 말합니다.
- **멈춤 단계:** 실내가 추운 동안은 그 자리의 멈춤 단계(기본 1단)에서 하강을 멈춥니다. 지금 실내 온도를 아는 구역이 모두 **22°C 이상**이 되면 멈춤 단계를 두지 않고 꺼질 때까지 내립니다. 22°C는 쾌적 온도 범위에서 고른 값이고 실차에서 조정할 대상입니다.
- **다시 켜기:** 가드가 따뜻해서 끈 자리는, 실내가 **20°C 아래**로 다시 추워지면 그 자리의 멈춤 단계로 다시 켜고 "실내가 다시 추워져서 운전석 열선을 1단으로 켰어요."라고 알립니다. 22°C와 2°C 간격을 둬서 켰다 껐다 하지 않습니다. 사람이 직접 끈 자리, 가드가 끈 뒤 사람이 손댄 자리, 멈춤 단계가 «꺼질 때까지»인 자리, 풀어 둔 동안에는 다시 켜지 않습니다. 20°C도 실차에서 조정할 값입니다.
- "이번 주행만 풀기"는 기어 P에서만. 다음에 다시 P로 돌아오면 가드가 다시 켜집니다.
- 하차 복원은 최선 노력: 지금 값이 가드가 마지막으로 쓴 값과 같을 때만 원래 값으로 되돌립니다.

### 추천 프로필

| 프로필 | 최대 단계 | 내리는 간격 | 멈춤 | 근거 |
|---|---|---|---|---|
| 기본 | 2단 | 10분 | 1단 | 3단은 막음(51°C면 4분). 2단은 민감한 사람의 47°C 18분보다 짧게 |
| 아이·어르신 | 2단 | 5분 | 1단 | 49°C 9분 30초보다 짧게. 현대차 취급설명서가 특히 주의하라고 한 대상 |
| 감각이 둔한 분 | 1단 | 5분 | 1단 | 아파서 피하지 못하므로 높은 단계에 머무는 시간을 두지 않음 |

근거 수치는 Moritz & Henriques 1947 표 III(피부 표면 온도와 표피 전층 손상까지의 시간: 44°C 6시간 · 45°C 3시간 · 47°C 40분, 민감한 사람 18분 · 48°C 15분 · 49°C 9분 30초 · 51°C 4분)입니다. 열선 단계가 몇 도인지는 차마다 다르고 시트·옷을 거치며 달라지므로, 나쁜 쪽으로 가정하고 실험 시간보다 짧게 잡은 값입니다. 실차에서 단계별 좌석 온도를 재서 맞춰야 합니다.

판정 엔진은 안드로이드 의존 없는 순수 Kotlin(`app/src/main/java/com/moyeon/senseguard/engine/`)이고 JUnit 테스트가 있습니다.

## 실행 방법

```sh
# 설치 (에뮬레이터가 켜져 있을 때)
adb install -r apk/모연_감각가드_release.apk
adb shell am start -n com.moyeon.senseguard/.MainActivity
# 화면 지정: --es tab HOME | RULES | LOG
```

### 시험 입력 (디버그 빌드만)

에뮬레이터 VHAL 패널을 만지지 않고 차 신호를 넣어 봅니다. SDK 콜백과 같은 입구로 들어가고, 화면과 기록에 «시험 입력 · 실제 차 신호 아님»이 남습니다.

```sh
adb shell am broadcast -a com.moyeon.senseguard.TEST_INPUT -n com.moyeon.senseguard/.TestInputReceiver --es gear D
adb shell am broadcast -a com.moyeon.senseguard.TEST_INPUT -n com.moyeon.senseguard/.TestInputReceiver --es seat driver --es kind heat --es value 3
```

### 빌드

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home   # JDK 17
sh ./gradlew test assembleRelease
```

- `local.properties` 에 `sdk.dir=<Android SDK 경로>` 가 필요합니다(저장소 제외).
- release 서명 정보는 저장소 밖 `../keystore/keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) 에서 읽습니다. 파일이 없으면 서명 없이 빌드됩니다.

## 테스트 환경

| 항목 | 값 |
|---|---|
| 에뮬레이터 | `Pleos_Connect_v2.1.0_API_34` (Android 14, API 34) |
| 화면 | 2560x1440 (`adb shell wm size`), 밀도 160 (`adb shell wm density`), 가로 |
| Vehicle SDK | `ai.pleos.playground:Vehicle:2.3.2` (nexus-playground maven) |
| 빌드 | Gradle 8.10.2, AGP 8.8.2, Kotlin 2.0.0, Jetpack Compose, compileSdk/targetSdk 35, minSdk 23, JDK 17 |
| 음성 알림 | Pleos TextToSpeech 3.3.1 (기기 안 방식). 안 되면 `ToneGenerator` 삐 소리 |

### 쓰는 권한 (AndroidManifest)

| 권한 | 용도 |
|---|---|
| `pleos.car.permission.CAR_SEATS` | 열선·착석 읽기·구독 |
| `pleos.car.permission.CONTROL_CAR_SEATS` | 열선 쓰기 |
| `pleos.car.permission.CAR_CLIMATE` | 실내 설정 온도·지금 실내 온도 읽기·구독 |
| `pleos.car.permission.CONTROL_CAR_CLIMATE` | 실내 설정 온도 쓰기 |
| `android.car.permission.CAR_POWERTRAIN` | 기어 상태 읽기·구독 (AAOS 표준 `GEAR_SELECTION`) |
| `pleos.car.permission.TTS_SERVICE` | 음성 알림 |

## APK 위치

- `apk/모연_감각가드_release.apk` (release, 서명됨, minify 끔)
- `apk/모연_감각가드_debug.apk` (debug, 시험 입력이 되는 판). 다른 컴퓨터에서 만든 판이 깔려 있으면 서명이 달라 덮어쓰지 못하니 먼저 지웁니다: `adb uninstall com.moyeon.senseguard` → `adb install apk/모연_감각가드_debug.apk`

## 사용한 SDK

| SDK | 버전 | 쓰는 곳 |
|---|---|---|
| Pleos Vehicle SDK (`ai.pleos.playground:Vehicle`) | 2.3.2 | 열선 읽기·쓰기, 실내 설정 온도, 지금 실내 온도, 착석 감지 |
| Pleos TextToSpeech SDK | 3.3.1 | 낮출 때 음성 알림 |
| AAOS Car API (`android.car`) | 플랫폼 | 기어 상태(`GEAR_SELECTION`) |

| 기능 | API |
|---|---|
| SDK 연결·해제 | `Vehicle(context).initialize()`, `Vehicle.release()` |
| 기어 상태 읽기·구독 | `CarPropertyManager.getProperty` / `registerCallback(VehiclePropertyIds.GEAR_SELECTION)` (AAOS 표준) |
| 열선 범위 확인 | `getSeat().checkSeatTemperatureCapabilities` |
| 열선 값 읽기·구독 | `getSeat().getHvacSeatTemperature` / `registerHvacSeatTemperature` |
| 열선 낮추기·자동 하강·복원 | `getSeat().setHvacSeatTemperature(SeatArea, Int, ...)` |
| 실내 설정 온도 읽기·구독·낮추기 | `getHVAC().getHvacTemperature` / `registerHvacTemperature` / `setHvacTemperature` |
| 지금 실내 온도 읽기·구독 | `getHVAC().getHvacTemperatureCurrent` / `registerHvacTemperatureCurrent` |
| 착석 감지 | `getSeat().checkSeatOccupancyCapabilities` / `getCurrentSeatOccupancy` / `registerSeatOccupancy` |

Pleos Gear 도메인은 SDK 2.3.2에서 deprecated·공개 문서 제외 → SDK 안내대로 AAOS 표준 GEAR_SELECTION(CarPropertyManager)으로 읽음. 호출은 전용 스레드에서 합니다.

좌석 매핑: 운전석 `ROW_1_LEFT`, 조수석 `ROW_1_RIGHT`, 2열 `ROW_2_LEFT` / `ROW_2_RIGHT`.

## 에뮬레이터에서 확인한 것 / 한계

- 됨: `initialize`, 기어 읽기·구독, 열선 범위(앞좌석 -3~3, 2열 0~3), 열선 읽기·구독, `setHvacSeatTemperature` 의 성공 콜백, 지금 실내 온도 읽기(운전석·조수석 19.1°C, 뒷좌석은 미지원).
- 착석 감지: 네 자리 모두 지원한다고 알려 주고 읽기·구독 콜백이 옵니다(에뮬레이터 기본값: 운전석 false, 나머지 true). 지금은 화면에 보여 주기만 합니다.
- 확인 안 됨: `setHvacSeatTemperature` 성공 콜백 뒤에도 같은 좌석을 다시 읽으면 0이고 변화 콜백도 오지 않았습니다. 에뮬레이터가 값을 실제로 바꾸지 않는 것으로 보입니다(실차 미확인).
- 안 됨: 실내 설정 온도(`HVAC_TEMPERATURE_SET`) 읽기·구독은 `PropertyNotAvailableException` 을 냅니다(공조 꺼짐 상태로 추정). 앱은 죽지 않고 기록에 오류를 그대로 남깁니다.
- 콜백에 '누가 바꿨는지'가 없어서, 본인이 올린 것과 다른 사람이 올린 것을 구분하지 못합니다.
- 음성: 에뮬레이터에서 TextToSpeech 초기화 성공, 문장 합성, 오디오 트랙에 약 3.5초 분량을 실시간으로 쓰는 것까지 로그로 확인했습니다(귀로 들어 확인한 것은 아님).
- 실내 설정 온도 상한은 자리마다 따로가 아니라 앞자리 공통 값 하나입니다(차가 주는 구역이 앞 두 곳뿐).
- 앞좌석 열선의 음수 값은 통풍 단계로 보고 "통풍 n"으로 표시합니다.
- "본인만 풀기"의 본인 확인은 없습니다(P단에서 화면 버튼).
