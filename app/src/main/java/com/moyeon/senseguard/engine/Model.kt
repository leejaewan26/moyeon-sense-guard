package com.moyeon.senseguard.engine

/** 좌석(= SDK SeatArea 하나). 안드로이드·SDK 의존 없이 엔진에서 쓰는 이름. */
enum class Seat(val label: String) {
    DRIVER("운전석"),
    FRONT_PASSENGER("조수석"),
    REAR_LEFT("2열 왼쪽"),
    REAR_RIGHT("2열 오른쪽"),
}

enum class Gear(val label: String) {
    P("P"), R("R"), N("N"), D("D"), UNKNOWN("확인 안 됨");

    val isPark: Boolean get() = this == P
}

enum class AlertMode(val label: String) {
    /** 화면에 띄우고 말로도 알린다. */
    SOUND("말로 알림"),
    /** 소리 없이 화면에만 띄운다(띠가 깜빡여 눈에 띄게 한다). */
    LIGHT_TEXT("화면으로만"),
}

/** SEAT_HEAT·CABIN_TEMP 는 가드가 상한을 거는 값, CABIN_NOW 는 읽기만 하는 지금 실내 온도(자동 하강을 어디서 멈출지 정할 때 본다). */
enum class ItemKind { SEAT_HEAT, CABIN_TEMP, CABIN_NOW }

/** 가드가 지키는 항목 하나: (종류, 자리). */
data class ItemKey(val kind: ItemKind, val seat: Seat) {
    val label: String
        get() = when (kind) {
            ItemKind.SEAT_HEAT -> "${seat.label} 열선"
            ItemKind.CABIN_TEMP -> "${seat.label} 실내 온도"
            ItemKind.CABIN_NOW -> "${seat.label} 지금 실내"
        }

    companion object {
        fun heat(seat: Seat) = ItemKey(ItemKind.SEAT_HEAT, seat)
        fun temp(seat: Seat) = ItemKey(ItemKind.CABIN_TEMP, seat)
        fun now(seat: Seat) = ItemKey(ItemKind.CABIN_NOW, seat)
    }
}

/** 자리 하나에 걸리는 규칙. 그 자리에 앉은 사람의 프로필에서 온다. */
data class SeatRule(
    /** 이 자리를 지킬지. 아무도 배정하지 않은 자리는 false 이고 건드리지 않는다. */
    val guard: Boolean = true,
    val maxHeatLevel: Int = 2,
    /** 자동 하강이 멈추는 단계. 0 이면 꺼질 때까지 내린다. 꺼지면 춥고 다시 켜야 해서 기본은 1단 유지. */
    val stepDownFloor: Int = 1,
    /** 몇 분마다 한 단씩 내릴지. */
    val autoStepDownMinutes: Int = 10,
)

/** 사람 프로필. 한 번 만들어 두고, 탈 때는 앉는 자리만 고른다. */
data class Person(val id: String, val name: String, val rule: SeatRule)

/**
 * 추천 프로필. 열선 단계가 몇 도인지는 차마다 달라서, 나쁜 쪽으로 가정하고 화상 실험의 시간보다 짧게 잡았다.
 * 근거: Moritz & Henriques 1947 표 III(피부 표면 온도와 표피 전층 손상까지의 시간)
 * 44°C 6시간 · 45°C 3시간 · 47°C 40분(민감한 사람 18분) · 48°C 15분 · 49°C 9분 30초 · 51°C 4분.
 * - 기본: 3단을 막고(51°C면 4분), 2단은 10분만(민감한 사람의 47°C 18분의 절반쯤).
 * - 아이·어르신: 2단은 5분만(49°C 9분 30초의 절반쯤). 현대차 취급설명서가 특히 주의하라고 한 대상.
 * - 감각이 둔한 분: 1단만. 아파서 피하지 못하므로 높은 단계에 머무는 시간을 아예 두지 않는다.
 * 세 프로필 모두 추운 동안은 1단에서 멈추고 실내가 따뜻해지면 꺼진다. 실차에서 단계별 좌석 온도를 재서 맞출 값이다.
 */
object Presets {
    val BASIC = Person("basic", "기본", SeatRule(true, maxHeatLevel = 2, stepDownFloor = 1, autoStepDownMinutes = 10))
    val CAREFUL = Person("careful", "아이·어르신", SeatRule(true, maxHeatLevel = 2, stepDownFloor = 1, autoStepDownMinutes = 5))
    val INSENSATE = Person("insensate", "감각이 둔한 분", SeatRule(true, maxHeatLevel = 1, stepDownFloor = 1, autoStepDownMinutes = 5))
    val all = listOf(BASIC, CAREFUL, INSENSATE)
}

/** 규칙 프로필 묶음. 기기 안에만 저장한다(서버 없음). */
data class GuardProfile(
    /** 만들어 둔 사람 프로필. */
    val people: List<Person> = Presets.all,
    /** 어느 자리에 누가 앉는지(사람 id). 없는 자리는 비어 있고 지키지 않는다. 기본은 네 자리 모두 «기본». */
    val sitting: Map<Seat, String> = Seat.entries.associateWith { Presets.BASIC.id },
    /** 실내 설정 온도 상한. 지키는 앞자리(운전석·조수석) 구역에 건다. */
    val cabinTempMaxC: Float = 26f,
    val alertMode: AlertMode = AlertMode.SOUND,
) {
    fun person(seat: Seat): Person? = sitting[seat]?.let { id -> people.firstOrNull { it.id == id } }

    fun rule(seat: Seat): SeatRule = person(seat)?.rule ?: SeatRule(guard = false)

    /** 지키는 자리(차 안 자리 순서대로). */
    val guarded: List<Seat> get() = Seat.entries.filter { rule(it).guard }
}

enum class EventKind { CLAMP, STEP_DOWN, REHEAT, HALT, OVERRIDE, OVERRIDE_END, RESTORE, INFO }

data class GuardEvent(
    val timeMs: Long,
    val kind: EventKind,
    val item: ItemKey?,
    val from: Float?,
    val to: Float?,
    val text: String,
)

/** 엔진이 어댑터에게 내리는 지시. 엔진은 직접 쓰지 않는다. */
sealed interface GuardAction {
    /** [kind]: 깎음(CLAMP)·자동 하강(STEP_DOWN)·다시 켬(REHEAT)·하차 복원(RESTORE) — 알림 문장을 고르는 데 쓴다. */
    data class Write(val item: ItemKey, val value: Float, val reason: String, val kind: EventKind) : GuardAction
    data class Halted(val item: ItemKey, val message: String) : GuardAction
}

fun fmt(v: Float): String =
    if (v == v.toInt().toFloat()) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
