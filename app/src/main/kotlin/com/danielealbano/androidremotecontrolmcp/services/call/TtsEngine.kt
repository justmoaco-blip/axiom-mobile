package com.danielealbano.androidremotecontrolmcp.services.call

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline English text-to-speech using sherpa-onnx and the single-speaker Piper John voice.
 * John is a deeper US English male voice. Its public-domain training data is suitable for private
 * and commercial use. The compact int8 speech pack downloads once on first voice call; it is not
 * part of the APK or the separate AXIOM language model.
 */
@Singleton
class TtsEngine
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private var tts: OfflineTts? = null

        val sampleRate: Int get() = tts?.sampleRate() ?: DEFAULT_RATE

        val numSpeakers: Int get() = tts?.numSpeakers() ?: 1

        /** Where the model is looked for: external files first (adb-pushable), then internal. */
        fun modelDir(): File? =
            listOfNotNull(context.getExternalFilesDir(null), context.filesDir)
                .map { File(it, MODEL_SUBDIR) }
                .firstOrNull {
                    File(it, MODEL_FILE).length() > MIN_MODEL_BYTES &&
                        File(it, "tokens.txt").isFile &&
                        File(it, "$DATA_DIR/phontab").isFile &&
                        File(it, DATA_DIR).isDirectory
                }

        fun isReady(): Boolean = tts != null || modelDir() != null

        /** Downloads and safely extracts the voice pack once; reports 0..1 progress. */
        fun download(onProgress: (Float) -> Unit): Result<Unit> =
            runCatching {
                if (modelDir() != null) return@runCatching
                val base = context.getExternalFilesDir(null) ?: context.filesDir
                val target = File(base, "tts").apply { mkdirs() }
                val archive = File(base, ARCHIVE_NAME)
                if (!archive.isFile || archive.length() != ARCHIVE_BYTES || sha256(archive) != ARCHIVE_SHA256) {
                    archive.delete()
                    // AXIOM ships its adult male English voice pack inside the APK.
                    // Keep the network fallback for older installations only.
                    val bundled = runCatching { context.assets.open(TTS_ASSET).use { input ->
                        archive.outputStream().buffered().use { output -> input.copyTo(output, BUFFER) }
                    } }.isSuccess
                    if (!bundled) {
                        archive.delete()
                        fetch(ARCHIVE_URL, archive) { part -> onProgress(part * DOWNLOAD_PROGRESS) }
                    }
                }
                check(archive.length() == ARCHIVE_BYTES && sha256(archive) == ARCHIVE_SHA256) {
                    "The downloaded English voice pack failed its SHA-256 check"
                }
                extractArchive(archive, target)
                check(archive.delete() || !archive.exists()) { "Unable to remove temporary voice archive" }
                check(modelDir() != null) { "The downloaded English voice pack is incomplete" }
                onProgress(1f)
            }

        /** Loads the model into memory; safe to call twice. */
        @Synchronized
        fun load() {
            if (tts != null) return
            val dir = modelDir() ?: error("English voice package is not installed")
            val vits =
                OfflineTtsVitsModelConfig(
                    model = File(dir, MODEL_FILE).path,
                    tokens = File(dir, "tokens.txt").path,
                    dataDir = File(dir, DATA_DIR).path,
                )
            val config =
                OfflineTtsConfig(
                    model =
                        OfflineTtsModelConfig(
                            vits = vits,
                            numThreads = THREADS,
                            debug = false,
                            provider = "cpu",
                        ),
                    maxNumSentences = 1,
                )
            tts = OfflineTts(assetManager = null, config = config)
            Log.i(TAG, "English male John TTS loaded rate=${tts?.sampleRate()} speakers=${tts?.numSpeakers()}")
        }

        /**
         * Synthesises [text] with voice [speaker], handing audio to [onChunk] as it is produced;
         * returning false from [onChunk] stops early (hang-up). Samples are 16-bit PCM at [sampleRate].
         */
        fun speak(
            text: String,
            speaker: Int,
            onChunk: (ShortArray) -> Boolean,
        ) {
            val engine = tts ?: error("Speech engine is not loaded")
            engine.generateWithCallback(
                text,
                speaker.coerceIn(0, (engine.numSpeakers() - 1).coerceAtLeast(0)),
                SPEED,
            ) { samples ->
                if (onChunk(toPcm(samples))) 1 else 0
            }
        }

        fun release() {
            tts?.release()
            tts = null
        }

        private fun toPcm(samples: FloatArray): ShortArray =
            ShortArray(samples.size) { i -> (samples[i].coerceIn(-1f, 1f) * PCM_SCALE).toInt().toShort() }

        private fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(BUFFER)
                var count = input.read(buffer)
                while (count >= 0) {
                    digest.update(buffer, 0, count)
                    count = input.read(buffer)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        }

        /** Extract only regular files/directories and reject paths that escape the destination. */
        private fun extractArchive(
            archive: File,
            destination: File,
        ) {
            val root = destination.canonicalFile
            val rootPrefix = root.path + File.separator
            val hardLinks = mutableListOf<Pair<File, File>>()
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive)))).use { tar ->
                var entry = tar.nextTarEntry
                while (entry != null) {
                    val output = File(root, entry.name).canonicalFile
                    check(output.path.startsWith(rootPrefix)) { "Unsafe path in voice archive: ${entry.name}" }
                    when {
                        entry.isDirectory -> check(output.mkdirs() || output.isDirectory) { "Unable to create voice directory" }
                        entry.isSymbolicLink -> {
                            val linkTarget = File(output.parentFile, entry.linkName).canonicalFile
                            check(linkTarget.path.startsWith(rootPrefix)) {
                                "Unsafe symbolic link in voice archive: ${entry.name}"
                            }
                            output.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                            if (Files.exists(output.toPath()) || Files.isSymbolicLink(output.toPath())) output.delete()
                            Files.createSymbolicLink(
                                output.toPath(),
                                output.parentFile.toPath().relativize(linkTarget.toPath()),
                            )
                        }
                        entry.isLink -> {
                            val linkTarget = File(root, entry.linkName).canonicalFile
                            check(linkTarget.path.startsWith(rootPrefix)) { "Unsafe hard link in voice archive: ${entry.name}" }
                            output.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                            hardLinks += output to linkTarget
                        }
                        entry.isFile -> {
                            check(entry.size <= MAX_EXTRACTED_FILE_BYTES) { "Voice archive entry is too large" }
                            output.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                            output.outputStream().buffered().use { out -> tar.copyTo(out) }
                        }
                    }
                    entry = tar.nextTarEntry
                }
            }
            hardLinks.forEach { (output, target) ->
                check(target.isFile) { "Voice archive hard-link target is missing" }
                if (Files.exists(output.toPath()) || Files.isSymbolicLink(output.toPath())) output.delete()
                Files.createLink(output.toPath(), target.toPath())
            }
        }

        private fun fetch(
            url: String,
            into: File,
            onPart: (Float) -> Unit,
        ) {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = CONNECT_MS
                conn.readTimeout = READ_MS
                conn.instanceFollowRedirects = true
                check(conn.responseCode in OK_RANGE) { "Download failed HTTP ${conn.responseCode}: $url" }
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: 0L
                check(total == 0L || total <= MAX_ARCHIVE_BYTES) { "Voice archive exceeds the permitted size" }
                val tmp = File(into.path + ".part")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(BUFFER)
                        var done = 0L
                        var n = input.read(buf)
                        while (n >= 0) {
                            done += n
                            check(done <= MAX_ARCHIVE_BYTES) { "Voice archive exceeds the permitted size" }
                            out.write(buf, 0, n)
                            if (total > 0) onPart(done.toFloat() / total)
                            n = input.read(buf)
                        }
                    }
                }
                check(tmp.renameTo(into)) { "Unable to write ${into.name}" }
            } finally {
                conn.disconnect()
            }
        }

        companion object {
            private const val TAG = "MCP:Tts"
            const val MODEL_SUBDIR = "tts/vits-piper-en_US-john-medium-int8"
            private const val MODEL_FILE = "en_US-john-medium.onnx"
            private const val DATA_DIR = "espeak-ng-data"
            private const val MIN_MODEL_BYTES = 15_000_000L
            private const val MAX_ARCHIVE_BYTES = 200L * 1024 * 1024
            private const val MAX_EXTRACTED_FILE_BYTES = 150L * 1024 * 1024
            private const val DOWNLOAD_PROGRESS = 0.9f
            private const val DEFAULT_RATE = 22_050
            private const val THREADS = 2
            private const val SPEED = 0.92f
            private const val PCM_SCALE = 32767f
            private const val CONNECT_MS = 20_000
            private const val READ_MS = 120_000
            private const val BUFFER = 64 * 1024
            private val OK_RANGE = 200..299
            private const val ARCHIVE_NAME = "vits-piper-en_US-john-medium-int8.tar.bz2"
            private const val TTS_ASSET = "tts/vits-piper-en_US-john-medium-int8.tar.bz2"
            private const val ARCHIVE_BYTES = 20_800_096L
            private const val ARCHIVE_SHA256 = "2ea2f6cf88bba033be71c941d00cd4d2af35d23655b5d68b7fe8239d519f17b4"
            private const val ARCHIVE_URL =
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-john-medium-int8.tar.bz2"
        }
    }
