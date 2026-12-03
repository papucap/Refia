package cz.refia.watch.timer

import android.os.SystemClock

/**
 * Přesné stopky nad monotónním časem (SystemClock.elapsedRealtime()).
 *
 * Proč ne delay(1000) + 1000 ms: delay nezaručuje přesnost a chyba se sčítá.
 * Zde se čas vždy ODVODÍ jako:
 *      uložený čas + (teď – okamžik posledního spuštění)
 * Pauza jen uloží uplynulý čas a "zastaví hodiny", takže doba strávená
 * v pauze se do času zápasu nikdy nezapočítá. Ticker (delay) slouží jen
 * k překreslování – i kdyby měl zpoždění, čas zůstane správný.
 *
 * elapsedRealtime() běží i při spánku zařízení a nelze jím pohnout
 * změnou systémového času (na rozdíl od currentTimeMillis()).
 */
class MonotonicStopwatch(
    private val now: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var accumulatedMs = 0L
    private var runningSince: Long? = null

    val isRunning: Boolean get() = runningSince != null

    /** Uplynulý čas v ms v aktuálním poločase (bez pauz). */
    fun elapsedMs(): Long {
        val since = runningSince
        return accumulatedMs + if (since != null) now() - since else 0L
    }

    fun start() {
        if (runningSince == null) runningSince = now()
    }

    fun pause() {
        val since = runningSince ?: return
        accumulatedMs += now() - since
        runningSince = null
    }

    fun reset() {
        accumulatedMs = 0L
        runningSince = null
    }
}