package cz.refia.watch.timer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.refia.watch.haptics.HapticManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

class MatchTimerViewModel(app: Application) : AndroidViewModel(app) {

    private val haptics = HapticManager(app)
    private val clock = MonotonicStopwatch()   // měří vždy jen aktuální poločas
    private var ticker: Job? = null

    private val _state = MutableStateFlow(MatchState())
    val state: StateFlow<MatchState> = _state.asStateFlow()

    // ---------------- Obrazovka 1: Start zápasu ----------------

    fun openTeamPicker(side: TeamSide) = _state.update { it.copy(teamPickerFor = side) }
    fun closeTeamPicker() = _state.update { it.copy(teamPickerFor = null) }

    fun pickTeam(side: TeamSide, name: String) = _state.update {
        if (side == TeamSide.HOME) it.copy(homeName = name, teamPickerFor = null)
        else it.copy(awayName = name, teamPickerFor = null)
    }

    /** 45 → 40 → 30 → 1 (testovací minuta pro emulátor) → 45 … */
    fun cycleHalfLength() = _state.update {
        it.copy(halfMinutes = HALF_LENGTHS[(HALF_LENGTHS.indexOf(it.halfMinutes) + 1) % HALF_LENGTHS.size])
    }

    fun startMatch() {
        if (_state.value.phase != MatchPhase.PRE_MATCH) return
        clock.reset(); clock.start()
        _state.update {
            it.copy(
                phase = MatchPhase.FIRST_HALF, isPaused = false,
                mainSeconds = 0, stoppageSeconds = 0,
                events = emptyList(), eventStep = null, pending = null, lastSaved = null,
                menuOpen = false, firstHalf = null, secondHalf = null
            )
        }
        haptics.confirm()
        startTicker()
    }

    // ---------------- Obrazovka 2: Časomíra ----------------

    fun openMenu() = _state.update { if (it.phase.isPlaying && it.eventStep == null) it.copy(menuOpen = true) else it }
    fun closeMenu() = _state.update { it.copy(menuOpen = false) }

    fun togglePause() {
        val s = _state.value
        if (!s.phase.isPlaying) return
        if (s.isPaused) {
            clock.start()
            _state.update { it.copy(isPaused = false) }
        } else {
            clock.pause()
            _state.update { it.copy(isPaused = true) }
            tick()
        }
        haptics.confirm()
    }

    fun endPeriod() {
        val s = _state.value
        when {
            s.phase == MatchPhase.FIRST_HALF || s.phase == MatchPhase.FIRST_HALF_STOPPAGE ->
                closePeriod(s, MatchPhase.HALF_TIME)
            s.phase.isSecondHalf -> closePeriod(s, MatchPhase.FINISHED)
        }
    }

    fun startSecondHalf() {
        if (_state.value.phase != MatchPhase.HALF_TIME) return
        clock.reset(); clock.start()
        _state.update {
            it.copy(phase = MatchPhase.SECOND_HALF, isPaused = false,
                mainSeconds = it.regularMs / 1000, stoppageSeconds = 0)
        }
        haptics.confirm()
        startTicker()
    }

    fun newMatch() {
        ticker?.cancel(); clock.reset()
        _state.update { MatchState(homeName = it.homeName, awayName = it.awayName, halfMinutes = it.halfMinutes) }
    }

    /** Přesný čas v aktuálním poločase v ms. */
    fun currentHalfElapsedMs(): Long = clock.elapsedMs()

    // ---------------- Obrazovky 3–5: zápis události ----------------

    /** Swipe doleva = DOMÁCÍ, swipe doprava = HOSTÉ. Čas incidentu se zachytí hned. */
    fun startEvent(side: TeamSide) {
        val s = _state.value
        if (!s.phase.isPlaying || s.eventStep != null || s.menuOpen) return
        val base = if (s.phase.isSecondHalf) s.regularMs else 0L
        val seconds = (base + clock.elapsedMs()) / 1000
        _state.update {
            it.copy(eventStep = EventStep.CHOOSE_TYPE,
                pending = PendingEvent(side, seconds, if (s.phase.isSecondHalf) 2 else 1))
        }
        haptics.confirm()
    }

    fun chooseType(type: EventType) = _state.update { s ->
        val p = s.pending ?: return@update s
        s.copy(pending = p.copy(type = type, digits = ""), eventStep = EventStep.KEYPAD)
    }

    fun typeDigit(d: Int) = _state.update { s ->
        val p = s.pending ?: return@update s
        if (p.digits.length >= 2 || (p.digits.isEmpty() && d == 0)) s
        else s.copy(pending = p.copy(digits = p.digits + d))
    }

    fun backspace() = _state.update { s ->
        val p = s.pending ?: return@update s
        s.copy(pending = p.copy(digits = p.digits.dropLast(1)))
    }

    fun confirmEvent() {
        val p = _state.value.pending ?: return
        val type = p.type ?: return
        val number = p.digits.toIntOrNull() ?: return
        val event = MatchEvent(type = type, side = p.side, playerNumber = number,
            matchSeconds = p.matchSeconds, half = p.half)
        _state.update {
            it.copy(events = it.events + event, lastSaved = event,
                pending = null, eventStep = EventStep.CONFIRM)
        }
        haptics.eventSaved()
    }

    /** ZPĚT / UNDO – událost se označí jako smazaná (skóre i karty se přepočítají samy). */
    fun undoLast() {
        val e = _state.value.lastSaved ?: return
        _state.update { s ->
            s.copy(events = s.events.map { if (it.id == e.id) it.copy(deleted = true) else it },
                lastSaved = null, eventStep = null)
        }
        haptics.confirm()
    }

    /** Návrat na časomíru (automaticky 2,5 s po uložení). */
    fun finishConfirm() = _state.update { it.copy(eventStep = null, lastSaved = null) }

    /** Tlačítko zpět: klávesnice → typ události → časomíra. */
    fun eventBack() = _state.update { s ->
        when (s.eventStep) {
            EventStep.KEYPAD -> s.copy(eventStep = EventStep.CHOOSE_TYPE,
                pending = s.pending?.copy(type = null, digits = ""))
            EventStep.CHOOSE_TYPE -> s.copy(eventStep = null, pending = null)
            EventStep.CONFIRM -> s.copy(eventStep = null, lastSaved = null)
            null -> s
        }
    }

    // ---------------- Vnitřní logika ----------------

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) { tick(); delay(TICK_MS) }
        }
    }

    private fun tick() {
        val s = _state.value
        if (!s.phase.isPlaying) return

        val halfMs = clock.elapsedMs()
        val regularMs = s.regularMs
        var phase = s.phase

        if (halfMs >= regularMs) {
            if (phase == MatchPhase.FIRST_HALF) {
                phase = MatchPhase.FIRST_HALF_STOPPAGE; haptics.regularTimeEnd()
            } else if (phase == MatchPhase.SECOND_HALF) {
                phase = MatchPhase.SECOND_HALF_STOPPAGE; haptics.regularTimeEnd()
            }
        }
        val base = if (phase.isSecondHalf) regularMs else 0L
        _state.update {
            it.copy(phase = phase,
                mainSeconds = (base + min(halfMs, regularMs)) / 1000,
                stoppageSeconds = max(0L, halfMs - regularMs) / 1000)
        }
    }

    private fun closePeriod(s: MatchState, next: MatchPhase) {
        ticker?.cancel(); clock.pause()
        val halfMs = clock.elapsedMs()
        val base = if (s.phase.isSecondHalf) s.regularMs else 0L
        val summary = HalfSummary(
            mainSeconds = (base + min(halfMs, s.regularMs)) / 1000,
            stoppageSeconds = max(0L, halfMs - s.regularMs) / 1000
        )
        haptics.whistle()
        _state.update {
            it.copy(phase = next, isPaused = false, menuOpen = false,
                mainSeconds = summary.mainSeconds, stoppageSeconds = summary.stoppageSeconds,
                firstHalf = if (!s.phase.isSecondHalf) summary else it.firstHalf,
                secondHalf = if (s.phase.isSecondHalf) summary else it.secondHalf)
        }
    }

    private companion object {
        const val TICK_MS = 100L
        val HALF_LENGTHS = listOf(45, 40, 30, 1)
    }
}