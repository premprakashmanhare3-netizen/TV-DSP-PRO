package com.tvdsp.pro

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer

data class DspSettings(
    val enabled: Boolean = true,
    val presetName: String = "Harman Cinema",
    val bassBoostDb: Float = 4.5f,
    val trebleBoostDb: Float = 2.0f,
    val virtualizerStrength: Int = 550,
    val dialogueBoostDb: Float = 2.5f,
    val nightModeCompressor: Boolean = false,
    val bandGains: FloatArray = floatArrayOf(4.5f, 3.5f, 1.5f, -1.0f, -0.5f, 1.0f, 2.5f, 3.0f, 2.0f, 1.5f)
)

object DspPresets {
    val FREQUENCIES = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val BAND_LABELS = listOf("31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")

    val ALL_PRESETS = listOf(
        DspSettings("Harman Cinema", true, 4.5f, 2.0f, 550, 2.5f, false, floatArrayOf(4.5f, 3.5f, 1.5f, -1f, -0.5f, 1f, 2.5f, 3f, 2f, 1.5f)),
        DspSettings("Clear Dialogue", true, -1.5f, 2.5f, 250, 5.5f, true, floatArrayOf(-3f, -2f, -1f, 0.5f, 2f, 4.5f, 5.5f, 4f, 2.5f, 1f)),
        DspSettings("Deep Bass Punch", true, 8.5f, 3.0f, 600, 1.5f, false, floatArrayOf(8.5f, 7f, 4f, 0f, -1f, 0.5f, 1.5f, 2f, 3f, 3.5f)),
        DspSettings("Night Mode DRC", true, -2.0f, 1.5f, 200, 4.5f, true, floatArrayOf(-4f, -2.5f, -1f, 0f, 1.5f, 3.5f, 4.5f, 3f, 1.5f, 0.5f)),
        DspSettings("Music Studio", true, 3.0f, 3.0f, 400, 0.5f, false, floatArrayOf(3f, 2.5f, 1f, -0.5f, 0f, 0f, 1f, 2f, 3f, 3.5f)),
        DspSettings("Flat Bypass", true, 0f, 0f, 0, 0f, false, floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
    ).associateBy { it.presetName }

    private fun DspSettings(name: String, en: Boolean, bass: Float, treb: Float, virt: Int, dial: Float, drc: Boolean, bands: FloatArray) =
        DspSettings(en, name, bass, treb, virt, dial, drc, bands)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("tv_dsp_prefs", Context.MODE_PRIVATE)

    fun save(s: DspSettings) {
        prefs.edit()
            .putBoolean("enabled", s.enabled)
            .putString("presetName", s.presetName)
            .putFloat("bassBoostDb", s.bassBoostDb)
            .putFloat("trebleBoostDb", s.trebleBoostDb)
            .putInt("virtualizerStrength", s.virtualizerStrength)
            .putFloat("dialogueBoostDb", s.dialogueBoostDb)
            .putBoolean("nightModeCompressor", s.nightModeCompressor)
            .putString("bandGains", s.bandGains.joinToString(","))
            .apply()
    }

    fun load(): DspSettings {
        val def = DspPresets.ALL_PRESETS["Harman Cinema"]!!
        val bands = prefs.getString("bandGains", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()
            ?.takeIf { it.size == 10 } ?: def.bandGains.copyOf()
        return DspSettings(
            enabled = prefs.getBoolean("enabled", def.enabled),
            presetName = prefs.getString("presetName", def.presetName) ?: def.presetName,
            bassBoostDb = prefs.getFloat("bassBoostDb", def.bassBoostDb),
            trebleBoostDb = prefs.getFloat("trebleBoostDb", def.trebleBoostDb),
            virtualizerStrength = prefs.getInt("virtualizerStrength", def.virtualizerStrength),
            dialogueBoostDb = prefs.getFloat("dialogueBoostDb", def.dialogueBoostDb),
            nightModeCompressor = prefs.getBoolean("nightModeCompressor", def.nightModeCompressor),
            bandGains = bands
        )
    }
}

class DspSessionProcessor(audioSessionId: Int) {
    private var dp: DynamicsProcessing? = null
    private var virt: Virtualizer? = null

    init {
        try {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, 10, true, 3, true, 10, true
            ).build()
            dp = DynamicsProcessing(Int.MAX_VALUE, audioSessionId, cfg).apply { enabled = true }
            virt = Virtualizer(Int.MAX_VALUE, audioSessionId).apply { enabled = true }
        } catch (_: Exception) {}
    }

    fun applySettings(s: DspSettings) {
        val engine = dp ?: return
        try {
            engine.enabled = s.enabled
            virt?.enabled = s.enabled && s.virtualizerStrength > 0
            if (!s.enabled) return

            for (i in DspPresets.FREQUENCIES.indices) {
                var gain = s.bandGains.getOrElse(i) { 0f }
                if (i == 0) gain += s.bassBoostDb * 0.5f
                if (i == 1) gain += s.bassBoostDb * 0.4f
                if (i == 2) gain += s.bassBoostDb * 0.2f
                if (i in 5..7) gain += s.dialogueBoostDb * 0.35f
                if (i == 8) gain += s.trebleBoostDb * 0.4f
                if (i == 9) gain += s.trebleBoostDb * 0.5f
                engine.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, DspPresets.FREQUENCIES[i], gain.coerceIn(-15f, 15f)))
            }

            val ratio = if (s.nightModeCompressor) 4.5f else 1.8f
            val thresh = if (s.nightModeCompressor) -28f else -18f
            val makeup = if (s.nightModeCompressor) 4.0f else 1.0f

            engine.setMbcBandAllChannelsTo(0, DynamicsProcessing.MbcBand(true, 250f, 12f, 120f, ratio, thresh, 6f, 1f, 1f, 0f, 0f))
            engine.setMbcBandAllChannelsTo(1, DynamicsProcessing.MbcBand(true, 4000f, 8f, 80f, ratio * 0.8f, thresh, 4f, 1f, 1f, 0f, makeup))
            engine.setMbcBandAllChannelsTo(2, DynamicsProcessing.MbcBand(true, 20000f, 5f, 60f, ratio, thresh, 4f, 1f, 1f, 0f, 0.5f))
            engine.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -0.5f, 0f))

            virt?.let { if (it.strengthSupported) it.setStrength(s.virtualizerStrength.coerceIn(0, 1000).toShort()) }
        } catch (_: Exception) {}
    }

    fun release() {
        try { dp?.release(); virt?.release() } catch (_: Exception) {}
    }
}
