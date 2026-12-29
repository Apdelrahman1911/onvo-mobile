package me.onvo.feature.player.voice

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.onvo.platform.voice.IosVoiceBridge
import me.onvo.platform.voice.IosVoiceEventListener
import me.onvo.platform.voice.IosVoiceResultCallback
import me.onvo.platform.voice.IosVoiceVoidCallback
import me.onvo.play.voice.VoiceException
import me.onvo.play.voice.VoiceIssue
import me.onvo.play.voice.VoiceTransport
import me.onvo.play.voice.VoiceTransportEvent

/**
 * iOS [VoiceTransport] backed by `iosApp/iosApp/LiveKitBridge.swift` through [IosVoiceBridge].
 * Replaces `UnavailableVoiceTransport()` on iOS so room voice, audio session routing, interruptions,
 * microphone permission/metering, and LiveKit room audio work identically to Android & native iOS.
 */
internal class IosLiveKitVoiceTransport : VoiceTransport {
    override var onEvent: ((VoiceTransportEvent) -> Unit)? = null

    private var meterReport: ((Double) -> Unit)? = null

    private val listener =
        object : IosVoiceEventListener {
            override fun onReconnecting(connection: Int) {
                onEvent?.invoke(VoiceTransportEvent.Reconnecting(connection))
            }

            override fun onReconnected(connection: Int) {
                onEvent?.invoke(VoiceTransportEvent.Reconnected(connection))
            }

            override fun onDisconnected(
                connection: Int,
                channelDeleted: Boolean,
            ) {
                onEvent?.invoke(VoiceTransportEvent.Disconnected(connection, channelDeleted))
            }

            override fun onRoster(
                connection: Int,
                listeners: List<String>,
                openMics: List<String>,
            ) {
                onEvent?.invoke(VoiceTransportEvent.Roster(connection, listeners.toSet(), openMics.toSet()))
            }

            override fun onSpeaking(
                connection: Int,
                seats: List<String>,
            ) {
                onEvent?.invoke(VoiceTransportEvent.Speaking(connection, seats.toSet()))
            }

            override fun onInterrupted() {
                onEvent?.invoke(VoiceTransportEvent.Interrupted)
            }

            override fun onResumed(
                afterMillis: Long,
                asAsked: Boolean,
            ) {
                onEvent?.invoke(VoiceTransportEvent.Resumed(afterMillis.milliseconds, asAsked))
            }

            override fun onMicrophoneLost(issueCode: String) {
                onEvent?.invoke(VoiceTransportEvent.MicrophoneLost(parseIssue(issueCode)))
            }

            override fun onOutputChanged(name: String?) {
                onEvent?.invoke(VoiceTransportEvent.Output(name))
            }

            override fun onMeterLevel(level: Double) {
                meterReport?.invoke(level.coerceIn(0.0, 1.0))
            }
        }

    override fun startAudio() {
        IosVoiceBridge.setListener(listener)
        IosVoiceBridge.host?.startAudio()
    }

    override fun stopAudio() {
        IosVoiceBridge.host?.stopAudio()
        IosVoiceBridge.setListener(null)
    }

    override suspend fun connect(
        connection: Int,
        url: String,
        token: String,
    ) {
        val host = IosVoiceBridge.host ?: throw VoiceException(VoiceIssue.Media)
        awaitResult { callback -> host.connect(connection, url, token, callback) }
    }

    override fun disconnect(connection: Int) {
        IosVoiceBridge.host?.disconnect(connection)
    }

    override suspend fun openMicrophone(capture: Int) {
        val host = IosVoiceBridge.host ?: throw VoiceException(VoiceIssue.MicrophoneMissing)
        awaitResult { callback -> host.openMicrophone(capture, callback) }
    }

    override fun closeMicrophone(capture: Int) {
        IosVoiceBridge.host?.closeMicrophone(capture)
    }

    override suspend fun publish(
        capture: Int,
        connection: Int,
        bitrate: Int,
    ) {
        val host = IosVoiceBridge.host ?: throw VoiceException(VoiceIssue.SendFailed)
        awaitResult { callback -> host.publish(capture, connection, bitrate, callback) }
    }

    override suspend fun unpublish(connection: Int) {
        val host = IosVoiceBridge.host ?: return
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                host.unpublish(
                    connection = connection,
                    callback =
                        object : IosVoiceVoidCallback {
                            override fun onComplete() {
                                if (cont.isActive) cont.resume(Unit)
                            }
                        },
                )
            }
        }
    }

    override fun setVolumes(volumes: Map<String, Double>) {
        IosVoiceBridge.host?.setVolumes(volumes)
    }

    override fun setMeter(report: ((Double) -> Unit)?) {
        meterReport = report
        IosVoiceBridge.host?.setMeterEnabled(report != null)
    }

    private suspend fun awaitResult(call: (IosVoiceResultCallback) -> Unit) {
        suspendCancellableCoroutine { cont ->
            call(
                object : IosVoiceResultCallback {
                    override fun onSuccess() {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onFailure(issueCode: String) {
                        if (!cont.isActive) return
                        if (issueCode == "cancelled") {
                            cont.resumeWithException(CancellationException("Voice action cancelled"))
                        } else {
                            cont.resumeWithException(VoiceException(parseIssue(issueCode)))
                        }
                    }
                },
            )
        }
    }

    private companion object {
        fun parseIssue(code: String): VoiceIssue = when (code.lowercase()) {
            "microphone_denied" -> VoiceIssue.MicrophoneDenied
            "microphone_busy" -> VoiceIssue.MicrophoneBusy
            "microphone_missing" -> VoiceIssue.MicrophoneMissing
            "microphone_interrupted" -> VoiceIssue.MicrophoneInterrupted
            "microphone_failed" -> VoiceIssue.MicrophoneFailed
            "signal" -> VoiceIssue.Signal
            "send_failed" -> VoiceIssue.SendFailed
            "ended" -> VoiceIssue.Ended
            "access" -> VoiceIssue.Access
            "offline" -> VoiceIssue.Offline
            else -> VoiceIssue.Media
        }
    }
}
