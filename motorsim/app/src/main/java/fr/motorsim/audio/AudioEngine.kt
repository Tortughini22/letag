package fr.motorsim.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import fr.motorsim.sim.SimCore

/**
 * Sortie audio Android basse latence (AudioTrack en mode PERFORMANCE_MODE_LOW_LATENCY, float, stéréo).
 * Le thread audio cadence aussi la simulation mécanique.
 */
class AudioEngine(ctx: Context, sim: SimCore) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val sampleRate: Int = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48000
    private val burst: Int = (am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256).coerceIn(64, 1024)
    val core = AudioCore(sim, sampleRate)
    @Volatile private var running = false
    private var thread: Thread? = null
    private var track: AudioTrack? = null
    /** Mesures réelles du fil audio (mode diagnostic) : durée d'un tampon, temps de calcul moyen et maxi. */
    val bufferMs: Float get() = burst * 1000f / sampleRate
    @Volatile var renderMsAvg = 0f; private set
    @Volatile var renderMsMax = 0f; private set
    val underruns: Int get() = try { track?.underrunCount ?: 0 } catch (e: Exception) { 0 }

    fun start() {
        if (running) return
        if (android.os.Build.FINGERPRINT == "robolectric") return // tests hors appareil : pas de sortie audio
        val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(fmt)
            .setBufferSizeInBytes(maxOf(min, burst * 8 * 4))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        running = true
        t.play()
        thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val frames = burst
            val buf = FloatArray(frames * 2)
            var maxDecay = 0
            while (running) {
                val t0 = System.nanoTime()
                core.render(buf, frames)
                val ms = (System.nanoTime() - t0) / 1e6f
                renderMsAvg += (ms - renderMsAvg) * 0.02f
                if (ms > renderMsMax) { renderMsMax = ms; maxDecay = 0 } else if (++maxDecay > 2000) { renderMsMax = ms; maxDecay = 0 }
                t.write(buf, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
            }
        }, "motorsim-audio").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
        track?.let { it.pause(); it.flush(); it.release() }
        track = null
    }
}
