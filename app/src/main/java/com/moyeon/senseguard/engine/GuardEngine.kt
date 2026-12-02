package com.moyeon.senseguard.engine

import kotlin.math.abs

/**
 * 감각 가드 판정 엔진. 안드로이드·SDK 에 의존하지 않는다.
 *
 * - 규칙은 자리마다 따로 건다([SeatRule]). 그 자리에 앉은 사람의 프로필([Person])에서 온다.
 *   사람을 배정한 자리만 판정하고, 빈자리는 건드리지 않는다.
 * - 상한을 넘는 값이 들어오면 되돌리지 않고 상한까지 깎는다(clamp).
 * - 우리가 쓴 값의 메아리 콜백은 거른다.
 * - 같은 항목을 60초에 3회 깎으면 그 항목 가드는 멈추고 알린다.
 * - 실내 설정 온도 상한은 지키는 앞자리(운전석·조수석) 구역에 건다.
 * - 주행 중(기어 P 아님)엔 풀 수 없고, P 에서만 "이번 주행만 풀기". 다음에 P 로 돌아오면 다시 켜진다.
 * - 지키는 자리의 열선이 켜지면 N분마다 한 단씩 자동 하강. 실내가 추우면 그 자리의 멈춤 단계에서 멈추고,
 *   실내가 [WARM_CABIN_C] 이상으로 따뜻해지면 꺼질 때까지 내린다(사람이 다시 켜고 끄지 않아도 되게).
 * - 그렇게 가드가 끈 자리는 실내가 [COLD_AGAIN_C] 아래로 다시 추워지면 멈춤 단계로 다시 켠다.
 *   사람이 직접 끈 자리는 다시 켜지 않는다.
 *
 * 시간은 호출하는 쪽이 now(ms) 로 넘긴다(테스트용).
 */
class GuardEngine(profile: GuardProfile = GuardProfile()) {

    var profile: GuardProfile = profile
        private set
    var gear: Gear = Gear.UNKNOWN
        private set
    var overrideActive: Boolean = false
        private set
    private var leftParkDuringOverride = false

    private val pendingEcho = mutableMapOf<ItemKey, Float>()
    private val clampTimes = mutableMapOf<ItemKey, ArrayDeque<Long>>()
    private val _halted = linkedSetOf<ItemKey>()
    val halted: Set<ItemKey> get() = _halted

    private val _current = linkedMapOf<ItemKey, Float>()
    /** 차에서 마지막으로 확인한(또는 우리가 쓴) 값. */
    val current: Map<ItemKey, Float> get() = _current

    private val original = mutableMapOf<ItemKey, Float>()
    private val lastWritten = mutableMapOf<ItemKey, Float>()

    private val heatSince = mutableMapOf<Seat, Long>()
    /** 그 자리 열선의 자동 하강 시계가 시작된 시각. 재고 있지 않으면 null. */
    fun heatOnSince(seat: Seat): Long? = heatSince[seat]

    private val autoOff = linkedSetOf<Seat>()
    /** 가드가 따뜻해서 끈 자리. 실내가 다시 추워지면 멈춤 단계로 다시 켠다. */
    val willReheat: Set<Seat> get() = autoOff.filterTo(linkedSetOf()) { restLevel(it) > 0 }

    private val _events = ArrayDeque<GuardEvent>()
    /** 최신이 앞. */
    val events: List<GuardEvent> get() = _events.toList()

    /** 실내가 따뜻한가. 지금 실내 온도를 아는 구역이 모두 [WARM_CABIN_C] 이상일 때만 그렇다고 본다. */
    val cabinWarm: Boolean
        get() = _current.filterKeys { it.kind == ItemKind.CABIN_NOW }.values.minOrNull()?.let { it >= WARM_CABIN_C } ?: false

    /** 실내가 다시 추워졌는가. 아는 구역 중 가장 추운 곳이 [COLD_AGAIN_C] 아래일 때. 22도와 간격을 둬서 켰다 껐다 하지 않게 한다. */
    private val cabinColdAgain: Boolean
        get() = _current.filterKeys { it.kind == ItemKind.CABIN_NOW }.values.minOrNull()?.let { it < COLD_AGAIN_C } ?: false

    /** 그 자리가 추운 동안 머무는 단계(상한 이하). */
    private fun restLevel(seat: Seat): Int {
        val rule = profile.rule(seat)
        return minOf(rule.stepDownFloor, rule.maxHeatLevel).coerceAtLeast(0)
    }

    /** 그 자리의 자동 하강이 지금 멈추는 단계. 실내가 따뜻하면 0(꺼질 때까지), 아니면 그 자리의 멈춤 단계(상한 이하). */
    fun stepDownFloor(seat: Seat): Int = if (cabinWarm) 0 else restLevel(seat)

    fun canEditProfile(): Boolean = gear == Gear.P || gear == Gear.UNKNOWN
    fun canOverride(): Boolean = gear == Gear.P && !overrideActive

    fun isEnforced(item: ItemKey): Boolean = when (item.kind) {
        ItemKind.SEAT_HEAT -> profile.rule(item.seat).guard
        ItemKind.CABIN_TEMP -> profile.rule(item.seat).guard && (item.seat == Seat.DRIVER || item.seat == Seat.FRONT_PASSENGER)
        ItemKind.CABIN_NOW -> false
    }

    fun limitFor(item: ItemKey): Float = when (item.kind) {
        ItemKind.SEAT_HEAT -> profile.rule(item.seat).maxHeatLevel.toFloat()
        ItemKind.CABIN_TEMP -> profile.cabinTempMaxC
        ItemKind.CABIN_NOW -> Float.MAX_VALUE // 읽기만 하는 값이라 상한이 없다
    }

    fun reasonFor(item: ItemKey): String = when (item.kind) {
        ItemKind.SEAT_HEAT -> "내 설정 · 열선 최대 ${profile.rule(item.seat).maxHeatLevel}단"
        ItemKind.CABIN_TEMP -> "내 설정 · 실내 온도 최고 ${fmt(profile.cabinTempMaxC)}°C"
        ItemKind.CABIN_NOW -> ""
    }

    /** P(또는 기어 확인 전)에서만 바뀐다. 바뀌면 지금 값에도 바로 적용. */
    fun updateProfile(newProfile: GuardProfile, now: Long): List<GuardAction> {
        if (!canEditProfile()) return emptyList()
        profile = newProfile
        heatSince.keys.retainAll(profile.guarded.toSet())
        autoOff.retainAll(profile.guarded.toSet())
        log(now, EventKind.INFO, null, null, null, "규칙 저장 · 지키는 자리 ${profile.guarded.size}곳")
        return enforceCurrent(now)
    }

    fun onGear(newGear: Gear, now: Long): List<GuardAction> {
        val before = gear
        gear = newGear
        if (overrideActive) {
            if (newGear != Gear.P && newGear != Gear.UNKNOWN) leftParkDuringOverride = true
            if (newGear == Gear.P && leftParkDuringOverride) {
                overrideActive = false
                leftParkDuringOverride = false
                log(now, EventKind.OVERRIDE_END, null, null, null, "주행 끝 · 가드 다시 켜짐")
                return enforceCurrent(now)
            }
        }
        if (before != newGear) log(now, EventKind.INFO, null, null, null, "기어 ${newGear.label}")
        return emptyList()
    }

    /** "이번 주행만 풀기". 기어 P 에서만 된다. */
    fun requestOverride(now: Long): Boolean {
        if (!canOverride()) return false
        overrideActive = true
        leftParkDuringOverride = false
        log(now, EventKind.OVERRIDE, null, null, null, "이번 주행만 풀기 · 다음에 P 로 돌아오면 다시 켜짐")
        return true
    }

    /** 멈춘 항목 다시 켜기(더 엄격해지는 쪽이라 기어와 상관없이 허용). */
    fun rearm(item: ItemKey, now: Long): List<GuardAction> {
        if (!_halted.remove(item)) return emptyList()
        clampTimes.remove(item)
        log(now, EventKind.INFO, item, null, null, "${item.label} 가드 다시 켜짐")
        return evaluate(item, _current[item] ?: return emptyList(), now)
    }

    /** 차에서 들어온 값(콜백 또는 처음 읽은 값). */
    fun onValue(item: ItemKey, value: Float, now: Long): List<GuardAction> {
        if (item.kind == ItemKind.CABIN_NOW) {
            _current[item] = value // 판정 대상이 아니다. 자동 하강의 멈춤 단계를 정할 때만 본다
            return emptyList()
        }
        val echo = pendingEcho.remove(item)
        if (echo != null && same(echo, value)) {
            _current[item] = value
            return emptyList()
        }
        val prev = _current[item]
        _current[item] = value
        if (item.kind == ItemKind.SEAT_HEAT && value > 0f) autoOff.remove(item.seat) // 사람이 직접 켰으면 그 뒤는 사람에게 맡긴다
        if (item.kind == ItemKind.SEAT_HEAT && profile.rule(item.seat).guard) updateHeatTimer(item.seat, prev, value, now)
        return evaluate(item, value, now)
    }

    /** 주기적으로 불러 자동 하강과 다시 켜기를 처리한다. 지키는 자리마다 따로 잰다. */
    fun tick(now: Long): List<GuardAction> = profile.guarded.mapNotNull { reheat(it, now) ?: stepDown(it, now) }

    /** 가드가 끈 자리를, 실내가 다시 추워졌으면 멈춤 단계로 다시 켠다. */
    private fun reheat(seat: Seat, now: Long): GuardAction? {
        if (seat !in autoOff || !cabinColdAgain || overrideActive) return null
        val item = ItemKey.heat(seat)
        val rest = restLevel(seat).toFloat()
        if (item in _halted || rest <= 0f || (_current[item] ?: return null) > 0f) return null
        autoOff.remove(seat)
        val reason = "내 설정 · 다시 추워져 ${rest.toInt()}단으로 켬"
        log(now, EventKind.REHEAT, item, 0f, rest, reason)
        return write(item, 0f, rest, reason, EventKind.REHEAT)
    }

    private fun stepDown(seat: Seat, now: Long): GuardAction? {
        val item = ItemKey.heat(seat)
        val level = _current[item] ?: return null
        val floor = stepDownFloor(seat).toFloat()
        if (overrideActive || item in _halted) return null
        if (level <= floor) { heatSince.remove(seat); return null } // 멈춤 단계에서 쉬는 동안은 재지 않는다
        // 쉬던 중에 실내가 따뜻해져 더 내릴 수 있게 됐으면 지금부터 잰다
        val since = heatSince[seat] ?: run { heatSince[seat] = now; return null }
        val minutes = profile.rule(seat).autoStepDownMinutes
        val period = minutes * 60_000L
        if (period <= 0 || now - since < period) return null
        val next = (level - 1f).coerceAtLeast(floor)
        val reason = "내 설정 · ${minutes}분 뒤 자동 하강"
        if (next > floor) heatSince[seat] = now else heatSince.remove(seat)
        if (next <= 0f) autoOff += seat
        log(now, EventKind.STEP_DOWN, item, level, next, reason)
        return write(item, level, next, reason, EventKind.STEP_DOWN)
    }

    /** SDK 쓰기가 실패하면 메아리 대기를 지운다. */
    fun onWriteFailed(item: ItemKey) {
        pendingEcho.remove(item)
    }

    /** 하차 때 복원: 지금 값이 우리가 마지막으로 쓴 값과 같을 때만 원래 값으로(최선 노력). */
    fun restorePlan(now: Long): List<GuardAction.Write> {
        val plan = mutableListOf<GuardAction.Write>()
        for ((item, written) in lastWritten) {
            val cur = _current[item] ?: continue
            val orig = original[item] ?: continue
            if (same(cur, written) && !same(cur, orig)) {
                plan += write(item, cur, orig, "하차 · 원래 값으로", EventKind.RESTORE)
                log(now, EventKind.RESTORE, item, cur, orig, "하차 · ${item.label} 원래 값으로")
            } else if (!same(cur, written)) {
                log(now, EventKind.RESTORE, item, cur, null, "하차 · ${item.label} 은 그새 바뀌어 그대로 둠")
            }
        }
        lastWritten.clear()
        return plan
    }

    // ---- 내부 ----

    private fun enforceCurrent(now: Long): List<GuardAction> =
        _current.entries.toList().filter { it.key.kind != ItemKind.CABIN_NOW }.flatMap { (item, value) -> evaluate(item, value, now) }

    private fun evaluate(item: ItemKey, value: Float, now: Long): List<GuardAction> {
        if (!isEnforced(item) || overrideActive || item in _halted) return emptyList()
        val limit = limitFor(item)
        if (value <= limit + EPS) return emptyList()
        val reason = reasonFor(item)

        val times = clampTimes.getOrPut(item) { ArrayDeque() }
        while (times.isNotEmpty() && now - times.first() >= WINDOW_MS) times.removeFirst()
        times.addLast(now)

        log(now, EventKind.CLAMP, item, value, limit, reason)
        val actions = mutableListOf<GuardAction>(write(item, value, limit, reason, EventKind.CLAMP))
        if (times.size >= MAX_CLAMPS) {
            _halted += item
            val msg = "${item.label} 가드 멈춤 · 60초에 ${MAX_CLAMPS}번 깎였어요. 누군가 계속 올리고 있어요"
            log(now, EventKind.HALT, item, null, null, msg)
            actions += GuardAction.Halted(item, msg)
        }
        return actions
    }

    private fun write(item: ItemKey, from: Float, to: Float, reason: String, kind: EventKind): GuardAction.Write {
        original.putIfAbsent(item, from)
        lastWritten[item] = to
        pendingEcho[item] = to
        _current[item] = to
        return GuardAction.Write(item, to, reason, kind)
    }

    private fun updateHeatTimer(seat: Seat, prev: Float?, value: Float, now: Long) {
        when {
            value <= 0f -> heatSince.remove(seat)
            // 꺼져 있었거나 멈춤 단계에서 쉬고 있었으면 지금부터 다시 잰다
            prev == null || prev <= stepDownFloor(seat) -> heatSince[seat] = now
        }
    }

    private fun log(now: Long, kind: EventKind, item: ItemKey?, from: Float?, to: Float?, text: String) {
        _events.addFirst(GuardEvent(now, kind, item, from, to, text))
        while (_events.size > MAX_EVENTS) _events.removeLast()
    }

    private fun same(a: Float, b: Float) = abs(a - b) < EPS

    companion object {
        const val WINDOW_MS = 60_000L
        const val MAX_CLAMPS = 3

        /** 실내가 이 온도 이상이면 열선 없이도 춥지 않다고 보고 멈춤 단계를 두지 않는다(쾌적 온도 범위에서 고른 값, 실차에서 조정 대상). */
        const val WARM_CABIN_C = 22f

        /** 가드가 끈 뒤 실내가 이 온도 아래로 내려가면 다시 춥다고 보고 멈춤 단계로 다시 켠다(실차에서 조정 대상). */
        const val COLD_AGAIN_C = 20f
        private const val EPS = 0.05f
        private const val MAX_EVENTS = 60
    }
}
