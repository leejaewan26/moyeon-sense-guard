package com.moyeon.senseguard.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyeon.senseguard.R
import com.moyeon.senseguard.engine.Gear
import com.moyeon.senseguard.engine.SeatRule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 색은 로고에서 왔다: 먹색(Ink)과 주황(Heat). 바탕은 밝게, 조작부는 먹색으로 둔다.
 * 나머지 색은 뜻으로만 쓴다. Guard = 지키는 중, Warn = 풀림·주행 중, Danger = 멈춤·실패.
 */
object C {
    val Bg = Color(0xFFF1F1EE)
    val Card = Color(0xFFFFFFFF)
    val Fill = Color(0xFFF1F1EE)
    val Line = Color(0xFFE2E3E5)
    val Ink = Color(0xFF0B0F14)
    val Sub = Color(0xFF5A636E)
    val Dim = Color(0xFF9AA2AC)
    val Heat = Color(0xFFFF8A5B)
    val HeatInk = Color(0xFFD4541F)
    val HeatTint = Color(0xFFFFF0E8)
    val Guard = Color(0xFF0E9A6B)
    val Warn = Color(0xFFB26A00)
    val WarnTint = Color(0xFFFFF3D6)
    val Danger = Color(0xFFD63B3B)
    val DangerTint = Color(0xFFFDEBEA)
}

/** 본문은 프리텐다드, 제목과 큰 숫자는 페이퍼로지. */
val Body = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
)
val Display = FontFamily(Font(R.font.paperlogy_extrabold, FontWeight.ExtraBold))

@Composable
fun SenseGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Ink, background = C.Bg, surface = C.Card,
            onBackground = C.Ink, onSurface = C.Ink,
        ),
        content = content,
    )
}

@Composable
fun T(
    text: String,
    size: TextUnit = 26.sp,
    color: Color = C.Ink,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) = Text(
    text, modifier = modifier, fontSize = size, color = color, fontWeight = weight, fontFamily = Body,
    lineHeight = size * 1.35f, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** 제목과 큰 숫자. 줄 간격을 좁게 잡는다. */
@Composable
fun H(
    text: String,
    size: TextUnit,
    color: Color = C.Ink,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) = Text(
    text, modifier = modifier, fontSize = size, color = color, fontWeight = FontWeight.ExtraBold, fontFamily = Display,
    lineHeight = size * 1.12f, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

@Composable
fun Logo(modifier: Modifier = Modifier) = Image(painterResource(R.drawable.ic_logo), contentDescription = "감각 가드", modifier = modifier)

/** 내용을 묶는 흰 판. 테두리는 상태를 알릴 때만 준다. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = C.Card,
    border: Color? = null,
    pad: Dp = 36.dp,
    gap: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(36.dp)
    Column(
        modifier
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(2.dp, border, shape) else Modifier)
            .padding(pad),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

enum class Btn { Primary, Plain, Danger }

/** 큰 버튼. 꺼져 있을 때도 [sub] 로 이유를 보여 준다. */
@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    sub: String? = null,
    style: Btn = Btn.Plain,
) {
    val shape = RoundedCornerShape(28.dp)
    val bg = when {
        !enabled -> C.Bg
        style == Btn.Primary -> C.Ink
        style == Btn.Danger -> C.Danger
        else -> C.Card
    }
    val fg = when {
        !enabled -> C.Dim
        style == Btn.Plain -> C.Ink
        else -> Color.White
    }
    Column(
        modifier
            .defaultMinSize(minHeight = 104.dp)
            .clip(shape)
            .background(bg)
            .then(if (!enabled || style == Btn.Plain) Modifier.border(2.dp, C.Line, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        T(label, 28.sp, fg, FontWeight.SemiBold, align = TextAlign.Center, maxLines = 1)
        if (sub != null) T(sub, 20.sp, if (!enabled || style == Btn.Plain) C.Sub else fg.copy(alpha = 0.75f), align = TextAlign.Center, maxLines = 1)
    }
}

/** 하나만 고르는 조작부. 고른 칸은 먹색으로 채운다. */
@Composable
fun <V> Segmented(
    options: List<Pair<V, String>>,
    selected: V,
    onSelect: (V) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 84.dp,
    textSize: TextUnit = 26.sp,
) {
    Row(
        modifier.clip(RoundedCornerShape(26.dp)).background(C.Fill).padding(6.dp).alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for ((value, label) in options) {
            val on = value == selected
            val bg by animateColorAsState(if (on) C.Ink else Color.Transparent, tween(160), label = "seg")
            Box(
                Modifier.weight(1f).height(height - 12.dp).clip(RoundedCornerShape(20.dp)).background(bg)
                    .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                T(label, textSize, if (on) Color.White else C.Sub, if (on) FontWeight.SemiBold else FontWeight.Normal, align = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** 상태를 알리는 작은 표시. 색만이 아니라 글로도 말한다. */
@Composable
fun Chip(label: String, color: Color = C.Sub, tint: Color = C.Fill, dot: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(tint).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (dot) Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        T(label, 22.sp, color, FontWeight.SemiBold, maxLines = 1)
    }
}

/** 기어 상태. 주행 중이면 규칙이 잠겨 있다는 것까지 말한다. */
@Composable
fun GearChip(gear: Gear) {
    val driving = gear != Gear.P && gear != Gear.UNKNOWN
    val known = gear != Gear.UNKNOWN
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(C.Card).border(2.dp, C.Line, RoundedCornerShape(50))
            .padding(start = 8.dp, end = 26.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (driving) C.Warn else if (known) C.Ink else C.Dim), contentAlignment = Alignment.Center) {
            T(if (known) gear.label else "–", 24.sp, Color.White, FontWeight.SemiBold, maxLines = 1)
        }
        T(
            when {
                driving -> "주행 중 · 잠김"
                known -> "정차"
                else -> "기어 확인 중"
            },
            24.sp, if (driving) C.Warn else C.Ink, FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/**
 * 열선 단계 막대. [level] 까지 채우고, [limit] 을 넘는 칸은 빗금으로 잠겼음을 보인다.
 * [limit] 이 null 이면(풀린 상태) 잠긴 칸이 없다.
 */
@Composable
fun HeatGauge(
    level: Int,
    limit: Int?,
    max: Int,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    labels: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 1..max) {
                val on = level >= i
                val locked = limit != null && i > limit
                val fill by animateColorAsState(if (on) C.Heat else C.Fill, tween(250), label = "heat")
                Box(
                    Modifier.weight(1f).height(height).clip(RoundedCornerShape(50)).background(fill)
                        .then(
                            if (locked && !on) Modifier.drawBehind {
                                val step = 14.dp.toPx()
                                var x = -size.height
                                while (x < size.width) {
                                    drawLine(Color(0xFFCDD0D4), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 2.5.dp.toPx())
                                    x += step
                                }
                            } else Modifier,
                        ),
                )
            }
        }
        if (labels) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in 1..max) {
                val locked = limit != null && i > limit
                T(
                    when {
                        locked -> "${i}단 · 잠김"
                        limit == i -> "${i}단 · 상한"
                        else -> "${i}단"
                    },
                    20.sp, if (locked) C.Dim else C.Sub, modifier = Modifier.weight(1f), align = TextAlign.Center, maxLines = 1,
                )
            }
        }
    }
}

/** 남은 양을 보이는 가는 막대. */
@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(C.Fill)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(50)).background(color))
    }
}

/** 왼쪽 메뉴 그림. 글과 함께 쓰는 장식이라 따로 읽어 주지 않는다. */
@Composable
fun TabIcon(tab: Tab, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(36.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            Tab.HOME -> { // 방패
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.08f)
                    lineTo(w * 0.88f, h * 0.22f)
                    lineTo(w * 0.88f, h * 0.5f)
                    quadraticBezierTo(w * 0.86f, h * 0.8f, w * 0.5f, h * 0.94f)
                    quadraticBezierTo(w * 0.14f, h * 0.8f, w * 0.12f, h * 0.5f)
                    lineTo(w * 0.12f, h * 0.22f)
                    close()
                }
                drawPath(p, color, style = stroke)
            }
            Tab.RULES -> { // 사람
                drawCircle(color, w * 0.19f, Offset(w * 0.5f, h * 0.28f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.92f)
                    quadraticBezierTo(w * 0.12f, h * 0.58f, w * 0.5f, h * 0.58f)
                    quadraticBezierTo(w * 0.88f, h * 0.58f, w * 0.88f, h * 0.92f)
                }
                drawPath(p, color, style = stroke)
            }
            Tab.LOG -> { // 목록
                for (y in listOf(0.24f, 0.5f, 0.76f)) {
                    drawCircle(color, w * 0.06f, Offset(w * 0.14f, h * y))
                    drawLine(color, Offset(w * 0.34f, h * y), Offset(w * 0.9f, h * y), stroke.width, StrokeCap.Round)
                }
            }
        }
    }
}

private val clock = SimpleDateFormat("HH:mm:ss", Locale.KOREA)

fun timeLabel(ms: Long): String = clock.format(Date(ms))

/** 열선 값을 사람 말로. 차가 음수를 통풍 단계로 돌려줄 수 있다(에뮬레이터 앞좌석 범위 -3~3). */
fun heatLabel(v: Float?): String = when {
    v == null -> "–"
    v < 0f -> "통풍 ${(-v).toInt()}"
    v.toInt() == 0 -> "꺼짐"
    else -> "${v.toInt()}단"
}

/** 규칙 하나를 한 줄로. */
fun ruleText(r: SeatRule): String = when {
    !r.guard -> "지키지 않아요"
    r.maxHeatLevel == 0 -> "열선을 켜지 않아요"
    r.stepDownFloor >= r.maxHeatLevel -> "최대 ${r.maxHeatLevel}단 · 추우면 그대로"
    r.stepDownFloor == 0 -> "최대 ${r.maxHeatLevel}단 · ${r.autoStepDownMinutes}분마다 꺼질 때까지"
    else -> "최대 ${r.maxHeatLevel}단 · ${r.autoStepDownMinutes}분마다 · ${r.stepDownFloor}단 유지"
}

fun mmss(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
