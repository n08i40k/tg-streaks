package ru.n08i40k.streaks.ui.upgrade

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import org.telegram.messenger.ApplicationLoader
import ru.n08i40k.streaks.util.Logger
import ru.n08i40k.streaks.util.dp
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import ru.n08i40k.streaks.ui.upgrade.UpgradeTimeline as T

internal class StreakUpgradeVideo(
    val file: File,
    val thumb: File,
    val width: Int,
    val height: Int
) {
    companion object {
        const val TAIL = 2.5f
        const val LENGTH = T.DURATION + TAIL
        const val DURATION_MS = (LENGTH * 1000).toLong()
    }
}

internal class StreakUpgradeRecorder(
    private val scene: StreakUpgradeSceneView,
    private val upgrade: StreakUpgrade,
    private val background: Int,
    private val onComplete: (StreakUpgradeVideo?) -> Unit,
) {
    private companion object {
        val FRAME_SIZES = listOf(1080 to 1404, 960 to 1248)
        const val BOX_WIDTH_DP = 400
        const val SIDE_FEATHER_DP = 60
        const val EDGE_FEATHER_DP = 20

        const val FPS = 30
        const val VIDEO_BIT_RATE = 20_000_000
        const val AUDIO_BIT_RATE = 96_000
        const val CODEC_TIMEOUT_US = 10_000L
    }

    private class EncodedSample(
        val data: ByteArray,
        val timeUs: Long,
        val flags: Int
    )

    private class EncodedTrack(
        val format: MediaFormat,
        val samples: List<EncodedSample>
    )

    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("streak-upgrade-recorder")
        .apply { start() }
    private val worker = Handler(thread.looper)

    private val stamp = System.currentTimeMillis()
    private val cacheDir = ApplicationLoader.applicationContext.cacheDir

    private val encoderName: String?
    private val frameWidth: Int
    private val frameHeight: Int

    init {
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)

        val supported = FRAME_SIZES.firstNotNullOfOrNull { (width, height) ->
            codecs.findEncoderForFormat(videoFormat(width, height))
                ?.let { Triple(it, width, height) }
        }

        encoderName = supported?.first

        frameWidth = supported?.second
            ?: FRAME_SIZES.last().first

        frameHeight = supported?.third
            ?: FRAME_SIZES.last().second
    }

    private val video = StreakUpgradeVideo(
        File(cacheDir, "streak-upgrade-$stamp.mp4"),
        File(cacheDir, "streak-upgrade-$stamp.jpg"),
        frameWidth,
        frameHeight,
    )

    private val pixelsPerDp = frameWidth / BOX_WIDTH_DP.toFloat()
    private val feathers = listOf(
        feather(
            0f,
            0f,
            SIDE_FEATHER_DP * pixelsPerDp,
            frameHeight.toFloat(),
            horizontal = true
        ),
        feather(
            frameWidth.toFloat(),
            0f,
            frameWidth - SIDE_FEATHER_DP * pixelsPerDp,
            frameHeight.toFloat(),
            horizontal = true,
        ),
        feather(
            0f,
            0f,
            frameWidth.toFloat(),
            EDGE_FEATHER_DP * pixelsPerDp,
            horizontal = false
        ),
        feather(
            0f,
            frameHeight.toFloat(),
            frameWidth.toFloat(),
            frameHeight - EDGE_FEATHER_DP * pixelsPerDp,
            horizontal = false,
        ),
    )

    private var audio: EncodedTrack? = null
    private var encoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var muxerStarted = false
    private var videoTrack = -1
    private var firstVideoTimeUs = -1L

    private var surface: Surface? = null
    private var nextFrameAt = 0f
    private var done = false

    private val callback = object : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
            val muxer = muxer
                ?: return

            val audio = audio
                ?: return

            videoTrack = muxer.addTrack(format)

            val audioTrack = muxer.addTrack(audio.format)

            muxer.start()
            muxerStarted = true

            val info = MediaCodec.BufferInfo()

            for (sample in audio.samples) {
                info.set(0, sample.data.size, sample.timeUs, sample.flags)
                muxer.writeSampleData(audioTrack, ByteBuffer.wrap(sample.data), info)
            }
        }

        override fun onOutputBufferAvailable(
            codec: MediaCodec,
            index: Int,
            info: MediaCodec.BufferInfo
        ) {
            try {
                val buffer = codec.getOutputBuffer(index)

                if (buffer != null && muxerStarted && info.size > 0 &&
                    info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                ) {
                    if (firstVideoTimeUs < 0)
                        firstVideoTimeUs = info.presentationTimeUs

                    info.presentationTimeUs -= firstVideoTimeUs
                    muxer?.writeSampleData(videoTrack, buffer, info)
                }

                codec.releaseOutputBuffer(index, false)
            } catch (error: Exception) {
                fail(error)
                return
            }

            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0)
                complete()
        }

        override fun onError(codec: MediaCodec, error: MediaCodec.CodecException) = fail(error)
    }

    fun start() {
        worker.post {
            try {
                audio = encodeAudio(
                    StreakUpgradeSound.render(
                        upgrade.from.length,
                        upgrade.to.length,
                        StreakUpgradeVideo.LENGTH
                    )
                )

                muxer = MediaMuxer(video.file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                val codec = encoderName
                    ?.let(MediaCodec::createByCodecName)
                    ?: MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)

                encoder = codec

                codec.setCallback(callback, worker)

                val format = withBestProfile(codec, videoFormat(frameWidth, frameHeight))
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)

                val input = codec.createInputSurface()

                codec.start()
                main.post { beginCapture(input) }
            } catch (error: Exception) {
                fail(error)
            }
        }
    }

    fun cancel() {
        if (done)
            return

        done = true
        stopCapture()
        releaseAndDelete()
    }

    private fun beginCapture(input: Surface) {
        if (done) {
            input.release()
            return
        }

        surface = input
        scene.onFrameUpdated = ::onFrame

        if (!scene.replay())
            fail(IllegalStateException("upgrade scene cannot be replayed"))
    }

    private fun stopCapture() {
        scene.onFrameUpdated = null
        surface?.release()
        surface = null
    }

    private fun onFrame(ambient: Float) {
        val surface = surface
            ?: return

        if (ambient < nextFrameAt)
            return

        nextFrameAt = (floor(ambient * FPS) + 1) / FPS

        try {
            val canvas = surface.lockHardwareCanvas()

            try {
                drawFrame(canvas)
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }

            if (ambient < StreakUpgradeVideo.LENGTH)
                return

            scene.onFrameUpdated = null
            writeThumb()
            encoder?.signalEndOfInputStream()
        } catch (error: Exception) {
            fail(error)
        }
    }

    private fun drawFrame(canvas: Canvas) {
        canvas.drawColor(background)

        val scale = frameWidth / (dp(BOX_WIDTH_DP) * scene.contentScale)
        canvas.save()

        canvas.translate(frameWidth / 2f, frameHeight / 2f)
        canvas.scale(scale, scale)
        canvas.translate(-scene.width / 2f, -scene.anchorViewY)

        scene.draw(canvas)

        canvas.restore()

        for ((rect, paint) in feathers)
            canvas.drawRect(rect, paint)
    }

    private fun writeThumb() {
        val bitmap = Bitmap.createBitmap(frameWidth / 2, frameHeight / 2, Bitmap.Config.ARGB_8888)

        val canvas = Canvas(bitmap)
        canvas.scale(.5f, .5f)
        drawFrame(canvas)

        val posted = worker.post {
            try {
                video.thumb
                    .outputStream()
                    .use { bitmap.compress(Bitmap.CompressFormat.JPEG, 87, it) }
            } finally {
                bitmap.recycle()
            }
        }

        if (!posted)
            bitmap.recycle()
    }

    private fun feather(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        horizontal: Boolean
    ): Pair<RectF, Paint> {
        val transparent = background and 0x00FFFFFF

        val shader =
            if (horizontal) {
                LinearGradient(
                    x0,
                    0f,
                    x1,
                    0f,
                    background,
                    transparent,
                    Shader.TileMode.CLAMP
                )
            } else {
                LinearGradient(
                    0f,
                    y0,
                    0f,
                    y1,
                    background,
                    transparent,
                    Shader.TileMode.CLAMP
                )
            }

        val rect = RectF(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))

        return rect to Paint()
            .apply { this.shader = shader }
    }

    private fun videoFormat(width: Int, height: Int) =
        MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
            .apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(
                    MediaFormat.KEY_BIT_RATE,
                    VIDEO_BIT_RATE
                )
                setInteger(
                    MediaFormat.KEY_FRAME_RATE,
                    FPS
                )
                setInteger(
                    MediaFormat.KEY_I_FRAME_INTERVAL,
                    1
                )
            }

    private fun withBestProfile(codec: MediaCodec, format: MediaFormat): MediaFormat {
        val high = runCatching {
            codec.codecInfo
                .getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                .profileLevels
                .filter { it.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh }
                .maxByOrNull { it.level }
        }
            .getOrNull()
            ?: return format

        format.setInteger(MediaFormat.KEY_PROFILE, high.profile)
        format.setInteger(MediaFormat.KEY_LEVEL, high.level)

        return format
    }

    private fun encodeAudio(pcm: ShortArray): EncodedTrack {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            StreakUpgradeSound.SAMPLE_RATE,
            1
        )

        format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        format.setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BIT_RATE)

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val samples = ArrayList<EncodedSample>()
            val info = MediaCodec.BufferInfo()
            var outputFormat: MediaFormat? = null
            var offset = 0
            var inputDone = false

            while (true) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)

                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!
                        buffer.clear()

                        val count = minOf(buffer.remaining() / 2, pcm.size - offset)

                        buffer
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer()
                            .put(pcm, offset, count)

                        val timeUs = offset * 1_000_000L / StreakUpgradeSound.SAMPLE_RATE

                        offset += count
                        inputDone = offset >= pcm.size

                        val flags =
                            if (inputDone)
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            else
                                0

                        codec.queueInputBuffer(index, 0, count * 2, timeUs, flags)
                    }
                }

                val index = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)

                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)
                    outputFormat = codec.outputFormat

                if (index < 0)
                    continue

                val buffer = codec.getOutputBuffer(index)!!

                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val data = ByteArray(info.size)
                    buffer.position(info.offset)
                    buffer.get(data)
                    samples += EncodedSample(data, info.presentationTimeUs, info.flags)
                }

                codec.releaseOutputBuffer(index, false)

                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0)
                    break
            }

            return EncodedTrack(
                checkNotNull(outputFormat) { "AAC encoder gave no output format" },
                samples
            )
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }

    private fun complete() {
        val error = runCatching { muxer?.stop() }
            .exceptionOrNull()

        muxerStarted = false
        release()

        if (error != null) {
            fail(error)
            return
        }

        main.post {
            if (done)
                return@post

            done = true
            stopCapture()
            onComplete(video)
        }
    }

    private fun fail(error: Throwable) {
        Logger.info("[Upgrade story] Recording failed: ${error.javaClass.simpleName}: ${error.message}")

        main.post {
            if (done)
                return@post

            done = true
            stopCapture()
            releaseAndDelete()
            onComplete(null)
        }
    }

    private fun release() {
        encoder?.let {
            runCatching { it.stop() }
            it.release()
        }
        encoder = null

        muxer?.let {
            if (muxerStarted)
                runCatching { it.stop() }
            runCatching { it.release() }
        }
        muxer = null

        muxerStarted = false
        thread.quitSafely()
    }

    private fun releaseAndDelete() {
        val posted = worker.post {
            release()
            deleteFiles()
        }

        if (!posted)
            deleteFiles()
    }

    private fun deleteFiles() {
        video.file.delete()
        video.thumb.delete()
    }
}
