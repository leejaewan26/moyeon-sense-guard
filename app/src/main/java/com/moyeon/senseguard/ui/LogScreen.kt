package com.moyeon.senseguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyeon.senseguard.GuardViewModel
import com.moyeon.senseguard.UiState
import com.moyeon.senseguard.engine.EventKind
import com.moyeon.senseguard.engine.Seat
import com.moyeon.senseguard.fmtValue

@Composable
fun LogScreen(vm: GuardViewModel) {
    val ui = vm.ui
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight(), gap = 20.dp) {
            T("가드가 한 일", 28.sp, C.Sub, FontWeight.SemiBold, maxLines = 1)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                EventList(ui)
            }
        }
        Panel(Modifier.weight(1f).fillMaxHeight(), gap = 20.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                T("차와 주고받은 기록", 28.sp, C.Sub, FontWeight.SemiBold, Modifier.weight(1f), maxLines = 1)
                ui.heatBounds[Seat.DRIVER]?.let { T("앞자리 열선 범위 ${it.first}~${it.last}", 20.sp, C.Dim, maxLines = 1) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SdkLogList(ui)
            }
        }
    }
}

@Composable
private fun EventList(ui: UiState) {
    val shown = ui.events.filter { it.kind != EventKind.INFO }
    if (shown.isEmpty()) {
        T("아직 낮춘 적이 없어요", 26.sp, C.Ink, FontWeight.SemiBold)
        T("상한을 넘는 값이 들어오면 여기에 남아요.", 22.sp, C.Sub)
    }
    for (e in shown) {
        val color = when (e.kind) {
            EventKind.CLAMP, EventKind.STEP_DOWN, EventKind.REHEAT -> C.HeatInk
            EventKind.HALT -> C.Danger
            EventKind.OVERRIDE, EventKind.OVERRIDE_END -> C.Warn
            else -> C.Sub
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.padding(top = 12.dp).size(12.dp).clip(CircleShape).background(color))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val change = if (e.item != null && e.from != null && e.to != null)
                    "${e.item.label} ${fmtValue(e.item, e.from)} → ${fmtValue(e.item, e.to)}" else null
                if (change != null) T(change, 25.sp, C.Ink, FontWeight.SemiBold, maxLines = 1)
                T(e.text, 22.sp, if (change == null) C.Ink else C.Sub, maxLines = 2)
            }
            T(timeLabel(e.timeMs), 19.sp, C.Dim, maxLines = 1)
        }
    }
}

/** 차(Vehicle SDK)와 주고받은 호출 기록. 실패도 숨기지 않고 그대로 보인다. */
@Composable
private fun SdkLogList(ui: UiState) {
    if (ui.sdkLogs.isEmpty()) T("아직 기록이 없어요", 24.sp, C.Sub)
    for (l in ui.sdkLogs) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            T(if (l.ok) "성공" else "실패", 19.sp, if (l.ok) C.Guard else C.Danger, FontWeight.SemiBold, maxLines = 1)
            T(l.text, 20.sp, if (l.ok) C.Ink else C.Danger, modifier = Modifier.weight(1f), maxLines = 3)
            T(timeLabel(l.timeMs), 18.sp, C.Dim, maxLines = 1)
        }
    }
}
