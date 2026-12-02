package com.moyeon.senseguard.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyeon.senseguard.GuardViewModel
import com.moyeon.senseguard.UiState
import com.moyeon.senseguard.engine.AlertMode
import com.moyeon.senseguard.engine.Seat

enum class Tab(val label: String) {
    HOME("홈"),
    RULES("프로필"),
    LOG("기록"),
}

private val HeaderHeight = 116.dp

@Composable
fun SenseGuardApp(vm: GuardViewModel, initialTab: Tab = Tab.HOME) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val ui = vm.ui
    Row(Modifier.fillMaxSize().background(C.Bg)) {
        Rail(tab, ui.sdkConnected) { tab = it }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp, end = 36.dp, top = 28.dp, bottom = 32.dp)) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Header(tab, ui)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        Tab.HOME -> HomeScreen(vm)
                        Tab.RULES -> ProfileScreen(vm)
                        Tab.LOG -> LogScreen(vm)
                    }
                }
            }
            // 알림은 제목 줄 위에 얹는다. 떠도 아래 화면이 밀리지 않는다.
            AlertToast(vm, Modifier.align(Alignment.TopCenter))
        }
    }
}

/** 왼쪽 메뉴. 로고, 화면 세 개, 차 연결 상태. */
@Composable
private fun Rail(tab: Tab, connected: Boolean, onSelect: (Tab) -> Unit) {
    Column(
        Modifier.width(168.dp).fillMaxHeight().padding(top = 24.dp, bottom = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(Modifier.size(104.dp))
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (t in Tab.entries) {
                val on = t == tab
                Column(
                    Modifier.size(width = 124.dp, height = 116.dp).clip(RoundedCornerShape(30.dp))
                        .background(if (on) C.Ink else Color.Transparent)
                        .selectable(selected = on, role = Role.Tab) { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    TabIcon(t, if (on) Color.White else C.Sub)
                    T(t.label, 21.sp, if (on) Color.White else C.Sub, if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (connected) C.Guard else C.Danger))
        Spacer(Modifier.height(8.dp))
        T(if (connected) "차와 연결됨" else "연결 안 됨", 18.sp, if (connected) C.Sub else C.Danger, maxLines = 1)
    }
}

/** 화면 제목 줄. 홈에서는 지금 지키고 있는지를 한 문장으로 말한다. */
@Composable
private fun Header(tab: Tab, ui: UiState) {
    val (title, sub, dot) = when (tab) {
        Tab.HOME -> when {
            !ui.sdkConnected -> Triple("차와 연결하고 있어요", "연결되면 바로 지키기 시작해요", C.Dim)
            ui.halted.isNotEmpty() -> Triple("가드가 멈춰 있어요", "누군가 계속 올리고 있어요. 아래에서 다시 지키기를 눌러 주세요", C.Danger)
            ui.overrideActive -> Triple("이번 주행만 풀려 있어요", "다음에 P단으로 돌아오면 다시 지켜요", C.Warn)
            ui.profile.guarded.isEmpty() -> Triple("지키는 자리가 없어요", "자리를 눌러 누가 앉는지 골라 주세요", C.Dim)
            ui.profile.guarded.size == Seat.entries.size -> Triple("모든 자리를 지키고 있어요", "화면을 닫아도 정해 둔 그대로 지켜요", C.Guard)
            ui.profile.guarded.size == 1 -> Triple("${ui.profile.guarded.first().label}을 지키고 있어요", "화면을 닫아도 정해 둔 그대로 지켜요", C.Guard)
            else -> Triple("${ui.profile.guarded.size}자리를 지키고 있어요", "화면을 닫아도 정해 둔 그대로 지켜요", C.Guard)
        }
        Tab.RULES -> Triple("프로필", "한 번 만들어 두면 탈 때 자리만 고르면 돼요", null)
        Tab.LOG -> Triple("기록", "가드가 한 일과 차와 주고받은 내용이에요", null)
    }
    Row(
        Modifier.fillMaxWidth().height(HeaderHeight).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (dot != null) Box(Modifier.size(18.dp).clip(CircleShape).background(dot))
                H(title, 46.sp)
            }
            T(sub, 24.sp, C.Sub, maxLines = 1)
        }
        ui.testInput?.let { Chip(it.take(34)) }
        GearChip(ui.gear)
    }
}

/**
 * 방금 한 일을 알리는 줄. «빛·글자» 프로필이면 깜빡여서 소리 없이도 눈에 띄게 한다.
 * 글자는 언제나 흰색이라 깜빡이는 동안에도 읽힌다.
 */
@Composable
private fun AlertToast(vm: GuardViewModel, modifier: Modifier) {
    val ui = vm.ui
    val alert = ui.alert ?: return
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier.fillMaxWidth().defaultMinSize(minHeight = HeaderHeight)
            .shadow(28.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
            .clip(shape).background(if (alert.warning) C.Danger else C.Ink)
            .clickable(role = Role.Button, onClickLabel = "알림 닫기") { vm.dismissAlert() },
    ) {
        if (ui.profile.alertMode == AlertMode.LIGHT_TEXT) {
            val blink = rememberInfiniteTransition(label = "alert")
            val flash by blink.animateFloat(0f, 0.34f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "alertA")
            Box(Modifier.matchParentSize().background((if (alert.warning) Color.White else C.Heat).copy(alpha = flash)))
        }
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = HeaderHeight).padding(start = 36.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!alert.warning) Box(Modifier.size(16.dp).clip(CircleShape).background(C.Heat))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T(alert.headline, 32.sp, Color.White, FontWeight.SemiBold, maxLines = 1)
                T(alert.detail, 24.sp, Color.White.copy(alpha = 0.86f), maxLines = 2)
            }
            T(if (alert.spoken) "말로 알림" else "자막 알림", 20.sp, Color.White.copy(alpha = 0.7f), maxLines = 1)
            Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 30.dp, vertical = 22.dp)) {
                T("닫기", 24.sp, Color.White, FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
