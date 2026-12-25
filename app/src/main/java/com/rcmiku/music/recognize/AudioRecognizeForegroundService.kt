package com.rcmiku.music.recognize

import android.annotation.SuppressLint
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.media3.common.util.UnstableApi
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.data.RecognizeHistoryRepository
import com.rcmiku.music.island.DynamicIslandOverlayController
import com.rcmiku.ncmapi.afp.AfpFingerprintEngine
import com.rcmiku.ncmapi.api.recognize.RecognizeApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Arrays
import java.util.concurrent.atomic.AtomicBoolean

class AudioRecognizeForegroundService : Service() {

    companion object {
        const val ACTION_START_MIC = "com.snowflake.music.action.RECOGNIZE_START_MIC"
        const val ACTION_START_INTERNAL = "com.snowflake.music.action.RECOGNIZE_START_INTERNAL"
        const val ACTION_STOP = "com.snowflake.music.action.RECOGNIZE_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        private const val CHANNEL_ID = "snowflake_audio_recognize"
        private const val NOTIFICATION_ID = 3102

        private val PROGRESSIVE_WINDOWS_SEC = intArrayOf(3, 6, 9, 12)
        private const val MAX_LISTEN_SECONDS = 12
        private const val SILENCE_PEAK_THRESHOLD = 0.002f

        fun startMic(context: Context) {
            val intent = Intent(context, AudioRecognizeForegroundService::class.java).apply {
                action = ACTION_START_MIC
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startInternal(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, AudioRecognizeForegroundService::class.java).apply {
                action = ACTION_START_INTERNAL
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioRecognizeForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stopping = AtomicBoolean(false)
    private val terminalStateReached = AtomicBoolean(false)

    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MIC -> {
                stopping.set(false)
                terminalStateReached.set(false)
                startForegroundSafe(
                    mode = RecognizeSourceMode.MIC,
                    foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else {
                        0
                    }
                )
                DynamicIslandOverlayController.bindRecognizeHost(this)
                beginMicCapture()
            }

            ACTION_START_INTERNAL -> {
                stopping.set(false)
                terminalStateReached.set(false)
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_RESULT_DATA,
                    Intent::class.java
                )
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.Error(
                            RecognizeSourceMode.INTERNAL,
                            "当前系统版本不支持内录识曲（需 Android 10+），请切换麦克风识曲"
                        )
                    )
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.Error(
                            RecognizeSourceMode.INTERNAL,
                            "未获得屏幕音频捕获授权"
                        )
                    )
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                // Android 14-16 red line: startForeground(MEDIA_PROJECTION) MUST run BEFORE getMediaProjection().
                val fgOk = startForegroundSafe(
                    mode = RecognizeSourceMode.INTERNAL,
                    foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    } else {
                        0
                    }
                )
                if (!fgOk) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.Error(
                            RecognizeSourceMode.INTERNAL,
                            "启动内录前台服务失败，请重试"
                        )
                    )
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                DynamicIslandOverlayController.bindRecognizeHost(this)
                beginInternalCapture(resultCode, resultData)
            }

            ACTION_STOP -> {
                terminalStateReached.set(true)
                if (RecognizeCaptureHub.state.value is RecognizeUiState.Listening) {
                    RecognizeCaptureHub.reset()
                }
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafe(mode: RecognizeSourceMode, foregroundType: Int): Boolean {
        return try {
            val notification = buildNotification(mode)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && foregroundType != 0) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, foregroundType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(
                    mode,
                    "无法启动识曲服务：${e.message ?: e.javaClass.simpleName}"
                )
            )
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginMicCapture() {
        cancelCurrentCaptureOnly()
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(RecognizeSourceMode.MIC, "初始化麦克风缓冲区失败")
            )
            stopSelfSafely()
            return
        }

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, sampleRate)
            )
        } catch (e: Exception) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(
                    RecognizeSourceMode.MIC,
                    "打开麦克风失败：${e.message ?: "请检查录音权限"}"
                )
            )
            stopSelfSafely()
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(RecognizeSourceMode.MIC, "麦克风初始化失败")
            )
            stopSelfSafely()
            return
        }

        audioRecord = recorder
        launchCaptureLoop(
            mode = RecognizeSourceMode.MIC,
            recorder = recorder,
            sampleRate = sampleRate
        )
    }

    @SuppressLint("MissingPermission")
    private fun beginInternalCapture(resultCode: Int, resultData: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        cancelCurrentCaptureOnly()

        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, resultData)
        } catch (e: Exception) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(
                    RecognizeSourceMode.INTERNAL,
                    "获取内录授权失败：${e.message ?: e.javaClass.simpleName}"
                )
            )
            stopSelfSafely()
            return
        }

        if (projection == null) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(RecognizeSourceMode.INTERNAL, "系统未返回有效内录会话")
            )
            stopSelfSafely()
            return
        }

        // Android 14+ requires registering a callback BEFORE capturing audio/video.
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (!stopping.get() && terminalStateReached.compareAndSet(false, true)) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.NoMatch(
                            RecognizeSourceMode.INTERNAL,
                            "内录授权已结束，可重新开始识曲"
                        )
                    )
                    stopSelfSafely()
                }
            }
        }
        projection.registerCallback(callback, mainHandler)
        mediaProjection = projection
        projectionCallback = callback

        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val sampleRate = 44100
        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 2)

        val recorder = try {
            AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .setBufferSizeInBytes(minBuf * 2)
                .build()
        } catch (e: Exception) {
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(
                    RecognizeSourceMode.INTERNAL,
                    "创建内录采集器失败：${e.message ?: e.javaClass.simpleName}"
                )
            )
            stopSelfSafely()
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            RecognizeCaptureHub.update(
                RecognizeUiState.Error(RecognizeSourceMode.INTERNAL, "内录采集器初始化失败")
            )
            stopSelfSafely()
            return
        }

        audioRecord = recorder
        launchCaptureLoop(
            mode = RecognizeSourceMode.INTERNAL,
            recorder = recorder,
            sampleRate = sampleRate
        )
    }

    private fun launchCaptureLoop(
        mode: RecognizeSourceMode,
        recorder: AudioRecord,
        sampleRate: Int
    ) {
        captureJob = serviceScope.launch {
            val maxSamples = sampleRate * MAX_LISTEN_SECONDS
            var pcmBuffer = FloatArray(maxSamples)
            var totalSamples = 0
            var nextAttemptIdx = 0
            var peakRms = 0f
            val chunkSize = (sampleRate * 0.05f).toInt().coerceAtLeast(512) // ~50ms RMS chunks
            val readBuf = ShortArray(chunkSize)
            var matchInFlight: Job? = null
            var matched = false

            try {
                recorder.startRecording()
                if (RecognizeStateGuard.canEmitListening(stopping.get(), terminalStateReached.get())) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.Listening(
                            mode = mode,
                            elapsedSeconds = 0f,
                            rmsLevel = 0f,
                            currentAttempt = 0,
                            statusText = if (mode == RecognizeSourceMode.INTERNAL) {
                                "正在捕获设备音频…"
                            } else {
                                "正在聆听…"
                            }
                        )
                    )
                }

                while (!stopping.get() && !terminalStateReached.get() && !matched && totalSamples < maxSamples) {
                    val read = recorder.read(readBuf, 0, readBuf.size)
                    if (read <= 0) {
                        if (read < 0) break
                        continue
                    }

                    val copyLen = minOf(read, maxSamples - totalSamples)
                    for (i in 0 until copyLen) {
                        pcmBuffer[totalSamples + i] = readBuf[i] / 32768.0f
                    }
                    totalSamples += copyLen

                    val rms = RecognizeCaptureHub.computeNormalizedRms(readBuf, read)
                    if (rms > peakRms) peakRms = rms
                    val elapsedSec = totalSamples.toFloat() / sampleRate.toFloat()

                    if (RecognizeStateGuard.canEmitListening(stopping.get(), terminalStateReached.get())) {
                        RecognizeCaptureHub.update(
                            RecognizeUiState.Listening(
                                mode = mode,
                                elapsedSeconds = elapsedSec,
                                rmsLevel = rms,
                                currentAttempt = nextAttemptIdx,
                                statusText = if (nextAttemptIdx == 0) {
                                    if (mode == RecognizeSourceMode.INTERNAL) "正在捕获设备音频…" else "正在聆听…"
                                } else {
                                    "正在匹配特征（第 ${nextAttemptIdx} 次）…"
                                }
                            )
                        )
                    }

                    if (nextAttemptIdx < PROGRESSIVE_WINDOWS_SEC.size) {
                        val targetSec = PROGRESSIVE_WINDOWS_SEC[nextAttemptIdx]
                        if (elapsedSec >= targetSec && (matchInFlight == null || !matchInFlight.isActive)) {
                            val snapshot = Arrays.copyOf(pcmBuffer, totalSamples)
                            val attemptNum = nextAttemptIdx + 1
                            nextAttemptIdx++

                            matchInFlight = launch {
                                val hit = tryMatchSnapshot(
                                    mode = mode,
                                    snapshot = snapshot,
                                    sampleRate = sampleRate,
                                    seconds = targetSec.toDouble()
                                )
                                if (hit) {
                                    matched = true
                                    stopSelfSafely()
                                }
                            }

                            if (RecognizeStateGuard.canEmitListening(stopping.get(), terminalStateReached.get())) {
                                RecognizeCaptureHub.update(
                                    RecognizeUiState.Listening(
                                        mode = mode,
                                        elapsedSeconds = elapsedSec,
                                        rmsLevel = rms,
                                        currentAttempt = attemptNum,
                                        statusText = "正在匹配特征（第 $attemptNum 次）…"
                                    )
                                )
                            }
                        }
                    }
                }

                // Wait briefly for the final in-flight attempt (e.g., 12s window)
                if (!matched && !stopping.get() && !terminalStateReached.get()) {
                    matchInFlight?.join()
                }

                if (!matched && !stopping.get() && terminalStateReached.compareAndSet(false, true)) {
                    val message = if (mode == RecognizeSourceMode.INTERNAL && peakRms < SILENCE_PEAK_THRESHOLD) {
                        "未捕获到音频信号，目标应用可能限制了内录或当前未发声，可尝试切换麦克风识曲"
                    } else {
                        "未识别到匹配歌曲，请靠近音源或重试"
                    }
                    RecognizeCaptureHub.update(RecognizeUiState.NoMatch(mode, message))
                }
            } catch (e: Exception) {
                if (!stopping.get() && terminalStateReached.compareAndSet(false, true)) {
                    RecognizeCaptureHub.update(
                        RecognizeUiState.Error(
                            mode,
                            "音频采集异常：${e.message ?: e.javaClass.simpleName}"
                        )
                    )
                }
            } finally {
                matchInFlight?.cancel()
                pcmBuffer = FloatArray(0)
                stopSelfSafely()
            }
        }
    }

    private suspend fun tryMatchSnapshot(
        mode: RecognizeSourceMode,
        snapshot: FloatArray,
        sampleRate: Int,
        seconds: Double
    ): Boolean {
        val fpResult = runCatching {
            AfpFingerprintEngine.fingerprintAdaptive(
                pcm = snapshot,
                sampleRate = sampleRate,
                offsetSec = 0.0,
                seconds = seconds
            )
        }.getOrNull() ?: return false

        val response = RecognizeApi.audioMatch(
            rawFingerprintBase64 = fpResult.base64Fingerprint,
            durationSeconds = fpResult.info.duration
        ).getOrNull() ?: return false

        if (response.code == 200 && response.candidates.isNotEmpty() && !stopping.get()) {
            val topCandidates = RecognizeStateGuard.deduplicateTopCandidates(response.candidates)
            if (topCandidates.isEmpty()) return false
            // Atomic terminal transition prevents any trailing audio frame from overwriting Matched!
            if (!terminalStateReached.compareAndSet(false, true)) return false
            val top = topCandidates.first()
            runCatching {
                RecognizeHistoryRepository.add(
                    context = applicationContext,
                    song = top.song,
                    startTimeMs = top.startTimeMs
                )
            }
            RecognizeCaptureHub.update(
                RecognizeUiState.Matched(mode = mode, candidates = topCandidates)
            )
            return true
        }
        return false
    }

    private fun cancelCurrentCaptureOnly() {
        captureJob?.cancel()
        captureJob = null
        releaseRecorder()
        releaseProjection()
    }

    private fun releaseRecorder() {
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            }
            runCatching { rec.release() }
        }
    }

    private fun releaseProjection() {
        val proj = mediaProjection
        val cb = projectionCallback
        mediaProjection = null
        projectionCallback = null
        if (proj != null) {
            if (cb != null) {
                runCatching { proj.unregisterCallback(cb) }
            }
            runCatching { proj.stop() }
        }
    }

    private fun stopSelfSafely() {
        if (!stopping.compareAndSet(false, true)) return
        captureJob?.cancel()
        captureJob = null
        releaseRecorder()
        releaseProjection()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DynamicIslandOverlayController.onConfigurationChanged(this, newConfig)
    }

    override fun onDestroy() {
        DynamicIslandOverlayController.unbindRecognizeHost(this)
        stopSelfSafely()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "听歌识曲",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "仅在听歌识曲期间临时运行，识别完成后自动关闭"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    @AndroidxOptIn(UnstableApi::class)
    private fun buildNotification(mode: RecognizeSourceMode): Notification {
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioRecognizeForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = if (mode == RecognizeSourceMode.INTERNAL) {
            "Snowflake 正在内录识曲"
        } else {
            "Snowflake 正在聆听识曲"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(title)
            .setContentText("识别完成或超时后将自动释放录音资源")
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .addAction(0, "取消", stopIntent)
            .build()
    }
}
