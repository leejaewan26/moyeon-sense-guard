package com.moyeon.senseguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyeon.senseguard.GuardViewModel
import com.moyeon.senseguard.engine.AlertMode
import com.moyeon.senseguard.engine.GuardEngine
import com.moyeon.senseguard.engine.GuardProfile
import com.moyeon.senseguard.engine.Person
import com.moyeon.senseguard.engine.Presets
import com.moyeon.senseguard.engine.Seat
import com.moyeon.senseguard.engine.SeatRule
import com.moyeon.senseguard.engine.fmt

private const val MAX_PEOPLE = 8

@Composable
fun ProfileScreen(vm: GuardViewModel) {
    val ui = vm.ui
    var draft by remember { mutableStateOf(ui.profile) }
    LaunchedEffect(ui.profile) { draft = ui.profile }
    var selectedId by remember { mutableStateOf(ui.profile.people.first().id) }
    val enabled = ui.canEdit
    val dirty = draft != ui.profile
    val person = draft.people.firstOrNull { it.id == selectedId } ?: draft.people.first()
    fun edit(f: (Person) -> Person) {
        draft = draft.copy(people = draft.people.map { if (it.id == person.id) f(it) else it })
    }
    fun rule(f: (SeatRule) -> SeatRule) = edit { p ->
        val r = f(p.rule)
        p.copy(rule = r.copy(stepDownFloor = minOf(r.stepDownFloor, r.maxHeatLevel)))
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // 왼쪽: 사람 프로필 하나를 고르고 고친다
        Column(
            Modifier.weight(1.45f).fillMaxHeight().clip(RoundedCornerShape(36.dp)).background(C.Card).padding(horizontal = 40.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (p in draft.people) Tag(p.name, p.id == person.id) { selectedId = p.id }
                if (enabled && draft.people.size < MAX_PEOPLE) {
                    Tag("＋ 새 프로필", false) {
                        val id = "p${System.currentTimeMillis()}"
                        draft = draft.copy(people = draft.people + Person(id, "새 프로필", Presets.BASIC.rule))
                        selectedId = id
                    }
                }
            }
            Divider()
            Setting("이름", "누구의 기준인지 적어요") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(26.dp)).background(C.Fill).padding(horizontal = 28.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            person.name, { v -> edit { it.copy(name = v.take(12)) } },
                            enabled = enabled, singleLine = true,
                            textStyle = TextStyle(fontSize = 28.sp, fontFamily = Body, fontWeight = FontWeight.SemiBold, color = C.Ink),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Tag("지우기", false, enabled && draft.people.size > 1) {
                        val rest = draft.people.filter { it.id != person.id }
                        draft = draft.copy(people = rest, sitting = draft.sitting.filterValues { it != person.id })
                        selectedId = rest.first().id
                    }
                }
            }
            Divider()
            Setting("추천값으로 채우기", "화상 실험의 시간보다 짧게 잡은 값") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (preset in Presets.all) {
                        Box(Modifier.weight(1f)) { Tag(preset.name, person.rule == preset.rule, enabled, Modifier.fillMaxWidth()) { rule { preset.rule } } }
                    }
                }
            }
            Divider()
            Setting("열선은 몇 단까지", "넘으면 이 단계로 낮춰요") {
                Segmented(
                    (0..3).map { it to if (it == 0) "끔" else "${it}단" },
                    person.rule.maxHeatLevel, { v -> rule { it.copy(maxHeatLevel = v) } }, Modifier.fillMaxWidth(), enabled,
                )
            }
            Divider()
            Setting("몇 분마다 내릴까요", "켜 두면 한 단씩 내려요") {
                Segmented(
                    listOf(5, 10, 15, 20, 30).map { it to "${it}분" },
                    person.rule.autoStepDownMinutes, { v -> rule { it.copy(autoStepDownMinutes = v) } }, Modifier.fillMaxWidth(),
                    enabled && person.rule.maxHeatLevel > 0,
                )
            }
            Divider()
            Setting("추울 때 어디까지 내릴까요", "실내가 따뜻해지면 알아서 꺼요") {
                Segmented(
                    listOf(0 to "꺼질 때까지", 1 to "1단에서 멈춤", 2 to "2단에서 멈춤"),
                    minOf(person.rule.stepDownFloor, person.rule.maxHeatLevel), { v -> rule { it.copy(stepDownFloor = v) } }, Modifier.fillMaxWidth(),
                    enabled && person.rule.maxHeatLevel > 0, textSize = 23.sp,
                )
            }
            Divider()
            Setting("어느 자리에 앉나요", "홈에서 자리를 눌러도 고를 수 있어요") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (seat in Seat.entries) {
                        val mine = draft.sitting[seat] == person.id
                        Box(Modifier.weight(1f)) {
                            Tag(seat.label, mine, enabled, Modifier.fillMaxWidth()) {
                                draft = draft.copy(sitting = if (mine) draft.sitting - seat else draft.sitting + (seat to person.id))
                            }
                        }
                    }
                }
            }
        }

        // 오른쪽: 자리마다 누가 앉고 어떻게 지키는지, 모든 자리에 함께 걸리는 설정
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Panel(Modifier.weight(1f).fillMaxWidth(), pad = 36.dp, gap = 14.dp) {
                if (!enabled) Chip("주행 중에는 바꿀 수 없어요 · P단에서", C.Warn, C.WarnTint, dot = true)
                H("이렇게 지켜요", 34.sp)
                for (seat in Seat.entries) {
                    val who = draft.person(seat)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (who != null) C.HeatTint else C.Fill).padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(seat.label, 21.sp, C.Sub, modifier = Modifier.width(128.dp), maxLines = 1)
                            T(who?.name ?: "빈자리", 23.sp, if (who != null) C.Ink else C.Dim, FontWeight.SemiBold, Modifier.weight(1f), maxLines = 1)
                        }
                        T(ruleText(draft.rule(seat)), 19.sp, C.Sub, modifier = Modifier.padding(start = 128.dp), maxLines = 1)
                    }
                }
                Box(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        T("실내 온도 상한", 23.sp, C.Ink, FontWeight.SemiBold, maxLines = 1)
                        T("앞자리 설정 온도", 19.sp, C.Sub, maxLines = 1)
                    }
                    Stepper("−", enabled && draft.cabinTempMaxC > 18f) { draft = draft.copy(cabinTempMaxC = draft.cabinTempMaxC - 0.5f) }
                    H("${fmt(draft.cabinTempMaxC)}°C", 34.sp, if (enabled) C.Ink else C.Dim, Modifier.width(132.dp).padding(start = 14.dp))
                    Stepper("+", enabled && draft.cabinTempMaxC < 30f) { draft = draft.copy(cabinTempMaxC = draft.cabinTempMaxC + 0.5f) }
                }
                Segmented(
                    listOf(AlertMode.SOUND to "말로도 알려요", AlertMode.LIGHT_TEXT to "화면으로만"),
                    draft.alertMode, { draft = draft.copy(alertMode = it) }, Modifier.fillMaxWidth(), enabled, height = 76.dp, textSize = 23.sp,
                )
                T("실내가 ${fmt(GuardEngine.WARM_CABIN_C)}°C가 되면 열선을 끄고, 다시 추워지면 켜요. 기기 안에만 저장해요.", 19.sp, C.Sub)
            }
            ActionButton(
                if (dirty) "저장" else "저장됨", { vm.saveProfile(draft) }, Modifier.fillMaxWidth(),
                enabled = enabled && dirty, style = Btn.Primary,
                sub = if (!enabled) "P단에서 저장할 수 있어요" else if (dirty) "바로 적용돼요" else "바꾼 것이 없어요",
            )
            ActionButton("되돌리기", { draft = ui.profile }, Modifier.fillMaxWidth(), enabled = dirty)
        }
    }
}

@Composable
private fun Setting(title: String, hint: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.width(270.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T(title, 27.sp, C.Ink, FontWeight.SemiBold)
            T(hint, 20.sp, C.Sub)
        }
        Box(Modifier.weight(1f)) { control() }
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(2.dp).background(C.Fill))

/** 고르거나 누르는 둥근 칸. 고른 칸은 먹색으로 채운다. */
@Composable
private fun Tag(label: String, selected: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(76.dp).clip(RoundedCornerShape(24.dp)).background(if (selected) C.Ink else C.Fill).alpha(if (enabled) 1f else 0.45f)
            .selectable(selected = selected, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        T(label, 21.sp, if (selected) Color.White else C.Ink, if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

/** 온도를 0.5도씩 올리고 내리는 둥근 버튼. */
@Composable
private fun Stepper(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(68.dp).clip(CircleShape).background(C.Fill).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        T(label, 34.sp, C.Ink, FontWeight.SemiBold, maxLines = 1)
    }
}
