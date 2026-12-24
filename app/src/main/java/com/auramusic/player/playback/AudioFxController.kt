package com.auramusic.player.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.auramusic.player.data.model.CustomEqPreset
import com.auramusic.player.data.model.DeviceEqProfile
import com.auramusic.player.data.model.PersistedEqSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

data class StudioBandSpec(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val cutoffFreqHz: Float
)

val STUDIO_10_BANDS: List<StudioBandSpec> = listOf(
    StudioBandSpec(0, 31, "31", 44f),
    StudioBandSpec(1, 62, "62", 88f),
    StudioBandSpec(2, 125, "125", 177f),
    StudioBandSpec(3, 250, "250", 354f),
    StudioBandSpec(4, 500, "500", 707f),
    StudioBandSpec(5, 1000, "1k", 1414f),
    StudioBandSpec(6, 2000, "2k", 2828f),
    StudioBandSpec(7, 4000, "4k", 5657f),
    StudioBandSpec(8, 8000, "8k", 11314f),
    StudioBandSpec(9, 16000, "16k", 22050f)
)

data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val gainDb: Float
)

enum class CompressorMode(
    val label: String,
    val ratio: Float,
    val thresholdDb: Float,
    val postGainDb: Float
) {
    OFF("Off", 1.0f, 0f, 0f),
    SUBTLE("Sutil", 1.8f, -14f, 1.2f),
    STUDIO("Estudio", 2.8f, -18f, 2.4f),
    PUNCH("Potente", 4.0f, -22f, 3.6f)
}

enum class StudioEqPreset(
    val id: String,
    val title: String,
    val category: String,
    val gainsDb: List<Float>,
    val recommendedPreampDb: Float = 0f
) {
    FLAT("FLAT", "Plano", "Estudio", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0f),
    HARMAN("HARMAN", "Harman Target", "AutoEQ", listOf(3.5f, 2.8f, 1.2f, -0.5f, 0f, 0.4f, 1.8f, 2.6f, 2.2f, 1.5f), -1.5f),
    GALAXY_BUDS("GALAXY_BUDS", "Galaxy Buds Pro", "AutoEQ", listOf(2.0f, 1.4f, -0.6f, -1.2f, 0.4f, 1.0f, 1.5f, -0.8f, 1.8f, 2.4f), -1.0f),
    S25_SPEAKER("S25_SPEAKER", "Altavoz S25+", "AutoEQ", listOf(3.0f, 4.2f, 2.5f, -1.0f, -0.8f, 0.5f, 1.4f, 1.8f, 2.2f, 1.5f), -2.0f),
    IEM_STUDIO("IEM_STUDIO", "IEM Referencia", "AutoEQ", listOf(1.5f, 1.0f, 0.2f, -0.4f, 0.0f, 0.5f, 1.2f, 1.0f, 0.8f, 1.2f), -0.5f),
    CAR_AUDIO("CAR_AUDIO", "Auto / Coche", "AutoEQ", listOf(3.8f, 2.2f, -1.4f, -1.8f, 0.5f, 1.2f, 2.0f, 2.5f, 2.2f, 1.8f), -1.5f),
    DEEP_BASS("DEEP_BASS", "Graves+", "Género", listOf(6.5f, 5.5f, 3.8f, 1.2f, -0.8f, -0.5f, 0.5f, 1.4f, 1.8f, 1.2f), -3.0f),
    POP("POP", "Pop", "Género", listOf(-1.0f, 1.2f, 3.0f, 3.2f, 1.5f, -0.5f, -0.8f, 1.5f, 2.5f, 2.8f), -1.5f),
    ROCK("ROCK", "Rock", "Género", listOf(4.5f, 3.5f, 1.8f, -1.0f, -2.0f, -0.5f, 2.2f, 3.8f, 4.2f, 3.5f), -2.0f),
    ELECTRONIC("ELECTRONIC", "Electrónica", "Género", listOf(5.8f, 4.8f, 2.2f, -1.2f, -1.8f, 0.6f, 1.8f, 3.5f, 4.8f, 4.2f), -2.5f),
    HIP_HOP("HIP_HOP", "Hip-Hop", "Género", listOf(6.0f, 5.2f, 2.6f, 0.5f, -1.2f, -0.8f, 0.8f, 1.8f, 2.6f, 2.0f), -2.5f),
    JAZZ("JAZZ", "Jazz", "Género", listOf(2.2f, 1.5f, 0.6f, 1.8f, -1.2f, -1.2f, 0.5f, 1.8f, 2.8f, 3.2f), -1.0f),
    ACOUSTIC("ACOUSTIC", "Acústico", "Género", listOf(2.0f, 1.8f, 1.0f, 0.5f, 1.5f, 1.2f, 2.4f, 3.0f, 2.5f, 1.5f), -1.0f),
    CLASSICAL("CLASSICAL", "Clásica", "Género", listOf(3.0f, 2.4f, 1.2f, 0.4f, -0.8f, -0.8f, 0.4f, 2.0f, 3.2f, 3.8f), -1.5f),
    VOCAL("VOCAL", "Voces", "Género", listOf(-2.5f, -1.8f, -0.5f, 1.5f, 3.8f, 4.4f, 3.6f, 2.0f, 0.5f, -0.5f), -2.0f),
    LATE_NIGHT("LATE_NIGHT", "Noche", "Género", listOf(3.2f, 2.2f, 0.8f, -0.6f, 0.5f, 1.2f, 1.0f, 1.6f, 2.4f, 1.8f), -1.0f)
}

enum class DspEngineType(val label: String) {
    DYNAMICS_10_BAND("32-bit Float • 10-Band + MBC"),
    LEGACY_EQUALIZER("Hardware EQ"),
    STANDBY("En espera de audio")
}

data class EqAbSlot(
    val bandGainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val compressorMode: CompressorMode = CompressorMode.OFF,
    val activePresetId: String = StudioEqPreset.FLAT.id
)

data class EqualizerUiState(
    val available: Boolean = false,
    val audioSessionId: Int = 0,
    val engineType: DspEngineType = DspEngineType.STANDBY,
    val enabled: Boolean = false,
    val activeSlot: Char = 'A', // 'A' or 'B' for instant mastering comparison
    val bands: List<EqBand> = STUDIO_10_BANDS.map { EqBand(it.index, it.centerFreqHz, it.label, 0f) },
    val preampDb: Float = 0f,
    val limiterEnabled: Boolean = true,
    val compressorMode: CompressorMode = CompressorMode.OFF,
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val stereoWidth: Float = 0f,
    val balanceLr: Float = 0f,
    val monoEnabled: Boolean = false,
    val crossfadeSeconds: Int = 0, // 0, 2, 4, 6, 8
    val activePresetId: String = StudioEqPreset.FLAT.id,
    val skipSilence: Boolean = false,
    val customPresets: List<CustomEqPreset> = emptyList()
) {
    fun effectiveBandGains(): List<Float> {
        return computeEffectiveBandGains(
            rawBandGains = bands.map { it.gainDb },
            bassShelfDb = bassShelfDb,
            trebleShelfDb = trebleShelfDb
        )
    }

    fun activePresetDisplayName(): String {
        StudioEqPreset.entries.firstOrNull { it.id == activePresetId }?.let { return it.title }
        customPresets.firstOrNull { it.id == activePresetId }?.let { return it.name }
        return "Personalizado"
    }

    fun toPersistedSettings(): PersistedEqSettings {
        return PersistedEqSettings(
            enabled = enabled,
            bandGainsDb = bands.map { it.gainDb },
            preampDb = preampDb,
            limiterEnabled = limiterEnabled,
            compressorModeName = compressorMode.name,
            bassShelfDb = bassShelfDb,
            trebleShelfDb = trebleShelfDb,
            stereoWidth = stereoWidth,
            balanceLr = balanceLr,
            monoEnabled = monoEnabled,
            crossfadeSeconds = crossfadeSeconds,
            activePresetId = activePresetId,
            skipSilence = skipSilence,
            customPresets = customPresets
        )
    }

    fun toDeviceEqProfile(deviceKey: String, deviceName: String): DeviceEqProfile {
        return DeviceEqProfile(
            deviceKey = deviceKey,
            deviceName = deviceName,
            enabled = enabled,
            bandGainsDb = bands.map { it.gainDb },
            preampDb = preampDb,
            bassShelfDb = bassShelfDb,
            trebleShelfDb = trebleShelfDb,
            compressorModeName = compressorMode.name,
            stereoWidth = stereoWidth,
            activePresetId = activePresetId
        )
    }
}

fun computeEffectiveBandGains(
    rawBandGains: List<Float>,
    bassShelfDb: Float,
    trebleShelfDb: Float
): List<Float> {
    val bassWeights = listOf(1.0f, 0.85f, 0.50f, 0.18f, 0f, 0f, 0f, 0f, 0f, 0f)
    val trebleWeights = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0.20f, 0.55f, 0.88f, 1.0f)
    return rawBandGains.mapIndexed { idx, base ->
        val b = bassWeights.getOrElse(idx) { 0f } * bassShelfDb
        val t = trebleWeights.getOrElse(idx) { 0f } * trebleShelfDb
        (base + b + t).coerceIn(-15f, 15f)
    }
}

class AudioFxController {

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var legacyBassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var currentSessionId: Int = 0

    private var slotA: EqAbSlot = EqAbSlot()
    private var slotB: EqAbSlot = EqAbSlot()

    private var onSkipSilenceChanged: ((Boolean) -> Unit)? = null
    private var onMonoChanged: ((Boolean) -> Unit)? = null

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    @Synchronized
    fun bindServiceCallbacks(
        skipSilenceCallback: ((Boolean) -> Unit)?,
        monoCallback: ((Boolean) -> Unit)?
    ) {
        onSkipSilenceChanged = skipSilenceCallback
        onMonoChanged = monoCallback
        skipSilenceCallback?.invoke(_state.value.skipSilence)
        monoCallback?.invoke(_state.value.monoEnabled)
    }

    @Synchronized
    fun restoreFromPersisted(settings: PersistedEqSettings) {
        val safeBands = STUDIO_10_BANDS.mapIndexed { idx, spec ->
            EqBand(
                index = spec.index,
                centerFreqHz = spec.centerFreqHz,
                label = spec.label,
                gainDb = settings.bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
            )
        }
        val compMode = runCatching { CompressorMode.valueOf(settings.compressorModeName) }
            .getOrDefault(CompressorMode.OFF)

        _state.update { current ->
            current.copy(
                enabled = settings.enabled,
                bands = safeBands,
                preampDb = settings.preampDb.coerceIn(-12f, 12f),
                limiterEnabled = settings.limiterEnabled,
                compressorMode = compMode,
                bassShelfDb = settings.bassShelfDb.coerceIn(-6f, 9f),
                trebleShelfDb = settings.trebleShelfDb.coerceIn(-6f, 9f),
                stereoWidth = settings.stereoWidth.coerceIn(0f, 1f),
                balanceLr = settings.balanceLr.coerceIn(-1f, 1f),
                monoEnabled = settings.monoEnabled,
                crossfadeSeconds = settings.crossfadeSeconds.coerceIn(0, 8),
                activePresetId = settings.activePresetId,
                skipSilence = settings.skipSilence,
                customPresets = settings.customPresets
            )
        }
        slotA = captureCurrentSlot()
        onSkipSilenceChanged?.invoke(settings.skipSilence)
        onMonoChanged?.invoke(settings.monoEnabled)
        applyAllParametersToHardware()
    }

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        releaseInternal()
        currentSessionId = audioSessionId

        // Primary 32-bit float studio engine: 10-band PreEQ + 3-band Multiband Compressor (MBC) + Limiter
        val dp = runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true,
                STUDIO_10_BANDS.size,
                true,
                3,
                false,
                0,
                true
            ).build()

            val preEq = DynamicsProcessing.Eq(true, true, STUDIO_10_BANDS.size)
            STUDIO_10_BANDS.forEach { spec ->
                preEq.setBand(spec.index, DynamicsProcessing.EqBand(true, spec.cutoffFreqHz, 0f))
            }
            config.setPreEqAllChannelsTo(preEq)

            val mbc = DynamicsProcessing.Mbc(true, false, 3)
            val mbcCutoffs = floatArrayOf(250f, 4000f, 22050f)
            for (i in 0 until 3) {
                mbc.setBand(
                    i,
                    DynamicsProcessing.MbcBand(
                        true,
                        mbcCutoffs[i],
                        10f,
                        120f,
                        1.0f,
                        0f,
                        6f,
                        -90f,
                        1.0f,
                        0f,
                        0f
                    )
                )
            }
            config.setMbcAllChannelsTo(mbc)

            val limiter = DynamicsProcessing.Limiter(true, true, 0, 2.0f, 60.0f, 10.0f, -0.5f, 0.0f)
            config.setLimiterAllChannelsTo(limiter)

            DynamicsProcessing(0, audioSessionId, config)
        }.getOrNull()

        if (dp != null) {
            dynamicsProcessing = dp
            @Suppress("DEPRECATION")
            virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()

            _state.update {
                it.copy(
                    available = true,
                    audioSessionId = audioSessionId,
                    engineType = DspEngineType.DYNAMICS_10_BAND
                )
            }
            applyAllParametersToHardware()
            return
        }

        // Fallback engine
        val eq = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        val bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        @Suppress("DEPRECATION")
        val virt = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()

        legacyEqualizer = eq
        legacyBassBoost = bass
        virtualizer = virt

        _state.update {
            it.copy(
                available = eq != null,
                audioSessionId = audioSessionId,
                engineType = if (eq != null) DspEngineType.LEGACY_EQUALIZER else DspEngineType.STANDBY
            )
        }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun switchAbSlot(targetSlot: Char) {
        val current = _state.value.activeSlot
        if (targetSlot != 'A' && targetSlot != 'B') return
        if (targetSlot == current) return

        // Persist outgoing slot
        if (current == 'A') slotA = captureCurrentSlot() else slotB = captureCurrentSlot()

        val incoming = if (targetSlot == 'A') slotA else slotB
        _state.update { s ->
            s.copy(
                activeSlot = targetSlot,
                preampDb = incoming.preampDb,
                bassShelfDb = incoming.bassShelfDb,
                trebleShelfDb = incoming.trebleShelfDb,
                compressorMode = incoming.compressorMode,
                activePresetId = incoming.activePresetId,
                bands = s.bands.mapIndexed { idx, band ->
                    band.copy(gainDb = incoming.bandGainsDb.getOrElse(idx) { 0f })
                }
            )
        }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun copyActiveSlotToOther() {
        val current = captureCurrentSlot()
        if (_state.value.activeSlot == 'A') {
            slotB = current
        } else {
            slotA = current
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setBandGainDb(bandIndex: Int, gainDb: Float) {
        val clamped = snapNearZero(gainDb.coerceIn(-12f, 12f))
        _state.update { s ->
            s.copy(
                enabled = true,
                activePresetId = "CUSTOM",
                bands = s.bands.map { b ->
                    if (b.index == bandIndex) b.copy(gainDb = clamped) else b
                }
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setPreampDb(preampDb: Float) {
        val clamped = snapNearZero(preampDb.coerceIn(-12f, 12f))
        _state.update { it.copy(enabled = true, preampDb = clamped) }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setLimiterEnabled(enabled: Boolean) {
        _state.update { it.copy(limiterEnabled = enabled) }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setCompressorMode(mode: CompressorMode) {
        _state.update {
            it.copy(
                enabled = if (mode != CompressorMode.OFF) true else it.enabled,
                compressorMode = mode
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setBassShelfDb(bassDb: Float) {
        val clamped = snapNearZero(bassDb.coerceIn(-6f, 9f))
        _state.update { it.copy(enabled = true, bassShelfDb = clamped) }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setTrebleShelfDb(trebleDb: Float) {
        val clamped = snapNearZero(trebleDb.coerceIn(-6f, 9f))
        _state.update { it.copy(enabled = true, trebleShelfDb = clamped) }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setStereoWidth(width: Float) {
        val clamped = width.coerceIn(0f, 1f)
        _state.update { it.copy(enabled = true, stereoWidth = clamped) }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setBalanceLr(balance: Float) {
        val clamped = if (abs(balance) < 0.04f) 0f else balance.coerceIn(-1f, 1f)
        _state.update { it.copy(enabled = true, balanceLr = clamped) }
        applyAllParametersToHardware()
    }

    @Synchronized
    fun setMonoEnabled(mono: Boolean) {
        _state.update { it.copy(monoEnabled = mono) }
        onMonoChanged?.invoke(mono)
    }

    @Synchronized
    fun setCrossfadeSeconds(seconds: Int) {
        _state.update { it.copy(crossfadeSeconds = seconds.coerceIn(0, 8)) }
    }

    @Synchronized
    fun setSkipSilence(skip: Boolean) {
        _state.update { it.copy(skipSilence = skip) }
        onSkipSilenceChanged?.invoke(skip)
    }

    @Synchronized
    fun applyStudioPreset(preset: StudioEqPreset) {
        _state.update { s ->
            s.copy(
                enabled = if (preset == StudioEqPreset.FLAT && s.bassShelfDb == 0f && s.trebleShelfDb == 0f) s.enabled else true,
                activePresetId = preset.id,
                preampDb = preset.recommendedPreampDb,
                bands = s.bands.mapIndexed { idx, band ->
                    band.copy(gainDb = preset.gainsDb.getOrElse(idx) { 0f })
                }
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun applyCustomPreset(preset: CustomEqPreset) {
        _state.update { s ->
            s.copy(
                enabled = true,
                activePresetId = preset.id,
                preampDb = preset.preampDb.coerceIn(-12f, 12f),
                bassShelfDb = preset.bassShelfDb.coerceIn(-6f, 9f),
                trebleShelfDb = preset.trebleShelfDb.coerceIn(-6f, 9f),
                stereoWidth = preset.stereoWidth.coerceIn(0f, 1f),
                bands = s.bands.mapIndexed { idx, band ->
                    band.copy(gainDb = preset.bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f))
                }
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun createCustomPresetFromCurrent(name: String): CustomEqPreset {
        val s = _state.value
        val preset = CustomEqPreset(
            id = "custom_${UUID.randomUUID()}",
            name = name.trim().ifEmpty { "Mi Preset" },
            bandGainsDb = s.bands.map { it.gainDb },
            preampDb = s.preampDb,
            bassShelfDb = s.bassShelfDb,
            trebleShelfDb = s.trebleShelfDb,
            stereoWidth = s.stereoWidth
        )
        _state.update { current ->
            current.copy(
                activePresetId = preset.id,
                customPresets = listOf(preset) + current.customPresets
            )
        }
        return preset
    }

    @Synchronized
    fun removeCustomPreset(presetId: String) {
        _state.update { s ->
            s.copy(
                customPresets = s.customPresets.filterNot { it.id == presetId },
                activePresetId = if (s.activePresetId == presetId) "CUSTOM" else s.activePresetId
            )
        }
    }

    @Synchronized
    fun resetFlat() {
        _state.update { s ->
            s.copy(
                activePresetId = StudioEqPreset.FLAT.id,
                preampDb = 0f,
                bassShelfDb = 0f,
                trebleShelfDb = 0f,
                compressorMode = CompressorMode.OFF,
                stereoWidth = 0f,
                balanceLr = 0f,
                bands = s.bands.map { it.copy(gainDb = 0f) }
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun applyDeviceEqProfile(profile: DeviceEqProfile) {
        val compMode = runCatching { CompressorMode.valueOf(profile.compressorModeName) }
            .getOrDefault(CompressorMode.OFF)
        _state.update { s ->
            s.copy(
                enabled = profile.enabled,
                activePresetId = profile.activePresetId,
                preampDb = profile.preampDb.coerceIn(-12f, 12f),
                bassShelfDb = profile.bassShelfDb.coerceIn(-6f, 9f),
                trebleShelfDb = profile.trebleShelfDb.coerceIn(-6f, 9f),
                compressorMode = compMode,
                stereoWidth = profile.stereoWidth.coerceIn(0f, 1f),
                bands = s.bands.mapIndexed { idx, band ->
                    band.copy(gainDb = profile.bandGainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f))
                }
            )
        }
        syncActiveSlot()
        applyAllParametersToHardware()
    }

    @Synchronized
    fun release() {
        releaseInternal()
        currentSessionId = 0
    }

    private fun captureCurrentSlot(): EqAbSlot {
        val s = _state.value
        return EqAbSlot(
            bandGainsDb = s.bands.map { it.gainDb },
            preampDb = s.preampDb,
            bassShelfDb = s.bassShelfDb,
            trebleShelfDb = s.trebleShelfDb,
            compressorMode = s.compressorMode,
            activePresetId = s.activePresetId
        )
    }

    private fun syncActiveSlot() {
        val snap = captureCurrentSlot()
        if (_state.value.activeSlot == 'A') slotA = snap else slotB = snap
    }

    private fun releaseInternal() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { legacyEqualizer?.release() }
        runCatching { legacyBassBoost?.release() }
        runCatching { virtualizer?.release() }
        dynamicsProcessing = null
        legacyEqualizer = null
        legacyBassBoost = null
        virtualizer = null
    }

    private fun applyAllParametersToHardware() {
        val s = _state.value
        val effectiveGains = s.effectiveBandGains()

        dynamicsProcessing?.let { dp ->
            runCatching {
                dp.enabled = s.enabled
                if (s.enabled) {
                    val leftAttenDb = if (s.balanceLr > 0f) -s.balanceLr * 18f else 0f
                    val rightAttenDb = if (s.balanceLr < 0f) s.balanceLr * 18f else 0f
                    dp.setInputGainbyChannel(0, s.preampDb + leftAttenDb)
                    dp.setInputGainbyChannel(1, s.preampDb + rightAttenDb)

                    STUDIO_10_BANDS.forEachIndexed { idx, spec ->
                        val gain = effectiveGains.getOrElse(idx) { 0f }
                        dp.setPreEqBandAllChannelsTo(idx, DynamicsProcessing.EqBand(true, spec.cutoffFreqHz, gain))
                    }

                    // 3-band Multiband Compressor (MBC)
                    val comp = s.compressorMode
                    val mbcActive = comp != CompressorMode.OFF
                    val mbc = DynamicsProcessing.Mbc(true, mbcActive, 3)
                    val mbcCutoffs = floatArrayOf(250f, 4000f, 22050f)
                    for (i in 0 until 3) {
                        mbc.setBand(
                            i,
                            DynamicsProcessing.MbcBand(
                                mbcActive,
                                mbcCutoffs[i],
                                if (i == 0) 15f else 8f,
                                if (i == 0) 140f else 90f,
                                comp.ratio,
                                comp.thresholdDb,
                                6.0f,
                                -90f,
                                1.0f,
                                0f,
                                comp.postGainDb
                            )
                        )
                    }
                    dp.setMbcAllChannelsTo(mbc)

                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        s.limiterEnabled,
                        0,
                        2.0f,
                        60.0f,
                        10.0f,
                        -0.5f,
                        0.0f
                    )
                    dp.setLimiterAllChannelsTo(limiter)
                }
            }
        }

        legacyEqualizer?.let { eq ->
            runCatching {
                eq.enabled = s.enabled
                if (s.enabled) {
                    val count = eq.numberOfBands.toInt()
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    for (i in 0 until count) {
                        val mappedPos = if (count <= 1) 0f else i.toFloat() / (count - 1f) * (effectiveGains.size - 1f)
                        val lower = mappedPos.toInt().coerceIn(0, effectiveGains.lastIndex)
                        val upper = (lower + 1).coerceIn(0, effectiveGains.lastIndex)
                        val frac = mappedPos - lower
                        val db = effectiveGains[lower] * (1f - frac) + effectiveGains[upper] * frac
                        val targetMb = ((db + s.preampDb * 0.5f) * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(i.toShort(), targetMb.toShort())
                    }
                }
            }
        }

        legacyBassBoost?.let { bb ->
            runCatching {
                if (bb.strengthSupported) {
                    bb.enabled = s.enabled && s.bassShelfDb > 0f
                    val strength = ((s.bassShelfDb.coerceAtLeast(0f) / 9f) * 1000f).roundToInt().coerceIn(0, 1000)
                    bb.setStrength(strength.toShort())
                }
            }
        }

        @Suppress("DEPRECATION")
        virtualizer?.let { virt ->
            runCatching {
                if (virt.strengthSupported) {
                    val active = s.enabled && s.stereoWidth > 0.02f
                    virt.enabled = active
                    if (active) {
                        virt.setStrength((s.stereoWidth * 1000f).roundToInt().coerceIn(0, 1000).toShort())
                    }
                }
            }
        }
    }

    private fun snapNearZero(value: Float): Float {
        return if (abs(value) < 0.25f) 0f else (value * 2f).roundToInt() / 2f
    }
}
