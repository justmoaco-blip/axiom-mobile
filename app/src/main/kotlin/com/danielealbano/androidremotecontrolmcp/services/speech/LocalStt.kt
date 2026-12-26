package com.danielealbano.androidremotecontrolmcp.services.speech

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * The speech recogniser that lives inside the app: sherpa-onnx with a compact streaming English model,
 * about 44 MB, downloaded once. It needs no root and works without a network connection after download.
 */
@Singleton
class LocalSttModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private var recognizer: OnlineRecognizer? = null

        /** Where the model is looked for: external files first (adb-pushable), then internal. */
        fun modelDir(): File? =
            listOfNotNull(context.getExternalFilesDir(null), context.filesDir)
                .map { File(it, MODEL_SUBDIR) }
                .firstOrNull { dir -> MODEL_FILES.all { (name, _, _) -> File(dir, name).length() > 0 } }

        fun installed(): Boolean = recognizer != null || modelDir() != null

        /** Downloads the model files from the mirror, reporting 0..1 progress; no-op when present. */
        fun download(onProgress: (Float) -> Unit): Result<Unit> =
            runCatching {
                if (modelDir() != null) return@runCatching
                val root = context.getExternalFilesDir(null) ?: context.filesDir
                val target = File(root, MODEL_SUBDIR).apply { mkdirs() }
                val count = MODEL_FILES.size
                MODEL_FILES.forEachIndexed { index, (name, remote, expectedSha) ->
                    val file = File(target, name)
                    if (file.length() == 0L || sha256(file) != expectedSha) {
                        file.delete()
                        ModelDownloads.fetch("$MIRROR/$remote", file) { part -> onProgress((index + part) / count) }
                        if (sha256(file) != expectedSha) {
                            file.delete()
                            error("SHA-256 verification failed for $name")
                        }
                    }
                }
                onProgress(1f)
            }

        private fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(HASH_BUFFER)
                var count = input.read(buffer)
                while (count >= 0) {
                    digest.update(buffer, 0, count)
                    count = input.read(buffer)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        }

        /** The loaded recogniser (loading takes well under a second); shared by every listener. */
        @Synchronized
        fun recognizer(): OnlineRecognizer {
            recognizer?.let { return it }
            val dir = modelDir() ?: error(NOT_INSTALLED)
            val transducer =
                OnlineTransducerModelConfig(
                    encoder = File(dir, ENCODER).path,
                    decoder = File(dir, DECODER).path,
                    joiner = File(dir, JOINER).path,
                )
            val tokens = File(dir, TOKENS).path
            val model = OnlineModelConfig(transducer = transducer, tokens = tokens, numThreads = THREADS)
            val endpoints =
                EndpointConfig(
                    rule1 = EndpointRule(false, SILENCE_NO_SPEECH_S, 0f),
                    rule2 = EndpointRule(true, SILENCE_AFTER_SPEECH_S, 0f),
                    rule3 = EndpointRule(false, 0f, MAX_UTTERANCE_S),
                )
            val config =
                OnlineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = FEATURE_DIM),
                    modelConfig = model,
                    endpointConfig = endpoints,
                    enableEndpoint = true,
                )
            val loaded = OnlineRecognizer(assetManager = null, config = config)
            recognizer = loaded
            Log.i(TAG, "in-app recogniser loaded from ${dir.path}")
            return loaded
        }

        companion object {
            const val SAMPLE_RATE = 16_000
            const val SIZE_MB = 44
            const val NOT_INSTALLED = "Speech recognition is not installed. Open Settings → Chat and voice and download English offline speech recognition (about 44 MB, one-time download)."
            private const val TAG = "MCP:LocalStt"
            private const val HASH_BUFFER = 64 * 1024
            private const val MODEL_SUBDIR = "stt/zipformer-en-20m"
            private const val ENCODER = "encoder.onnx"
            private const val DECODER = "decoder.onnx"
            private const val JOINER = "joiner.onnx"
            private const val TOKENS = "tokens.txt"
            private const val THREADS = 2
            private const val FEATURE_DIM = 80
            private const val SILENCE_NO_SPEECH_S = 2.4f
            private const val SILENCE_AFTER_SPEECH_S = 1.2f
            private const val MAX_UTTERANCE_S = 20f
            private const val MIRROR =
                "https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17/resolve/main"
            private val MODEL_FILES =
                listOf(
                    Triple(ENCODER, "encoder-epoch-99-avg-1.int8.onnx", "3810755ce7c3ab26b42a8bcf39d191308fa27fb0f53358823ba46141d03b7eb3"),
                    Triple(DECODER, "decoder-epoch-99-avg-1.int8.onnx", "21e2a2acd961b3ac72f55be2f10f1a285e1b0b0ba010d7c0b6eab141411b163c"),
                    Triple(JOINER, "joiner-epoch-99-avg-1.int8.onnx", "e085d73b593cf9b0707f370dbd656d58327d3fe36d80d849202ef81df02cb01e"),
                    Triple(TOKENS, "tokens.txt", "49e3c2646595fd907228b3c6787069658f67b17377c60aeb8619c4551b2316fb"),
                )
        }
    }

/** One act of listening: when it ends, how long it may last, and where the loudness goes. */
class ListenRequest(
    /** Hold-to-talk: listening goes on while this is true. Ignored when [endOnSilence]. */
    val shouldContinue: () -> Boolean,
    val isCancelled: () -> Boolean,
    /** Stop by itself once the speaker has gone quiet (wake word style) instead of on release. */
    val endOnSilence: Boolean,
    val maxMs: Long,
    val onLevel: (Int) -> Unit,
)

/**
 * Listens through the microphone and returns what was said, using [LocalSttModel]. Blocking, like
 * the recogniser of rooted setups it stands in for, and with the same messages when nothing was
 * heard.
 */
@Singleton
class LocalSpeechClient
    @Inject
    constructor(
        private val model: LocalSttModel,
    ) {
        fun available(): Boolean = model.installed()

        fun listen(request: ListenRequest): String {
            val recognizer = model.recognizer()
            val minBuffer =
                AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val bufferSize = max(minBuffer, SAMPLE_RATE * 2 / BUFFERS_PER_SECOND)
            val recorder = openRecorder(bufferSize)
            var decoder: Decoder? = null
            try {
                val decoding = Decoder(recognizer, recognizer.createStream("")).also { decoder = it }
                recorder.startRecording()
                val heard = capture(recorder, bufferSize, decoding, request)
                if (request.isCancelled()) error(CANCELLED_MESSAGE)
                return heard.ifEmpty { error("No speech detected. Move closer to the microphone and try again.") }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                decoder?.release()
            }
        }

        /** Feeds the microphone to [decoder] until the request says stop; returns the text heard. */
        private fun capture(
            recorder: AudioRecord,
            bufferSize: Int,
            decoder: Decoder,
            request: ListenRequest,
        ): String {
            val pcm = ShortArray(bufferSize / 2)
            val silence = SilenceTracker()
            val started = SystemClock.elapsedRealtime()
            var over = false
            while (!over) {
                val now = SystemClock.elapsedRealtime()
                val n = recorder.read(pcm, 0, pcm.size)
                // A microphone taken by another app answers at once with an error: do not spin on it.
                if (n < 0) error("The microphone is unavailable. Another app may be using it.")
                val level = Pcm.level(pcm, n)
                if (n > 0) {
                    request.onLevel(level)
                    decoder.accept(pcm, n)
                }
                val quiet = n > 0 && silence.finished(level, now)
                val released = !request.endOnSilence && !request.shouldContinue()
                val ended = request.endOnSilence && (quiet || decoder.atEndpoint())
                over = request.isCancelled() || released || ended || now - started >= request.maxMs
            }
            return decoder.finish()
        }

        private fun openRecorder(bufferSize: Int): AudioRecord {
            val sources = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)
            val opened =
                sources.firstNotNullOfOrNull { source ->
                    val recorder =
                        AudioRecord(
                            source,
                            SAMPLE_RATE,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufferSize,
                        )
                    recorder.takeIf { it.state == AudioRecord.STATE_INITIALIZED } ?: run {
                        recorder.release()
                        null
                    }
                }
            return opened ?: error("Unable to open the microphone")
        }

        companion object {
            /** The same marker the other recogniser throws, so callers treat a cancel alike. */
            const val CANCELLED_MESSAGE = "__hold_cancelled__"
            private const val SAMPLE_RATE = LocalSttModel.SAMPLE_RATE
            private const val BUFFERS_PER_SECOND = 5
        }
    }

/** One utterance going through the recogniser. */
internal class Decoder(
    private val recognizer: OnlineRecognizer,
    private val stream: OnlineStream,
) {
    fun accept(
        pcm: ShortArray,
        count: Int,
    ) {
        stream.acceptWaveform(Pcm.toFloats(pcm, count), LocalSttModel.SAMPLE_RATE)
        drain()
    }

    /** What has been recognised so far. */
    fun text(): String = recognizer.getResult(stream).text.trim()

    /** True when the recogniser itself judges the sentence finished and has words for it. */
    fun atEndpoint(): Boolean = recognizer.isEndpoint(stream) && text().isNotEmpty()

    /** Starts over for the next sentence on the same stream (a call goes on for many). */
    fun reset() = recognizer.reset(stream)

    fun release() = stream.release()

    /** Tells the recogniser no more audio is coming and returns the final text. */
    fun finish(): String {
        // A little trailing silence lets the last syllable through the model's look-ahead.
        stream.acceptWaveform(FloatArray(LocalSttModel.SAMPLE_RATE / 2), LocalSttModel.SAMPLE_RATE)
        stream.inputFinished()
        drain()
        return text()
    }

    private fun drain() {
        while (recognizer.isReady(stream)) recognizer.decode(stream)
    }
}
