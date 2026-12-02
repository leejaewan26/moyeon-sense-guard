package com.moyeon.senseguard

import com.moyeon.senseguard.engine.EventKind
import com.moyeon.senseguard.engine.Gear
import com.moyeon.senseguard.engine.GuardAction
import com.moyeon.senseguard.engine.GuardEngine
import com.moyeon.senseguard.engine.GuardProfile
import com.moyeon.senseguard.engine.ItemKey
import com.moyeon.senseguard.engine.ItemKind
import com.moyeon.senseguard.engine.Seat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** 차 연결. 실제 구현은 Pleos Vehicle SDK 어댑터. */
interface CarPort {
    val connected: Boolean
    val seatHeatBounds: Map<Seat, IntRange>
    fun start(sink: CarSink)
    fun setSeatHeat(seat: Seat, level: Int, onResult: (Boolean) -> Unit)
    fun setCabinTemp(seat: Seat, celsius: Float, onResult: (Boolean) -> Unit)
    fun release()
}

/** 차에서 들어오는 신호의 입구. SDK 콜백도 시험 입력도 이리로 들어온다. */
interface CarSink {
    fun onGear(gear: Gear)
    fun onValue(item: ItemKey, value: Float)
    /** 그 자리에 사람이 앉았는지(차가 알려 줄 때만 온다). */
    fun onOccupancy(seat: Seat, occupied: Boolean)
    fun onSdkLog(ok: Boolean, text: String)
}

/** wallMs: 엔진 시각(벽시계). elapsedMs: 알림 묶음용 단조 시계. */
interface RuntimeClock {
    fun wallMs(): Long
    fun elapsedMs(): Long
}

/** 알림 소리. 프로세스와 수명이 같다(따로 해제하지 않는다). */
interface AlertSound {
    /** 문장을 말한다. 음성이 안 되면 구현이 삐 소리로 대신한다. */
    fun speak(text: String)
}

interface ProfileRepo {
    fun load(): GuardProfile
    fun save(p: GuardProfile)
}

/**
 * 가드 런타임: 지키는 일 전부(엔진·차 연결·알림·SDK 기록).
 * 안드로이드에 의존하지 않는다. 시간 흐름은 바깥(서비스)이 [tick] 을 불러 준다.
 * 모든 호출은 한 스레드(메인)에서 온다고 가정한다.
 */
class GuardRuntime(
    private val car: CarPort,
    private val clock: RuntimeClock,
    private val sound: AlertSound,
    private val repo: ProfileRepo,
) : CarSink {

    private val live = GuardEngine(repo.load())

    private val sdkLogs = ArrayDeque<SdkLog>()
    private val occupied = mutableMapOf<Seat, Boolean>()
    private var alert: AlertBanner? = null
    private var testInput: String? = null
    private val voice = VoiceRule()

    private var started = false

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        publish()
    }

    // ---- 켜고 끄기 ----

    /** 차 연결을 켠다. 여러 번 불러도 한 번만 켠다. */
    fun start() {
        if (started) return
        started = true
        car.start(this)
        publish()
    }

    fun stop() {
        if (!started) return
        started = false
        car.release()
        publish()
    }

    /** 250ms 마다 바깥에서 부른다: 자동 하강. */
    fun tick() {
        handle(live, live.tick(clock.wallMs()))
        publish()
    }

    // ---- 사용자 조작 ----

    /** 프로필 저장은 이 한 곳으로만 간다. 주행 중(P 아님)이면 무시한다. */
    fun saveProfile(p: GuardProfile) {
        if (!live.canEditProfile()) return
        repo.save(p)
        handle(live, live.updateProfile(p, clock.wallMs()))
        publish()
    }

    fun requestOverride() {
        live.requestOverride(clock.wallMs())
        publish()
    }

    fun rearm(item: ItemKey) {
        if (item in live.halted) raise(live, "${item.label} 가드 다시 켜짐", Notices.rearmed(item), warning = false)
        handle(live, live.rearm(item, clock.wallMs()))
        publish()
    }

    fun restoreOnExit() {
        if (!live.canEditProfile()) return
        val plan = live.restorePlan(clock.wallMs())
        if (plan.isEmpty()) log(true, "하차 복원: 되돌릴 값 없음(우리가 쓴 값이 아니거나 이미 원래 값)")
        handle(live, plan, silent = true)
        publish()
    }

    fun dismissAlert() {
        alert = null
        publish()
    }

    // ---- 차에서 들어오는 신호 ----

    // 멈춘 뒤(stop) 늦게 도착한 차 콜백은 버린다 — 다시 켜면(start) 차 연결이 새로 읽어 준다.
    override fun onGear(gear: Gear) {
        if (!started) return
        handle(live, live.onGear(gear, clock.wallMs()))
        publish()
    }

    override fun onValue(item: ItemKey, value: Float) {
        if (!started) return
        handle(live, live.onValue(item, value, clock.wallMs()))
        publish()
    }

    override fun onOccupancy(seat: Seat, occupied: Boolean) {
        if (!started) return
        this.occupied[seat] = occupied
        publish()
    }

    /**
     * 밖에서 넣는 시험 입력(디버그 빌드 수신기가 부른다). 해석한 신호는 SDK 콜백과 같은 입구로 넣고,
     * 화면·SDK 기록에 [TEST_INPUT_MARK] 를 남긴다.
     */
    fun onTestInput(gear: String?, seat: String?, kind: String?, value: String?) {
        val input = when {
            !started -> TestInput.Rejected("가드가 꺼져 있어요. 앱을 먼저 여세요")
            else -> parseTestInput(gear, seat, kind, value, car.seatHeatBounds)
        }
        when (input) {
            is TestInput.Rejected -> onSdkLog(false, "시험 입력 거절 · ${input.reason}")
            is TestInput.GearSignal -> {
                markTestInput("기어 ${input.gear.label}")
                onGear(input.gear)
            }
            is TestInput.ValueSignal -> {
                markTestInput("${input.item.label} ${fmtValue(input.item, input.value)}")
                onValue(input.item, input.value)
            }
        }
    }

    /** 한 줄을 SDK 기록과 화면 띠가 같이 쓴다. 프로세스가 살아 있는 동안 띠에 남는다. */
    private fun markTestInput(text: String) {
        val line = "$TEST_INPUT_MARK · $text"
        testInput = line
        log(true, line)
    }

    override fun onSdkLog(ok: Boolean, text: String) {
        log(ok, text)
        publish()
    }

    // ---- 내부 ----

    private fun handle(eng: GuardEngine, actions: List<GuardAction>, silent: Boolean = false) {
        for (a in actions) {
            when (a) {
                is GuardAction.Write -> {
                    if (!silent) {
                        // 하차 복원(RESTORE)은 silent 로만 온다.
                        val notice = when (a.kind) {
                            EventKind.STEP_DOWN -> Notices.steppedDown(a.item, a.value, eng.profile.rule(a.item.seat).autoStepDownMinutes)
                            EventKind.REHEAT -> Notices.reheated(a.item, a.value)
                            else -> Notices.lowered(a.item, a.value)
                        }
                        raise(eng, a.reason, notice, warning = false)
                    }
                    write(eng, a)
                }
                is GuardAction.Halted -> raise(eng, a.message, Notices.halted(a.item), warning = true)
            }
        }
    }

    private fun write(eng: GuardEngine, a: GuardAction.Write) {
        val onResult: (Boolean) -> Unit = { ok -> if (!ok) eng.onWriteFailed(a.item) }
        when (a.item.kind) {
            ItemKind.SEAT_HEAT -> car.setSeatHeat(a.item.seat, a.value.roundToInt(), onResult)
            ItemKind.CABIN_TEMP -> car.setCabinTemp(a.item.seat, a.value, onResult)
            ItemKind.CABIN_NOW -> Unit // 읽기만 하는 값이라 쓰지 않는다
        }
    }

    /** 경고 띠(자막)는 언제나 올리고, 말할지는 [VoiceRule] 이 정한다(소리 프로필 · 말할 일 · 같은 말 30초에 한 번). */
    private fun raise(eng: GuardEngine, headline: String, notice: Notice, warning: Boolean) {
        val speak = voice.shouldSpeak(notice, eng.profile.alertMode, clock.elapsedMs())
        alert = AlertBanner(headline, notice.text, warning, clock.elapsedMs(), spoken = speak)
        if (speak) sound.speak(notice.text)
    }

    private fun log(ok: Boolean, text: String) {
        sdkLogs.addFirst(SdkLog(clock.wallMs(), ok, text))
        while (sdkLogs.size > 40) sdkLogs.removeLast()
    }

    private fun publish() {
        val now = clock.wallMs()
        val stepRemain = live.profile.guarded.mapNotNull { seat ->
            val since = live.heatOnSince(seat) ?: return@mapNotNull null
            val item = ItemKey.heat(seat)
            val level = live.current[item] ?: 0f
            if (level > live.stepDownFloor(seat) && !live.overrideActive && item !in live.halted) {
                seat to ((since + live.profile.rule(seat).autoStepDownMinutes * 60_000L - now) / 1000).toInt().coerceAtLeast(0)
            } else null
        }.toMap()
        _state.value = UiState(
            profile = live.profile,
            gear = live.gear,
            overrideActive = live.overrideActive,
            canEdit = live.canEditProfile(),
            canOverride = live.canOverride(),
            values = live.current.toMap(),
            halted = live.halted.toList(),
            events = live.events,
            stepDownRemainingSec = stepRemain,
            alert = alert,
            sdkConnected = car.connected,
            sdkLogs = sdkLogs.toList(),
            heatBounds = car.seatHeatBounds,
            cabinWarm = live.cabinWarm,
            willReheat = live.willReheat,
            occupied = occupied.toMap(),
            testInput = testInput,
        )
    }
}
