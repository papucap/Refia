package cz.refia.watch.timer

import java.util.UUID

enum class MatchPhase {
    PRE_MATCH, FIRST_HALF, FIRST_HALF_STOPPAGE, HALF_TIME,
    SECOND_HALF, SECOND_HALF_STOPPAGE, FINISHED;

    val isPlaying: Boolean
        get() = this == FIRST_HALF || this == FIRST_HALF_STOPPAGE ||
                this == SECOND_HALF || this == SECOND_HALF_STOPPAGE
    val isSecondHalf: Boolean get() = this == SECOND_HALF || this == SECOND_HALF_STOPPAGE
    val isStoppage: Boolean get() = this == FIRST_HALF_STOPPAGE || this == SECOND_HALF_STOPPAGE
}

enum class TeamSide(val label: String) { HOME("Domácí"), AWAY("Hosté") }

/** code = zkratka do štítku v klávesnici a na potvrzení (ŽK – Domácí). */
enum class EventType(val code: String) {
    GOAL("GÓL"), YELLOW("ŽK"), RED("ČK"), SUB("STŘ")
}

/** Kroky zápisu události – odpovídají obrazovkám 3, 4 a 5 z designu. */
enum class EventStep { CHOOSE_TYPE, KEYPAD, CONFIRM }

data class MatchEvent(
    val id: String = UUID.randomUUID().toString(), // klientské UUID → idempotence při sync (T7)
    val type: EventType,
    val side: TeamSide,
    val playerNumber: Int,
    val matchSeconds: Long,  // čas incidentu = hlavní čas + nastavení (34:12 = 2052)
    val half: Int,           // 1 / 2
    val deleted: Boolean = false // UNDO = soft delete (v DB sloupec deleted_at)
)

/** Rozepsaná událost: tým + čas se zachytí v okamžiku swipu. */
data class PendingEvent(
    val side: TeamSide,
    val matchSeconds: Long,
    val half: Int,
    val type: EventType? = null,
    val digits: String = ""
)

data class HalfSummary(val mainSeconds: Long, val stoppageSeconds: Long)

val TEAM_PRESETS = listOf("Sparta B", "Slavia B", "Baník B", "Plzeň B", "Domácí", "Hosté")

data class MatchState(
    val phase: MatchPhase = MatchPhase.PRE_MATCH,
    val homeName: String = "Sparta B",
    val awayName: String = "Slavia B",
    val halfMinutes: Int = 45,
    val isPaused: Boolean = false,
    val mainSeconds: Long = 0,
    val stoppageSeconds: Long = 0,
    val events: List<MatchEvent> = emptyList(),
    val eventStep: EventStep? = null,
    val pending: PendingEvent? = null,
    val lastSaved: MatchEvent? = null,
    val teamPickerFor: TeamSide? = null,
    val menuOpen: Boolean = false,
    val firstHalf: HalfSummary? = null,
    val secondHalf: HalfSummary? = null
) {
    val regularMs: Long get() = halfMinutes * 60_000L

    private val active get() = events.filter { !it.deleted }
    val homeScore: Int get() = active.count { it.type == EventType.GOAL && it.side == TeamSide.HOME }
    val awayScore: Int get() = active.count { it.type == EventType.GOAL && it.side == TeamSide.AWAY }
    fun yellowCards(side: TeamSide): Int =
        active.count { it.type == EventType.YELLOW && it.side == side }
}