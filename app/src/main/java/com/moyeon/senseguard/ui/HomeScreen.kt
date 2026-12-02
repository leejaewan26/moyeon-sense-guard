package com.moyeon.senseguard.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyeon.senseguard.GuardViewModel
import com.moyeon.senseguard.UiState
import com.moyeon.senseguard.engine.Gear
import com.moyeon.senseguard.engine.GuardEngine
import com.moyeon.senseguard.engine.ItemKey
import com.moyeon.senseguard.engine.Seat
import com.moyeon.senseguard.engine.fmt

@Composable
fun HomeScreen(vm: GuardViewModel) {
    val ui = vm.ui
    val driving = ui.gear != Gear.P && ui.gear != Gear.UNKNOWN
    // 누가 앉는지 고르는 중인 자리. 주행 중에는 고를 수 없다.
    var picking by remember { mutableStateOf<Seat?>(null) }
    val pick: (Seat) -> Unit = { if (ui.canEdit) picking = it }
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // 왼쪽: 위에서 내려다본 차와 네 자리
        Column(Modifier.weight(1.75f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            for (item in ui.halted) HaltedRow(item) { vm.rearm(item) }
            Row(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(C.Card).padding(horizontal = 36.dp, vertical = 30.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SeatInfo(ui, Seat.DRIVER, Modifier.weight(1f).fillMaxWidth(), Alignment.Start, pick)
                    SeatInfo(ui, Seat.REAR_LEFT, Modifier.weight(1f).fillMaxWidth(), Alignment.Start, pick)
                }
                CarTop(ui, Modifier.fillMaxHeight().aspectRatio(0.44f), pick)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SeatInfo(ui, Seat.FRONT_PASSENGER, Modifier.weight(1f).fillMaxWidth(), Alignment.End, pick)
                    SeatInfo(ui, Seat.REAR_RIGHT, Modifier.weight(1f).fillMaxWidth(), Alignment.End, pick)
                }
            }
        }
        // 오른쪽: 실내 온도와 버튼. 버튼은 언제나 같은 자리에 있다.
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            CabinCard(ui, Modifier.weight(1f).fillMaxWidth())
            ActionButton(
                if (ui.overrideActive) "이번 주행만 풀려 있어요" else "이번 주행만 풀기", vm::requestOverride, Modifier.fillMaxWidth(),
                enabled = ui.canOverride,
                sub = when {
                    ui.overrideActive -> "다음에 P단으로 돌아오면 다시 지켜요"
                    ui.gear != Gear.P -> "P단에서만 풀 수 있어요"
                    else -> "본인만 · 다음 P단에서 다시 지켜요"
                },
            )
            ActionButton(
                "내릴 때 원래 값으로", vm::restoreOnExit, Modifier.fillMaxWidth(),
                enabled = ui.canEdit && !driving,
                sub = if (driving) "정차한 뒤에 할 수 있어요" else "가드가 낮춘 값만 되돌려요",
            )
        }
    }
    picking?.let { seat ->
        PersonPicker(ui, seat, onClose = { picking = null }) { id ->
            val sitting = if (id == null) ui.profile.sitting - seat else ui.profile.sitting + (seat to id)
            vm.saveProfile(ui.profile.copy(sitting = sitting))
            picking = null
        }
    }
    }
}

/** 그 자리에 누가 앉는지 고른다. 프로필을 고르면 그 사람 기준이 바로 그 자리에 걸린다. */
@Composable
private fun PersonPicker(ui: UiState, seat: Seat, onClose: () -> Unit, onPick: (String?) -> Unit) {
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp)).background(Color(0x8C0B0F14)).clickable(onClickLabel = "닫기", onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(820.dp).clip(RoundedCornerShape(36.dp)).background(C.Card).clickable(enabled = false) {}.padding(36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            H("${seat.label}에 누가 앉나요", 38.sp)
            T("프로필을 고르면 그 사람 기준으로 지켜요", 23.sp, C.Sub, modifier = Modifier.padding(bottom = 8.dp))
            Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val current = ui.profile.sitting[seat]
                for (p in ui.profile.people) PickRow(p.name, ruleText(p.rule), p.id == current) { onPick(p.id) }
                PickRow("비워 두기", "이 자리는 건드리지 않아요", current == null) { onPick(null) }
            }
        }
    }
}

@Composable
private fun PickRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 96.dp).clip(shape).background(if (selected) C.Ink else C.Fill)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 28.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(title, 28.sp, if (selected) Color.White else C.Ink, FontWeight.SemiBold, Modifier.weight(1f), maxLines = 1)
        T(sub, 22.sp, if (selected) Color.White.copy(alpha = 0.8f) else C.Sub, maxLines = 1)
    }
}

/** 자리마다 차 그림에서 차지하는 칸(왼쪽, 위, 너비, 높이 비율). 차 앞이 위쪽이다. */
private val seatBox = mapOf(
    Seat.DRIVER to floatArrayOf(0.225f, 0.405f, 0.255f, 0.165f),
    Seat.FRONT_PASSENGER to floatArrayOf(0.52f, 0.405f, 0.255f, 0.165f),
    Seat.REAR_LEFT to floatArrayOf(0.225f, 0.61f, 0.255f, 0.165f),
    Seat.REAR_RIGHT to floatArrayOf(0.52f, 0.61f, 0.255f, 0.165f),
)

/** 위에서 내려다본 차. 자리는 열선 단계만큼 주황으로 물들고, 지키지 않는 자리는 비워 둔다. */
@Composable
private fun CarTop(ui: UiState, modifier: Modifier, onPick: (Seat) -> Unit) {
    BoxWithConstraints(modifier) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val cw = size.width
            val ch = size.height
            val edge = Color(0xFFCFD3D8)
            val glass = Color(0xFFAAB3BD)
            val tire = Color(0xFF2B3138)
            fun rr(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
                drawRoundRect(color, Offset(cw * x, ch * y), Size(cw * w, ch * h), CornerRadius(cw * r))

            // 바퀴: 차체 밖으로 살짝 보이는 만큼만
            for (y in listOf(0.135f, 0.715f)) {
                rr(tire, 0.035f, y, 0.07f, 0.125f, 0.03f)
                rr(tire, 0.895f, y, 0.07f, 0.125f, 0.03f)
            }
            // 차체: 앞(위)은 둥글고 좁게, 뒤는 조금 각지게
            val shell = Path().apply {
                moveTo(cw * 0.5f, 0f)
                cubicTo(cw * 0.78f, 0f, cw * 0.93f, ch * 0.035f, cw * 0.93f, ch * 0.15f)
                lineTo(cw * 0.94f, ch * 0.86f)
                cubicTo(cw * 0.94f, ch * 0.965f, cw * 0.84f, ch, cw * 0.5f, ch)
                cubicTo(cw * 0.16f, ch, cw * 0.06f, ch * 0.965f, cw * 0.06f, ch * 0.86f)
                lineTo(cw * 0.07f, ch * 0.15f)
                cubicTo(cw * 0.07f, ch * 0.035f, cw * 0.22f, 0f, cw * 0.5f, 0f)
                close()
            }
            drawPath(shell, Brush.verticalGradient(listOf(Color(0xFFF3F4F5), Color(0xFFE3E5E8))))
            drawPath(shell, edge, style = Stroke(2.dp.toPx()))
            // 사이드 미러
            rr(Color(0xFFE3E5E8), 0.0f, 0.325f, 0.10f, 0.026f, 0.02f)
            rr(Color(0xFFE3E5E8), 0.90f, 0.325f, 0.10f, 0.026f, 0.02f)
            // 전조등과 후미등
            rr(Color(0xFFCBD9EA), 0.19f, 0.034f, 0.17f, 0.016f, 0.02f)
            rr(Color(0xFFCBD9EA), 0.64f, 0.034f, 0.17f, 0.016f, 0.02f)
            rr(Color(0xFFE2574F), 0.13f, 0.962f, 0.22f, 0.016f, 0.02f)
            rr(Color(0xFFE2574F), 0.65f, 0.962f, 0.22f, 0.016f, 0.02f)
            // 보닛 주름
            drawLine(edge, Offset(cw * 0.31f, ch * 0.06f), Offset(cw * 0.25f, ch * 0.235f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(edge, Offset(cw * 0.69f, ch * 0.06f), Offset(cw * 0.75f, ch * 0.235f), 2.dp.toPx(), StrokeCap.Round)
            // 유리(앞 유리·옆 창·뒷유리가 이어진 띠)
            val green = Path().apply {
                moveTo(cw * 0.15f, ch * 0.30f)
                quadraticBezierTo(cw * 0.5f, ch * 0.225f, cw * 0.85f, ch * 0.30f)
                lineTo(cw * 0.87f, ch * 0.84f)
                quadraticBezierTo(cw * 0.5f, ch * 0.905f, cw * 0.13f, ch * 0.84f)
                close()
            }
            drawPath(green, glass)
            // 지붕을 걷어 낸 실내
            val cabin = Path().apply {
                moveTo(cw * 0.20f, ch * 0.345f)
                quadraticBezierTo(cw * 0.5f, ch * 0.30f, cw * 0.80f, ch * 0.345f)
                lineTo(cw * 0.81f, ch * 0.795f)
                quadraticBezierTo(cw * 0.5f, ch * 0.835f, cw * 0.19f, ch * 0.795f)
                close()
            }
            drawPath(cabin, Color(0xFFF7F7F8))
            // 대시보드
            drawPath(
                Path().apply {
                    moveTo(cw * 0.20f, ch * 0.345f)
                    quadraticBezierTo(cw * 0.5f, ch * 0.30f, cw * 0.80f, ch * 0.345f)
                    lineTo(cw * 0.80f, ch * 0.372f)
                    quadraticBezierTo(cw * 0.5f, ch * 0.335f, cw * 0.20f, ch * 0.372f)
                    close()
                },
                Color(0xFF3A414A),
            )
            // 문 경계선
            for (y in listOf(0.36f, 0.585f, 0.80f)) {
                drawLine(edge, Offset(cw * 0.075f, ch * y), Offset(cw * 0.135f, ch * y), 2.dp.toPx(), StrokeCap.Round)
                drawLine(edge, Offset(cw * 0.865f, ch * y), Offset(cw * 0.925f, ch * y), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        for (seat in Seat.entries) {
            val b = seatBox.getValue(seat)
            val rule = ui.profile.rule(seat)
            val value = ui.values[ItemKey.heat(seat)]
            val level = value?.toInt()?.coerceAtLeast(0) ?: 0
            val fill by animateColorAsState(
                when {
                    level <= 0 -> Color.White
                    level == 1 -> Color(0xFFFFD2BE)
                    level == 2 -> Color(0xFFFFAE8C)
                    else -> C.Heat
                },
                tween(300), label = "seat",
            )
            val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
            Box(Modifier.offset(w * b[0], h * b[1]).size(w * b[2], h * b[3]).alpha(if (rule.guard) 1f else 0.5f).clickable(onClickLabel = "${seat.label}에 앉는 사람 고르기") { onPick(seat) }) {
                // 방석과 등받이
                Column(Modifier.fillMaxSize().clip(shape).background(fill).border(2.dp, Color(0xFFCFD3D8), shape)) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (level > 0) H("$level", 42.sp, C.Ink)
                        else if (ui.occupied[seat] == true) Box(Modifier.size(12.dp).clip(CircleShape).background(C.Dim))
                    }
                    Box(Modifier.fillMaxWidth().height(h * b[3] * 0.26f).background(Color(0x1A000000)))
                }
                // 머리 받침
                Box(
                    Modifier.align(Alignment.BottomCenter).offset(y = h * 0.012f).size(w * b[2] * 0.5f, h * 0.026f)
                        .clip(RoundedCornerShape(50)).background(Color(0xFF8D96A0)),
                )
            }
        }
        // 운전대
        Canvas(Modifier.offset(w * 0.2925f, h * 0.362f).size(w * 0.12f)) {
            drawCircle(Color(0xFF2B3138), style = Stroke(5.dp.toPx()))
            drawLine(Color(0xFF2B3138), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 4.dp.toPx())
        }
    }
}

/** 차 그림 옆에 두는 자리 하나의 설명: 지금 몇 단이고, 어디까지 허용되고, 언제 내려가는지. */
@Composable
private fun SeatInfo(ui: UiState, seat: Seat, modifier: Modifier, align: Alignment.Horizontal, onPick: (Seat) -> Unit) {
    val rule = ui.profile.rule(seat)
    val item = ItemKey.heat(seat)
    val value = ui.values[item]
    val level = value?.toInt()?.coerceAtLeast(0) ?: 0
    val floor = if (ui.cabinWarm) 0 else minOf(rule.stepDownFloor, rule.maxHeatLevel)
    val remain = ui.stepDownRemainingSec[seat]
    val halted = item in ui.halted
    val textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Start
    val who = listOfNotNull(ui.profile.person(seat)?.name ?: "빈자리", if (ui.occupied[seat] == true) "앉아 있음" else null).joinToString(" · ")
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = "${seat.label}에 앉는 사람 고르기") { onPick(seat) },
        horizontalAlignment = align, verticalArrangement = Arrangement.Center,
    ) {
        T(seat.label, 28.sp, if (rule.guard) C.Ink else C.Sub, FontWeight.SemiBold, maxLines = 1)
        T(who, 20.sp, if (rule.guard) C.HeatInk else C.Sub, if (rule.guard) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        H(heatLabel(value), 92.sp, if (rule.guard && level > 0) C.Ink else C.Dim)
        Spacer(Modifier.height(12.dp))
        when {
            !rule.guard -> Chip("눌러서 고르기")
            halted -> Chip("멈춤", C.Danger, C.DangerTint, dot = true)
            ui.overrideActive -> Chip("풀림", C.Warn, C.WarnTint)
            rule.maxHeatLevel == 0 -> Chip("켜지 않아요", C.HeatInk, C.HeatTint)
            else -> Chip("최대 ${rule.maxHeatLevel}단", C.HeatInk, C.HeatTint)
        }
        Spacer(Modifier.height(14.dp))
        T(
            when {
                !rule.guard -> "건드리지 않아요"
                remain != null && level > 1 -> "${mmss(remain)} 뒤 ${level - 1}단으로"
                remain != null -> "${mmss(remain)} 뒤 꺼져요"
                halted -> "계속 올려서 멈췄어요"
                ui.overrideActive -> "지금은 그대로 둬요"
                rule.maxHeatLevel == 0 -> "켜면 바로 꺼요"
                seat in ui.willReheat -> "추워지면 다시 켜요"
                level > 0 && level <= floor -> "추운 동안 ${level}단 유지"
                floor > 0 -> "${rule.autoStepDownMinutes}분마다 ${floor}단까지"
                else -> "${rule.autoStepDownMinutes}분마다 꺼질 때까지"
            },
            22.sp, if (remain != null) C.HeatInk else C.Sub, if (remain != null) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.fillMaxWidth(), align = textAlign, maxLines = 1,
        )
    }
}

/** 지금 실내 온도. 추운 동안은 열선을 멈춤 단계에서 유지하고, 따뜻해지면 끝까지 내린다는 것을 알린다. */
@Composable
private fun CabinCard(ui: UiState, modifier: Modifier) {
    val coldest = listOf(Seat.DRIVER, Seat.FRONT_PASSENGER).mapNotNull { ui.values[ItemKey.now(it)] }.minOrNull()
    val warmAt = fmt(GuardEngine.WARM_CABIN_C)
    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("지금 실내", 28.sp, C.Sub, FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (coldest != null) Chip(if (ui.cabinWarm) "따뜻해요" else "추워요", if (ui.cabinWarm) C.Guard else C.Sub, C.Fill, dot = true)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            H(coldest?.let { fmt(it) } ?: "–", 124.sp, C.Ink, Modifier.alignByBaseline())
            if (coldest != null) H("°C", 52.sp, C.Ink, Modifier.alignByBaseline())
        }
        Spacer(Modifier.weight(1f))
        T(
            when {
                coldest == null -> "차가 실내 온도를 알려 주면 여기에 보여요"
                ui.cabinWarm -> "따뜻해서 열선을 꺼질 때까지 내려요. ${fmt(GuardEngine.COLD_AGAIN_C)}°C 아래로 식으면 다시 켜요"
                else -> "추운 동안은 열선을 끄지 않고 낮은 단계로 둬요. ${warmAt}°C가 되면 알아서 꺼요"
            },
            22.sp, C.Sub, maxLines = 3,
        )
        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.Fill).padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T("설정 온도 상한", 21.sp, C.Sub, maxLines = 1)
            Spacer(Modifier.weight(1f))
            T("${fmt(ui.profile.cabinTempMaxC)}°C", 26.sp, C.Ink, FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** 60초에 3번 낮춰 멈춘 항목. 다시 지키게 하는 버튼을 바로 옆에 둔다. */
@Composable
private fun HaltedRow(item: ItemKey, onRearm: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(C.DangerTint).padding(start = 26.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T("${item.label} 가드가 멈췄어요", 26.sp, C.Danger, FontWeight.SemiBold, maxLines = 1)
            T("60초에 3번 낮췄어요. 누군가 계속 올리고 있을 수 있어요.", 20.sp, C.Ink, maxLines = 2)
        }
        ActionButton("다시 지키기", onRearm, Modifier.width(220.dp), style = Btn.Danger)
    }
}
