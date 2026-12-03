package cz.refia.watch.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Vibrační vzory pro rozhodčího. Čas v poli = [pauza, vibrace, pauza, vibrace, …] v ms.
 * Vzory se liší počtem a délkou impulzů, aby šly rozeznat bez pohledu na displej.
 */
class HapticManager(context: Context) {

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    /** Start / pauza / pokračování / otevření zápisu události: jedno krátké potvrzení. */
    fun confirm() = play("confirm",
        timings = longArrayOf(0, 70),
        amplitudes = intArrayOf(0, 200))

    /** Konec řádné hrací doby (45:00 / 90:00): výrazné dvojité zavibrování. */
    fun regularTimeEnd() = play("regularTimeEnd",
        timings = longArrayOf(0, 250, 150, 250),
        amplitudes = intArrayOf(0, 255, 0, 255))

    /** Hvizd konce poločasu / utkání: delší trojité zavibrování. */
    fun whistle() = play("whistle",
        timings = longArrayOf(0, 450, 150, 450, 150, 800),
        amplitudes = intArrayOf(0, 255, 0, 255, 0, 255))

    /** Událost uložena (obrazovka „Uloženo"): dvě krátké pulzace. */
    fun eventSaved() = play("eventSaved",
        timings = longArrayOf(0, 60, 70, 60),
        amplitudes = intArrayOf(0, 255, 0, 255))

    private fun play(name: String, timings: LongArray, amplitudes: IntArray) {
        // Emulátor nevibruje – ověření vzorů přes Logcat (filtr "Haptics")
        Log.d("Haptics", "vibrace: $name")
        if (!vibrator.hasVibrator()) return
        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings, amplitudes, -1)  // -1 = neopakovat
        } else {
            VibrationEffect.createWaveform(timings, -1)              // jen zap/vyp
        }
        vibrator.vibrate(effect)
    }
}