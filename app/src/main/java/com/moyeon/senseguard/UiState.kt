package com.moyeon.senseguard

import com.moyeon.senseguard.engine.Gear
import com.moyeon.senseguard.engine.GuardEvent
import com.moyeon.senseguard.engine.GuardProfile
import com.moyeon.senseguard.engine.ItemKey
import com.moyeon.senseguard.engine.ItemKind
import com.moyeon.senseguard.engine.Seat
import com.moyeon.senseguard.engine.fmt
import kotlin.math.roundToInt

data class SdkLog(val timeMs: Long, val ok: Boolean, val text: String)

data class AlertBanner(
    val headline: String,
    /** 화면 자막. 말할 일이면 말한 문장과 같다. */
    val detail: String,
    val warning: Boolean,
    val atRealMs: Long,
    /** 이번 알림을 음성으로 말했는가(아니면 자막만). */
    val spoken: Boolean,
)

data class UiState(
    val profile: GuardProfile = GuardProfile(),
    val gear: Gear = Gear.UNKNOWN,
    val overrideActive: Boolean = false,
    val canEdit: Boolean = true,
    val canOverride: Boolean = false,
    val values: Map<ItemKey, Float> = emptyMap(),
    val halted: List<ItemKey> = emptyList(),
    val events: List<GuardEvent> = emptyList(),
    /** 자동 하강까지 남은 초(지금 재고 있는 자리만). */
    val stepDownRemainingSec: Map<Seat, Int> = emptyMap(),
    val alert: AlertBanner? = null,
    val sdkConnected: Boolean = false,
    val sdkLogs: List<SdkLog> = emptyList(),
    val heatBounds: Map<Seat, IntRange> = emptyMap(),
    /** 실내가 따뜻해서 멈춤 단계 없이 꺼질 때까지 내리는 중인가. */
    val cabinWarm: Boolean = false,
    /** 가드가 따뜻해서 끈 자리. 다시 추워지면 멈춤 단계로 켠다. */
    val willReheat: Set<Seat> = emptySet(),
    /** 자리에 사람이 앉았는지. 차가 알려 준 자리만 들어 있다. */
    val occupied: Map<Seat, Boolean> = emptyMap(),
    /** 마지막 시험 입력 한 줄(«시험 입력 · 실제 차 신호 아님 · …»). 들어온 적 없으면 null. */
    val testInput: String? = null,
)

/** 값 표시: 열선 «2단», 온도 «26°C»(말할 때는 [celsius] = «도»). */
fun fmtValue(item: ItemKey, v: Float, celsius: String = "°C"): String = when (item.kind) {
    ItemKind.SEAT_HEAT -> "${v.roundToInt()}단"
    ItemKind.CABIN_TEMP, ItemKind.CABIN_NOW -> "${fmt(v)}$celsius"
}
