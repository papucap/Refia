package cz.refia.watch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.refia.watch.timer.*
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------ paleta z designu
private val Bg = Color(0xFF111318)
private val CardBg = Color(0xFF1E222C)
private val KeyGray = Color(0xFF3C4152)
private val Green = Color(0xFF2EA55A)
private val YellowCard = Color(0xFFF5C400)
private val RedCard = Color(0xFFD92B2B)
private val AlertRed = Color(0xFFFF5252)
private val TileWhite = Color(0xFFF2F2F2)
private val Subtle = Color(0xFF8A90A0)
private val LightText = Color(0xFFC9CDD6)
private val White = Color.White
private val Black = Color.Black
private val CursorBlue = Color(0xFF3B82F6)

// Design je kreslený pro Large Round (227 dp) – vše se škáluje podle skutečné velikosti displeje.
private val LocalScale = compositionLocalOf { 1f }
@Composable private fun u(v: Number): Dp = (v.toFloat() * LocalScale.current).dp
@Composable private fun t(v: Number): TextUnit = (v.toFloat() * LocalScale.current).sp

@Composable
fun MatchTimerScreen(vm: MatchTimerViewModel = viewModel()) {
    val s = vm.state.collectAsStateWithLifecycle().value
    val cfg = LocalConfiguration.current
    val scale = minOf(cfg.screenWidthDp, cfg.screenHeightDp) / 227f

    // Hardwarové "zpět": v rozepsané události o krok zpět, za běhu zápasu nedělá nic (ochrana).
    BackHandler(enabled = s.eventStep != null || s.teamPickerFor != null || s.menuOpen || s.phase.isPlaying) {
        when {
            s.eventStep != null -> vm.eventBack()
            s.teamPickerFor != null -> vm.closeTeamPicker()
            s.menuOpen -> vm.closeMenu()
        }
    }

    CompositionLocalProvider(LocalScale provides scale) {
        Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
            val picker = s.teamPickerFor
            when {
                s.eventStep == EventStep.CHOOSE_TYPE -> EventTypeScreen(vm)
                s.eventStep == EventStep.KEYPAD -> s.pending?.let { KeypadScreen(it, vm) }
                s.eventStep == EventStep.CONFIRM -> s.lastSaved?.let { ConfirmScreen(it, vm) }
                picker != null -> TeamPicker(picker, vm)
                s.menuOpen && s.phase.isPlaying -> MenuScreen(s, vm)
                else -> when (s.phase) {
                    MatchPhase.PRE_MATCH -> StartScreen(s, vm)
                    MatchPhase.HALF_TIME -> HalfTimeScreen(s, vm)
                    MatchPhase.FINISHED -> FinishedScreen(s, vm)
                    else -> TimerScreen(s, vm)
                }
            }
        }
    }
}

// ================================================================== 1. START ZÁPASU
@Composable
private fun StartScreen(s: MatchState, vm: MatchTimerViewModel) {
    Column(Modifier.fillMaxSize().padding(top = u(10)), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt("START ZÁPASU", 10.5, Subtle, FontWeight.SemiBold)
        Gap(17)
        TeamRow("DOMÁCÍ", s.homeName) { vm.openTeamPicker(TeamSide.HOME) }
        Gap(8)
        TeamRow("HOSTÉ", s.awayName) { vm.openTeamPicker(TeamSide.AWAY) }
        Gap(8)
        Row(
            Modifier.width(u(156)).height(u(30)).clip(RoundedCornerShape(u(9))).background(CardBg)
                .clickable(onClick = vm::cycleHalfLength).padding(horizontal = u(10)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Txt("Poločas", 11.5, Subtle, align = TextAlign.Start, modifier = Modifier.weight(1f))
            Txt(if (s.halfMinutes == 1) "1 min (test)" else "${s.halfMinutes} min", 12.5, White, FontWeight.Bold)
        }
        Gap(11)
        Box(
            Modifier.width(u(156)).height(u(40)).clip(RoundedCornerShape(u(20))).background(Green)
                .clickable(onClick = vm::startMatch),
            contentAlignment = Alignment.Center
        ) { Txt("START ZÁPASU", 12.5, White, FontWeight.ExtraBold) }
    }
}

@Composable
private fun TeamRow(label: String, name: String, onClick: () -> Unit) {
    Row(
        Modifier.width(u(156)).height(u(30)).clip(RoundedCornerShape(u(9))).background(CardBg)
            .clickable(onClick = onClick).padding(horizontal = u(10)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Txt(label, 6.5, Subtle, FontWeight.SemiBold, align = TextAlign.Start)
            Txt(name, 12.5, White, FontWeight.Bold, align = TextAlign.Start)
        }
        Txt("›", 16, Subtle)
    }
}

/** Výběr týmu (šipka › v designu). Později sem přijdou týmy ze Supabase. */
@Composable
private fun TeamPicker(side: TeamSide, vm: MatchTimerViewModel) {
    LazyColumn(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = u(26), bottom = u(40)),
        verticalArrangement = Arrangement.spacedBy(u(6))
    ) {
        item { Txt(if (side == TeamSide.HOME) "DOMÁCÍ" else "HOSTÉ", 10.5, LightText, FontWeight.Bold) }
        items(TEAM_PRESETS) { name -> PickRow(name, CardBg) { vm.pickTeam(side, name) } }
        item { PickRow("‹ ZPĚT", KeyGray) { vm.closeTeamPicker() } }
    }
}

@Composable
private fun PickRow(text: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.width(u(156)).height(u(30)).clip(RoundedCornerShape(u(9))).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Txt(text, 12, White, FontWeight.Bold) }
}

// ================================================================== 2. ČASOMÍRA
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimerScreen(s: MatchState, vm: MatchTimerViewModel) {
    var drag by remember { mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { u(36).toPx() }

    val label = when {
        s.isPaused -> "PAUZA"
        s.phase.isStoppage -> "NASTAVENÍ +${formatShort(s.stoppageSeconds)}"
        s.phase.isSecondHalf -> "2. POLOČAS"
        else -> "1. POLOČAS"
    }
    val labelColor = when {
        s.isPaused -> YellowCard
        s.phase.isStoppage -> AlertRed
        else -> LightText
    }

    Box(
        Modifier.fillMaxSize().pointerInput(thresholdPx) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = {
                    // swipe doleva = DOMÁCÍ, swipe doprava = HOSTÉ
                    if (drag < -thresholdPx) vm.startEvent(TeamSide.HOME)
                    else if (drag > thresholdPx) vm.startEvent(TeamSide.AWAY)
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
                onHorizontalDrag = { change, amount -> change.consume(); drag += amount }
            )
        }
    ) {
        SideHint("‹", "DOM", Modifier.align(Alignment.TopStart).padding(start = u(5), top = u(52)))
        SideHint("›", "HOS", Modifier.align(Alignment.TopEnd).padding(end = u(5), top = u(52)))

        Column(Modifier.fillMaxSize().padding(top = u(29)), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(label, 10.5, labelColor, FontWeight.Bold)
            Gap(3)
            // Dlouhý stisk času otevře menu Pauza / Ukončit (v designu není, ale je nutné)
            Box(Modifier.combinedClickable(onClick = {}, onLongClick = vm::openMenu).padding(horizontal = u(10))) {
                Txt(formatClock(s.mainSeconds), 44, if (s.isPaused) YellowCard else White,
                    FontWeight.ExtraBold, tabular = true)
            }
            Txt("${s.homeScore} : ${s.awayScore}", 24, White, FontWeight.Bold, tabular = true)
            Gap(7)
            Column(
                Modifier.width(u(157)).clip(RoundedCornerShape(u(10))).background(CardBg).padding(vertical = u(6)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Txt("ŽLUTÉ KARTY", 7.5, Subtle, FontWeight.SemiBold)
                Gap(5)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    CardCount("DOMÁCÍ", s.yellowCards(TeamSide.HOME), Modifier.weight(1f))
                    Box(Modifier.width(1.dp).fillMaxHeight().background(KeyGray))
                    CardCount("HOSTÉ", s.yellowCards(TeamSide.AWAY), Modifier.weight(1f))
                }
            }
            Gap(8)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("← Domácí", 9.5, LightText, FontWeight.Bold)
                Txt("  |  ", 9.5, Subtle)
                Txt("Hosté →", 9.5, LightText, FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SideHint(chevron: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(chevron, 26, Subtle, FontWeight.Light)
        Txt(label, 6, Subtle, FontWeight.SemiBold)
    }
}

@Composable
private fun CardCount(label: String, count: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(label, 6.5, Subtle, FontWeight.SemiBold)
        Gap(3)
        Box(
            Modifier.defaultMinSize(minWidth = u(24)).clip(RoundedCornerShape(u(4))).background(YellowCard)
                .padding(horizontal = u(6), vertical = u(1)),
            contentAlignment = Alignment.Center
        ) { Txt("$count", 11, Black, FontWeight.ExtraBold) }
    }
}

// ================================================================== MENU (Pauza / Ukončit)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuScreen(s: MatchState, vm: MatchTimerViewModel) {
    Column(Modifier.fillMaxSize().padding(top = u(28)), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt("ZÁPAS", 10.5, LightText, FontWeight.Bold)
        Gap(12)
        Box(
            Modifier.width(u(152)).height(u(40)).clip(RoundedCornerShape(u(12))).background(KeyGray)
                .clickable { vm.togglePause(); vm.closeMenu() },
            contentAlignment = Alignment.Center
        ) { Txt(if (s.isPaused) "POKRAČOVAT" else "PAUZA", 12, White, FontWeight.ExtraBold) }
        Gap(7)
        Column(
            Modifier.width(u(152)).height(u(40)).clip(RoundedCornerShape(u(12))).background(RedCard)
                .combinedClickable(onClick = {}, onLongClick = { vm.endPeriod() }),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Txt(if (s.phase.isSecondHalf) "UKONČIT ZÁPAS" else "UKONČIT POLOČAS", 11, White, FontWeight.ExtraBold)
            Txt("podrž", 7, White)
        }
        Gap(7)
        Box(
            Modifier.width(u(110)).height(u(26)).clip(RoundedCornerShape(u(13))).background(CardBg)
                .clickable(onClick = vm::closeMenu),
            contentAlignment = Alignment.Center
        ) { Txt("ZPĚT NA ČASOMÍRU", 8.5, LightText, FontWeight.Bold) }
    }
}

// ================================================================== 3. TYP UDÁLOSTI
@Composable
private fun EventTypeScreen(vm: MatchTimerViewModel) {
    Column(Modifier.fillMaxSize().padding(top = u(28)), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt("TYP UDÁLOSTI", 10.5, LightText, FontWeight.Bold)
        Gap(9)
        Row(horizontalArrangement = Arrangement.spacedBy(u(6))) {
            TypeTile(EventType.GOAL, "GÓL") { vm.chooseType(EventType.GOAL) }
            TypeTile(EventType.YELLOW, "ŽLUTÁ\nKARTA") { vm.chooseType(EventType.YELLOW) }
        }
        Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(u(6))) {
            TypeTile(EventType.RED, "ČERVENÁ\nKARTA") { vm.chooseType(EventType.RED) }
            TypeTile(EventType.SUB, "STŘÍDÁNÍ") { vm.chooseType(EventType.SUB) }
        }
        Gap(14)
        Txt("tým zvolen swipem", 7.5, Subtle)
    }
}

@Composable
private fun TypeTile(type: EventType, label: String, onClick: () -> Unit) {
    Column(
        Modifier.size(width = u(73), height = u(60)).clip(RoundedCornerShape(u(12)))
            .background(type.bg()).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        when (type) {
            EventType.GOAL -> GoalIcon(type.fg())
            EventType.YELLOW -> CardIcon(Black)
            EventType.RED -> CardIcon(White)
            EventType.SUB -> SwapIcon(White)
        }
        Gap(5)
        Txt(label, 9.5, type.fg(), FontWeight.ExtraBold, maxLines = 2)
    }
}

private fun EventType.bg(): Color = when (this) {
    EventType.GOAL -> TileWhite; EventType.YELLOW -> YellowCard
    EventType.RED -> RedCard; EventType.SUB -> KeyGray
}
private fun EventType.fg(): Color = when (this) {
    EventType.GOAL, EventType.YELLOW -> Black; EventType.RED, EventType.SUB -> White
}

// ================================================================== 4. KLÁVESNICE
@Composable
private fun KeypadScreen(p: PendingEvent, vm: MatchTimerViewModel) {
    val type = p.type ?: return
    Column(Modifier.fillMaxSize().padding(top = u(29)), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(type.bg())
                .padding(horizontal = u(12), vertical = u(2.5f))
        ) { Txt("${type.code} – ${p.side.label}", 10.5, type.fg(), FontWeight.ExtraBold) }
        Gap(7)
        Box(Modifier.width(u(145)).height(u(29)).clip(RoundedCornerShape(u(8))).background(CardBg)) {
            Txt("ČÍSLO DRESU", 6, Subtle, FontWeight.SemiBold, align = TextAlign.Start,
                modifier = Modifier.align(Alignment.TopStart).padding(start = u(7), top = u(3)))
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = u(2)), verticalAlignment = Alignment.CenterVertically) {
                Txt(p.digits, 20, White, FontWeight.ExtraBold, tabular = true)
                Box(Modifier.padding(start = u(2)).width(u(1.5f)).height(u(17)).background(CursorBlue))
            }
        }
        Gap(6)
        Column(verticalArrangement = Arrangement.spacedBy(u(5))) {
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(u(6))) {
                    row.forEach { d -> DigitKey(d) { vm.typeDigit(d) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(u(6))) {
                Key(CardBg, vm::backspace) { BackspaceIcon(White) }
                DigitKey(0) { vm.typeDigit(0) }
                Key(Green, vm::confirmEvent, enabled = p.digits.isNotEmpty()) { CheckIcon(White, 14) }
            }
        }
    }
}

@Composable
private fun DigitKey(d: Int, onClick: () -> Unit) {
    Key(KeyGray, onClick) { pressed ->
        Txt("$d", 13, if (pressed) Black else White, FontWeight.ExtraBold, tabular = true)
    }
}

/** Klávesa: po stisku zbělá (jako sedmička v designu). */
@Composable
private fun Key(base: Color, onClick: () -> Unit, enabled: Boolean = true, content: @Composable (Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        Modifier.size(width = u(43), height = u(23)).alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(u(8))).background(if (pressed && enabled) TileWhite else base)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content(pressed) }
}

// ================================================================== 5. POTVRZENÍ
@Composable
private fun ConfirmScreen(e: MatchEvent, vm: MatchTimerViewModel) {
    // Po 2,5 s automatický návrat na časomíru (vibrace proběhla při uložení)
    LaunchedEffect(e.id) { delay(2500); vm.finishConfirm() }

    Column(Modifier.fillMaxSize().padding(top = u(37)), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(u(48)).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
            CheckIcon(White, 30)
        }
        Gap(13)
        Txt("Uloženo", 16, White, FontWeight.ExtraBold)
        Gap(5)
        Txt("${e.type.code} – ${e.side.label} · č. ${e.playerNumber} · ${formatClock(e.matchSeconds)}",
            8.5, LightText, FontWeight.SemiBold)
        Gap(11)
        Row(
            Modifier.width(u(125)).height(u(35)).clip(RoundedCornerShape(50)).background(KeyGray)
                .clickable(onClick = vm::undoLast),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
        ) {
            UndoIcon(White)
            Spacer(Modifier.width(u(6)))
            Txt("ZPĚT / UNDO", 11, White, FontWeight.ExtraBold)
        }
        Gap(12)
        Txt("vibrace + návrat na časomíru", 7.5, Subtle)
    }
}

// ================================================================== Poločas / Konec (ve stejném stylu)
@Composable
private fun HalfTimeScreen(s: MatchState, vm: MatchTimerViewModel) {
    Column(Modifier.fillMaxSize().padding(horizontal = u(34), vertical = u(26)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Txt("POLOČAS", 11, YellowCard, FontWeight.Bold)
        Gap(4)
        Txt("${s.homeScore} : ${s.awayScore}", 32, White, FontWeight.ExtraBold, tabular = true)
        Txt("${s.homeName} – ${s.awayName}", 8.5, Subtle)
        Gap(4)
        s.firstHalf?.let { Txt("1. p.: ${formatClock(it.mainSeconds)} +${formatShort(it.stoppageSeconds)}", 9, LightText) }
        Gap(12)
        Box(Modifier.width(u(156)).height(u(40)).clip(RoundedCornerShape(u(20))).background(Green)
            .clickable(onClick = vm::startSecondHalf), contentAlignment = Alignment.Center) {
            Txt("START 2. POLOČASU", 11.5, White, FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun FinishedScreen(s: MatchState, vm: MatchTimerViewModel) {
    Column(Modifier.fillMaxSize().padding(horizontal = u(34), vertical = u(26)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Txt("KONEC UTKÁNÍ", 11, AlertRed, FontWeight.Bold)
        Gap(4)
        Txt("${s.homeScore} : ${s.awayScore}", 32, White, FontWeight.ExtraBold, tabular = true)
        Txt("${s.homeName} – ${s.awayName}", 8.5, Subtle)
        Gap(4)
        s.firstHalf?.let { Txt("1. p.: ${formatClock(it.mainSeconds)} +${formatShort(it.stoppageSeconds)}", 9, LightText) }
        s.secondHalf?.let { Txt("2. p.: ${formatClock(it.mainSeconds)} +${formatShort(it.stoppageSeconds)}", 9, LightText) }
        Gap(12)
        Box(Modifier.width(u(156)).height(u(40)).clip(RoundedCornerShape(u(20))).background(KeyGray)
            .clickable(onClick = vm::newMatch), contentAlignment = Alignment.Center) {
            Txt("NOVÝ ZÁPAS", 12, White, FontWeight.ExtraBold)
        }
    }
}

// ================================================================== Ikony (Canvas)
@Composable
private fun GoalIcon(color: Color) {
    Canvas(Modifier.size(u(15))) {
        val r = size.minDimension / 2
        drawCircle(color, radius = r - 1.dp.toPx(), style = Stroke(width = 1.6.dp.toPx()))
        val pent = Path()
        for (i in 0 until 5) {
            val a = Math.toRadians(-90.0 + i * 72).toFloat()
            val x = center.x + r * 0.42f * cos(a); val y = center.y + r * 0.42f * sin(a)
            if (i == 0) pent.moveTo(x, y) else pent.lineTo(x, y)
        }
        pent.close()
        drawPath(pent, color)
    }
}

@Composable
private fun CardIcon(color: Color) {
    Box(Modifier.size(width = u(9), height = u(13)).clip(RoundedCornerShape(u(2))).background(color))
}

@Composable
private fun SwapIcon(color: Color) {
    Canvas(Modifier.size(u(16))) {
        val w = size.width; val h = size.height
        val st = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val a = Path().apply {
            moveTo(0.1f * w, 0.32f * h); lineTo(0.9f * w, 0.32f * h)
            moveTo(0.68f * w, 0.12f * h); lineTo(0.9f * w, 0.32f * h); lineTo(0.68f * w, 0.52f * h)
        }
        val b = Path().apply {
            moveTo(0.9f * w, 0.72f * h); lineTo(0.1f * w, 0.72f * h)
            moveTo(0.32f * w, 0.52f * h); lineTo(0.1f * w, 0.72f * h); lineTo(0.32f * w, 0.92f * h)
        }
        drawPath(a, color, style = st); drawPath(b, color, style = st)
    }
}

@Composable
private fun CheckIcon(color: Color, sizeDp: Int) {
    Canvas(Modifier.size(u(sizeDp))) {
        val w = size.width; val h = size.height
        val p = Path().apply { moveTo(0.2f * w, 0.52f * h); lineTo(0.42f * w, 0.74f * h); lineTo(0.8f * w, 0.28f * h) }
        drawPath(p, color, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun BackspaceIcon(color: Color) {
    Canvas(Modifier.size(width = u(15), height = u(12))) {
        val w = size.width; val h = size.height
        val st = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(0.02f * w, 0.5f * h); lineTo(0.3f * w, 0.05f * h); lineTo(0.98f * w, 0.05f * h)
            lineTo(0.98f * w, 0.95f * h); lineTo(0.3f * w, 0.95f * h); close()
        }
        drawPath(body, color, style = st)
        drawLine(color, androidx.compose.ui.geometry.Offset(0.46f * w, 0.3f * h),
            androidx.compose.ui.geometry.Offset(0.78f * w, 0.7f * h), strokeWidth = st.width, cap = StrokeCap.Round)
        drawLine(color, androidx.compose.ui.geometry.Offset(0.78f * w, 0.3f * h),
            androidx.compose.ui.geometry.Offset(0.46f * w, 0.7f * h), strokeWidth = st.width, cap = StrokeCap.Round)
    }
}

@Composable
private fun UndoIcon(color: Color) {
    Canvas(Modifier.size(u(14))) {
        val w = size.width; val h = size.height
        val st = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(0.38f * w, 0.1f * h); lineTo(0.14f * w, 0.32f * h); lineTo(0.38f * w, 0.54f * h)
            moveTo(0.14f * w, 0.32f * h); lineTo(0.62f * w, 0.32f * h)
            quadraticBezierTo(0.92f * w, 0.32f * h, 0.92f * w, 0.56f * h)
            quadraticBezierTo(0.92f * w, 0.82f * h, 0.62f * w, 0.82f * h)
            lineTo(0.34f * w, 0.82f * h)
        }
        drawPath(p, color, style = st)
    }
}

// ================================================================== Pomocné
@Composable
private fun Gap(v: Number) = Spacer(Modifier.height(u(v)))

/** Text s pevnou výškou řádku, aby rozměry seděly na design. tabular = stejně široké číslice. */
@Composable
private fun Txt(
    text: String, size: Number, color: Color = White, weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier, maxLines: Int = 1, align: TextAlign = TextAlign.Center,
    tabular: Boolean = false
) {
    BasicText(
        text = text, modifier = modifier,
        style = TextStyle(
            color = color, fontSize = t(size), fontWeight = weight, textAlign = align,
            lineHeight = t(size) * 1.15f, fontFeatureSettings = if (tabular) "tnum" else null
        ),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis
    )
}

private fun formatClock(sec: Long) = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)
private fun formatShort(sec: Long) = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)