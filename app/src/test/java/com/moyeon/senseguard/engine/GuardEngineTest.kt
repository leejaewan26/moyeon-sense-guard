package com.moyeon.senseguard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardEngineTest {

    private val driverHeat = ItemKey.heat(Seat.DRIVER)
    private val passengerHeat = ItemKey.heat(Seat.FRONT_PASSENGER)
    private val min = 60_000L

    /** 한 사람이 한 자리에만 앉은 프로필. 자리 하나의 동작을 볼 때 쓴다. */
    private fun only(
        seat: Seat = Seat.DRIVER, max: Int = 2, floor: Int = 1, minutes: Int = 10, temp: Float = 26f,
        alert: AlertMode = AlertMode.LIGHT_TEXT,
    ) = seated(seat to SeatRule(true, max, floor, minutes), temp = temp, alert = alert)

    /** 자리마다 다른 사람이 앉은 프로필. */
    private fun seated(vararg rules: Pair<Seat, SeatRule>, temp: Float = 26f, alert: AlertMode = AlertMode.LIGHT_TEXT) = GuardProfile(
        people = rules.map { (seat, rule) -> Person(seat.name, seat.label, rule) },
        sitting = rules.associate { (seat, _) -> seat to seat.name },
        cabinTempMaxC = temp, alertMode = alert,
    )

    private fun engine(profile: GuardProfile = only()) = GuardEngine(profile)

    private fun writes(actions: List<GuardAction>) = actions.filterIsInstance<GuardAction.Write>()

    @Test
    fun `상한을 넘으면 되돌리지 않고 상한까지 깎는다`() {
        val e = engine()
        e.onValue(driverHeat, 0f, 0)
        val out = e.onValue(driverHeat, 3f, 1_000)
        val w = writes(out).single()
        assertEquals(2f, w.value)
        assertEquals("내 설정 · 열선 최대 2단", w.reason)
        assertEquals(EventKind.CLAMP, e.events.first().kind)
    }

    @Test
    fun `상한 이하 값은 건드리지 않는다`() {
        val e = engine()
        assertTrue(e.onValue(driverHeat, 2f, 0).isEmpty())
        assertTrue(e.onValue(driverHeat, 1f, 10).isEmpty())
    }

    @Test
    fun `우리가 쓴 값의 메아리 콜백은 거른다`() {
        val e = engine()
        e.onValue(driverHeat, 3f, 0)
        val echo = e.onValue(driverHeat, 2f, 100)
        assertTrue(echo.isEmpty())
        assertEquals(1, e.events.count { it.kind == EventKind.CLAMP })
    }

    @Test
    fun `60초에 3회 깎으면 그 항목 가드는 멈춘다`() {
        val e = engine()
        repeat(3) { i ->
            e.onValue(driverHeat, 3f, i * 10_000L)
            e.onValue(driverHeat, 2f, i * 10_000L + 100) // 메아리
        }
        assertTrue(driverHeat in e.halted)
        assertEquals(EventKind.HALT, e.events.first().kind)
        // 멈춘 뒤에는 깎지 않는다
        assertTrue(writes(e.onValue(driverHeat, 3f, 35_000)).isEmpty())
        // 다른 항목은 영향 없음
        assertFalse(passengerHeat in e.halted)
    }

    @Test
    fun `60초가 지나 띄엄띄엄 깎이면 멈추지 않는다`() {
        val e = engine()
        repeat(3) { i ->
            e.onValue(driverHeat, 3f, i * 61_000L)
            e.onValue(driverHeat, 2f, i * 61_000L + 100)
        }
        assertTrue(e.halted.isEmpty())
    }

    @Test
    fun `멈춘 항목은 다시 켜면 바로 깎는다`() {
        val e = engine()
        repeat(3) { i -> e.onValue(driverHeat, 3f, i * 1_000L); e.onValue(driverHeat, 2f, i * 1_000L + 1) }
        e.onValue(driverHeat, 3f, 5_000)
        val out = e.rearm(driverHeat, 6_000)
        assertEquals(2f, writes(out).single().value)
        assertTrue(e.halted.isEmpty())
    }

    @Test
    fun `지키지 않는 자리는 건드리지 않는다`() {
        val e = engine(only(Seat.DRIVER))
        assertTrue(e.onValue(passengerHeat, 3f, 0).isEmpty())
        assertTrue(e.tick(60 * min).isEmpty())
        assertEquals(3f, e.current[passengerHeat])
    }

    @Test
    fun `자리마다 따로 건 상한으로 그 자리를 깎는다`() {
        val e = engine(seated(Seat.DRIVER to SeatRule(true, 2, 1), Seat.FRONT_PASSENGER to SeatRule(true, 1, 0)))
        assertEquals(2f, writes(e.onValue(driverHeat, 3f, 0)).single().value)
        assertEquals(1f, writes(e.onValue(passengerHeat, 3f, 0)).single().value)
        assertTrue(e.onValue(ItemKey.heat(Seat.REAR_LEFT), 3f, 0).isEmpty())
        assertTrue(e.onValue(ItemKey.heat(Seat.REAR_RIGHT), 3f, 0).isEmpty()) // 아무도 배정하지 않은 자리는 지키지 않는다
    }

    @Test
    fun `자동 하강은 자리마다 따로 재고 그 자리의 멈춤 단계에서 멈춘다`() {
        val e = engine(seated(Seat.DRIVER to SeatRule(true, 2, 1, 10), Seat.FRONT_PASSENGER to SeatRule(true, 2, 0, 10)))
        e.onValue(driverHeat, 2f, 0)
        e.onValue(passengerHeat, 2f, 5 * min)
        assertEquals(listOf(driverHeat to 1f), writes(e.tick(10 * min)).map { it.item to it.value })
        e.onValue(driverHeat, 1f, 10 * min + 100) // 메아리
        assertEquals(listOf(passengerHeat to 1f), writes(e.tick(15 * min)).map { it.item to it.value })
        e.onValue(passengerHeat, 1f, 15 * min + 100) // 메아리
        // 운전석은 1단에서 멈추고, 조수석만 꺼질 때까지 내려간다
        assertEquals(listOf(passengerHeat to 0f), writes(e.tick(25 * min)).map { it.item to it.value })
        assertTrue(e.tick(60 * min).isEmpty())
    }

    @Test
    fun `같은 사람이 자리를 옮기면 옮긴 자리에 그 사람 규칙이 걸리고 떠난 자리는 건드리지 않는다`() {
        val me = Person("me", "나", SeatRule(true, 1, 1, 5))
        val e = engine(GuardProfile(people = listOf(me), sitting = mapOf(Seat.DRIVER to "me")))
        assertEquals(1f, writes(e.onValue(driverHeat, 3f, 0)).single().value)
        e.onGear(Gear.P, 1_000)
        e.updateProfile(GuardProfile(people = listOf(me), sitting = mapOf(Seat.REAR_LEFT to "me")), 2_000)
        assertEquals(1f, writes(e.onValue(ItemKey.heat(Seat.REAR_LEFT), 3f, 3_000)).single().value)
        assertTrue(e.onValue(driverHeat, 3f, 4_000).isEmpty())
    }

    @Test
    fun `자리마다 그 사람의 내리는 간격으로 자동 하강한다`() {
        val e = engine(seated(Seat.DRIVER to SeatRule(true, 2, 1, 5), Seat.FRONT_PASSENGER to SeatRule(true, 2, 1, 10)))
        e.onValue(driverHeat, 2f, 0)
        e.onValue(passengerHeat, 2f, 0)
        assertEquals(listOf(driverHeat to 1f), writes(e.tick(5 * min)).map { it.item to it.value })
        e.onValue(driverHeat, 1f, 5 * min + 100) // 메아리
        assertEquals(listOf(passengerHeat to 1f), writes(e.tick(10 * min)).map { it.item to it.value })
    }

    @Test
    fun `추천 프로필은 화상 실험 시간보다 짧게 머문다`() {
        // 2단에 머무는 시간: 기본 10분(47°C 민감한 사람 18분 미만), 아이·어르신 5분(49°C 9분 30초 미만)
        assertTrue(Presets.BASIC.rule.autoStepDownMinutes < 18)
        assertTrue(Presets.CAREFUL.rule.autoStepDownMinutes < 9.5)
        // 3단은 어느 추천 프로필에서도 막는다(51°C 4분), 감각이 둔한 분은 1단만
        assertTrue(Presets.all.all { it.rule.maxHeatLevel <= 2 })
        assertEquals(1, Presets.INSENSATE.rule.maxHeatLevel)
    }

    @Test
    fun `기본 프로필은 네 자리를 모두 지킨다`() {
        val e = engine(GuardProfile())
        for (seat in Seat.entries) assertEquals(2f, writes(e.onValue(ItemKey.heat(seat), 3f, 0)).single().value)
    }

    @Test
    fun `실내 설정 온도 상한은 지키는 앞자리 구역만 낮춘다`() {
        val e = engine(only(Seat.FRONT_PASSENGER, temp = 26f))
        val w = writes(e.onValue(ItemKey.temp(Seat.FRONT_PASSENGER), 29f, 0)).single()
        assertEquals(26f, w.value)
        assertEquals("내 설정 · 실내 온도 최고 26°C", w.reason)
        // 지키지 않는 운전석 구역은 건드리지 않는다
        assertTrue(e.onValue(ItemKey.temp(Seat.DRIVER), 29f, 0).isEmpty())
        // 운전석을 지키면 운전석 구역도 낮춘다
        assertEquals(26f, writes(engine(only(Seat.DRIVER)).onValue(ItemKey.temp(Seat.DRIVER), 29f, 0)).single().value)
    }

    @Test
    fun `주행 중에는 풀 수 없고 P에서만 이번 주행만 풀기`() {
        val e = engine()
        e.onGear(Gear.D, 0)
        assertFalse(e.requestOverride(1))
        assertFalse(e.canEditProfile())
        e.onGear(Gear.P, 2)
        assertTrue(e.requestOverride(3))
        // 풀린 동안은 깎지 않는다(주행 중에도)
        e.onGear(Gear.D, 4)
        assertTrue(writes(e.onValue(driverHeat, 3f, 5)).isEmpty())
    }

    @Test
    fun `이번 주행만 풀기는 다음 P에서 끝나고 지금 값을 다시 깎는다`() {
        val e = engine()
        e.onGear(Gear.P, 0)
        e.requestOverride(1)
        e.onGear(Gear.D, 2)
        e.onValue(driverHeat, 3f, 3)
        val out = e.onGear(Gear.P, 4)
        assertFalse(e.overrideActive)
        assertEquals(2f, writes(out).single().value)
    }

    @Test
    fun `P에서 풀고 바로 P 신호가 다시 와도 풀린 상태는 유지된다`() {
        val e = engine()
        e.onGear(Gear.P, 0)
        e.requestOverride(1)
        e.onGear(Gear.P, 2)
        assertTrue(e.overrideActive)
    }

    @Test
    fun `주행 중에는 프로필을 바꿀 수 없다`() {
        val e = engine()
        e.onGear(Gear.D, 0)
        e.updateProfile(only(max = 3), 1)
        assertEquals(2, e.profile.rule(Seat.DRIVER).maxHeatLevel)
        e.onGear(Gear.P, 2)
        e.updateProfile(only(max = 1), 3)
        assertEquals(1, e.profile.rule(Seat.DRIVER).maxHeatLevel)
    }

    @Test
    fun `멈춤 단계가 0이면 자동 하강은 N분마다 한 단씩 꺼질 때까지 내린다`() {
        val e = engine(only(minutes = 10, floor = 0))
        e.onValue(driverHeat, 2f, 0)
        assertTrue(e.tick(9 * min).isEmpty())
        val first = writes(e.tick(10 * min)).single()
        assertEquals(1f, first.value)
        assertEquals("내 설정 · 10분 뒤 자동 하강", first.reason)
        e.onValue(driverHeat, 1f, 10 * min + 100) // 메아리
        assertTrue(e.tick(19 * min).isEmpty())
        assertEquals(0f, writes(e.tick(20 * min)).single().value)
        assertNull(e.heatOnSince(Seat.DRIVER))
        assertTrue(e.tick(40 * min).isEmpty())
    }

    @Test
    fun `자동 하강은 멈춤 단계에서 멈추고 꺼지지 않는다`() {
        val e = engine(only(minutes = 10)) // 기본 멈춤 단계 1
        e.onValue(driverHeat, 2f, 0)
        assertEquals(1f, writes(e.tick(10 * min)).single().value)
        e.onValue(driverHeat, 1f, 10 * min + 100) // 메아리
        assertNull(e.heatOnSince(Seat.DRIVER))
        assertTrue(e.tick(60 * min).isEmpty())
        assertEquals(1f, e.current[driverHeat])
    }

    @Test
    fun `멈춤 단계에서 쉬다가 다시 올리면 그때부터 시간을 잰다`() {
        val e = engine(only(minutes = 10))
        e.onValue(driverHeat, 1f, 0)
        assertTrue(e.tick(30 * min).isEmpty())
        e.onValue(driverHeat, 2f, 30 * min)
        assertTrue(e.tick(39 * min).isEmpty())
        assertEquals(1f, writes(e.tick(40 * min)).single().value)
    }

    @Test
    fun `실내가 22도 이상으로 따뜻하면 멈춤 단계를 두지 않고 꺼질 때까지 내린다`() {
        val e = engine(only(minutes = 10))
        e.onValue(ItemKey.now(Seat.DRIVER), 23f, 0)
        e.onValue(driverHeat, 2f, 0)
        assertEquals(1f, writes(e.tick(10 * min)).single().value)
        e.onValue(driverHeat, 1f, 10 * min + 100) // 메아리
        assertEquals(0f, writes(e.tick(20 * min)).single().value)
    }

    @Test
    fun `멈춤 단계에서 쉬다가 실내가 따뜻해지면 그때부터 재서 끈다`() {
        val e = engine(only(minutes = 10))
        e.onValue(ItemKey.now(Seat.DRIVER), 5f, 0)
        e.onValue(driverHeat, 1f, 0)
        assertTrue(e.tick(30 * min).isEmpty())          // 추운 동안은 1단 유지
        e.onValue(ItemKey.now(Seat.DRIVER), 22f, 30 * min)
        assertTrue(e.tick(30 * min).isEmpty())          // 따뜻해진 때부터 잰다
        assertTrue(e.tick(39 * min).isEmpty())
        assertEquals(0f, writes(e.tick(40 * min)).single().value)
    }

    @Test
    fun `실내 구역 중 하나라도 22도 아래면 따뜻하다고 보지 않는다`() {
        val e = engine()
        e.onValue(ItemKey.now(Seat.DRIVER), 24f, 0)
        e.onValue(ItemKey.now(Seat.FRONT_PASSENGER), 18f, 0)
        assertEquals(false, e.cabinWarm)
        assertEquals(1, e.stepDownFloor(Seat.DRIVER))
    }

    @Test
    fun `멈춤 단계는 상한보다 높을 수 없다`() {
        val e = engine(only(max = 1, floor = 2))
        assertEquals(1, e.stepDownFloor(Seat.DRIVER))
        e.onValue(driverHeat, 1f, 0)
        assertTrue(e.tick(60 * min).isEmpty())
    }

    @Test
    fun `깎인 뒤에도 자동 하강 시계는 처음 켠 시각부터 간다`() {
        val e = engine(only(minutes = 10))
        e.onValue(driverHeat, 0f, 0)
        e.onValue(driverHeat, 3f, 1 * min)
        e.onValue(driverHeat, 2f, 1 * min + 100)
        assertEquals(1f, writes(e.tick(11 * min)).single().value)
    }

    @Test
    fun `풀린 동안에는 자동 하강도 하지 않는다`() {
        val e = engine()
        e.onGear(Gear.P, 0)
        e.requestOverride(0)
        e.onValue(driverHeat, 3f, 0)
        assertTrue(e.tick(60 * min).isEmpty())
    }

    @Test
    fun `하차 복원은 지금 값이 우리가 쓴 값과 같을 때만`() {
        val e = engine()
        e.onValue(driverHeat, 3f, 0)          // 원래 3 → 2 로 깎음
        e.onValue(driverHeat, 2f, 1)          // 메아리
        e.onValue(passengerHeat, 3f, 0)       // 남의 자리, 안 씀
        val plan = e.restorePlan(10)
        assertEquals(1, plan.size)
        assertEquals(3f, plan.single().value)

        val e2 = engine()
        e2.onValue(driverHeat, 3f, 0)
        e2.onValue(driverHeat, 2f, 1)
        e2.onValue(driverHeat, 1f, 2)         // 그새 누군가 1 로 바꿈
        assertTrue(e2.restorePlan(10).isEmpty())
    }

    @Test
    fun `쓰기 실패 뒤 같은 값이 들어오면 메아리로 거르지 않는다`() {
        val e = engine()
        e.onValue(driverHeat, 3f, 0)
        e.onWriteFailed(driverHeat)
        // 실패했으니 차는 여전히 3 → 다시 들어오면 다시 깎는다
        assertEquals(2f, writes(e.onValue(driverHeat, 3f, 10)).single().value)
    }

    private val driverNow = ItemKey.now(Seat.DRIVER)
    private val passengerNow = ItemKey.now(Seat.FRONT_PASSENGER)

    @Test
    fun `지금 실내 온도는 상한 판정이나 쓰기 대상이 아니다`() {
        val e = engine()
        e.onValue(driverNow, 60f, 0)
        e.onGear(Gear.P, 1_000)
        val out = e.updateProfile(only(max = 1), 2_000)
        assertTrue(writes(out).none { it.item.kind == ItemKind.CABIN_NOW })
        assertEquals(60f, e.current[driverNow])
    }

    // ---- 다시 추워지면 다시 켜기 ----

    /** 실내가 따뜻해 가드가 운전석 열선을 1단 → 꺼짐으로 내린 상태를 만든다(10분 시점). */
    private fun guardTurnedOff(profile: GuardProfile = only(minutes = 10)): GuardEngine {
        val e = engine(profile)
        e.onValue(ItemKey.now(Seat.DRIVER), 23f, 0)
        e.onValue(driverHeat, 1f, 0)
        assertEquals(0f, writes(e.tick(10 * min)).single().value)
        e.onValue(driverHeat, 0f, 10 * min + 100) // 메아리
        return e
    }

    @Test
    fun `가드가 끈 자리는 실내가 20도 아래로 다시 추워지면 멈춤 단계로 다시 켠다`() {
        val e = guardTurnedOff()
        assertEquals(setOf(Seat.DRIVER), e.willReheat)
        e.onValue(ItemKey.now(Seat.DRIVER), 19f, 20 * min)
        val w = writes(e.tick(20 * min)).single()
        assertEquals(driverHeat, w.item)
        assertEquals(1f, w.value)
        assertEquals(EventKind.REHEAT, w.kind)
        assertEquals(EventKind.REHEAT, e.events.first().kind)
        assertTrue(e.willReheat.isEmpty())
        assertTrue(e.tick(60 * min).isEmpty()) // 추운 동안은 1단 유지
    }

    @Test
    fun `다시 켠 뒤 또 따뜻해지면 다시 끄고 또 기다린다`() {
        val e = guardTurnedOff()
        e.onValue(ItemKey.now(Seat.DRIVER), 19f, 20 * min)
        e.tick(20 * min)
        e.onValue(driverHeat, 1f, 20 * min + 100) // 메아리
        e.onValue(ItemKey.now(Seat.DRIVER), 23f, 30 * min)
        assertTrue(e.tick(30 * min).isEmpty())
        assertEquals(0f, writes(e.tick(40 * min)).single().value)
        assertEquals(setOf(Seat.DRIVER), e.willReheat)
    }

    @Test
    fun `20도와 22도 사이에서는 다시 켜지 않는다`() {
        val e = guardTurnedOff()
        e.onValue(ItemKey.now(Seat.DRIVER), 21f, 20 * min)
        assertTrue(e.tick(20 * min).isEmpty())
        e.onValue(ItemKey.now(Seat.DRIVER), 20f, 21 * min)
        assertTrue(e.tick(21 * min).isEmpty())
    }

    @Test
    fun `사람이 직접 끈 자리는 추워져도 다시 켜지 않는다`() {
        val e = engine(only(minutes = 10))
        e.onValue(ItemKey.now(Seat.DRIVER), 23f, 0)
        e.onValue(driverHeat, 1f, 0)
        e.onValue(driverHeat, 0f, 1 * min) // 사람이 끔
        e.onValue(ItemKey.now(Seat.DRIVER), 10f, 2 * min)
        assertTrue(e.tick(30 * min).isEmpty())
        assertTrue(e.willReheat.isEmpty())
    }

    @Test
    fun `가드가 끈 뒤 사람이 직접 켰다 끄면 그 뒤로는 다시 켜지 않는다`() {
        val e = guardTurnedOff()
        e.onValue(driverHeat, 1f, 11 * min) // 사람이 켬
        e.onValue(driverHeat, 0f, 12 * min) // 사람이 끔
        e.onValue(ItemKey.now(Seat.DRIVER), 10f, 13 * min)
        assertTrue(e.tick(30 * min).isEmpty())
    }

    @Test
    fun `풀어 둔 동안에는 다시 켜지 않는다`() {
        val e = guardTurnedOff()
        e.onGear(Gear.P, 11 * min)
        assertTrue(e.requestOverride(11 * min))
        e.onValue(ItemKey.now(Seat.DRIVER), 10f, 12 * min)
        assertTrue(e.tick(12 * min).isEmpty())
    }

    @Test
    fun `자리를 비우면 그 자리는 다시 켜지 않는다`() {
        val e = guardTurnedOff()
        e.updateProfile(only(seat = Seat.REAR_LEFT), 11 * min)
        e.onValue(ItemKey.now(Seat.DRIVER), 10f, 12 * min)
        assertTrue(e.tick(12 * min).isEmpty())
        assertTrue(e.willReheat.isEmpty())
    }
}
