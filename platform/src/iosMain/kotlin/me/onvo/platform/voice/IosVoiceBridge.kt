package me.onvo.platform.voice

/** Swift-friendly completion callback for async voice actions (`connect`, `openMicrophone`, `publish`, `unpublish`). */
interface IosVoiceResultCallback {
    fun onSuccess()

    /**
     * Reports a failure using canonical voice issue codes:
     * `microphone_denied`, `microphone_busy`, `microphone_missing`, `microphone_interrupted`,
     * `signal`, `media`, `send_failed`, `ended`, `access`, `offline`, `cancelled`.
     */
    fun onFailure(issueCode: String)
}

/** Swift-friendly void completion callback. */
interface IosVoiceVoidCallback {
    fun onComplete()
}

/** Events pushed from Swift `LiveKitBridge` to Kotlin `IosLiveKitVoiceTransport`. */
interface IosVoiceEventListener {
    fun onReconnecting(connection: Int)

    fun onReconnected(connection: Int)

    fun onDisconnected(
        connection: Int,
        channelDeleted: Boolean,
    )

    fun onRoster(
        connection: Int,
        listeners: List<String>,
        openMics: List<String>,
    )

    fun onSpeaking(
        connection: Int,
        seats: List<String>,
    )

    fun onInterrupted()

    fun onResumed(
        afterMillis: Long,
        asAsked: Boolean,
    )

    fun onMicrophoneLost(issueCode: String)

    fun onOutputChanged(name: String?)

    fun onMeterLevel(level: Double)
}

/**
 * Implemented by `iosApp/iosApp/LiveKitBridge.swift` and registered at app launch via
 * [IosVoiceBridge.registerHost]. Handles `AVAudioSession` lifecycle on all iOS builds and full
 * LiveKit room audio streaming when linked with `LiveKit`.
 */
interface IosVoiceHost {
    fun startAudio()

    fun stopAudio()

    fun connect(
        connection: Int,
        url: String,
        token: String,
        callback: IosVoiceResultCallback,
    )

    fun disconnect(connection: Int)

    fun openMicrophone(
        capture: Int,
        callback: IosVoiceResultCallback,
    )

    fun closeMicrophone(capture: Int)

    fun publish(
        capture: Int,
        connection: Int,
        bitrate: Int,
        callback: IosVoiceResultCallback,
    )

    fun unpublish(
        connection: Int,
        callback: IosVoiceVoidCallback,
    )

    fun setVolumes(volumes: Map<String, Double>)

    fun setMeterEnabled(enabled: Boolean)
}

/** Singleton Kotlin <-> Swift voice transport bridge exported in `ComposeApp.framework`. */
object IosVoiceBridge {
    internal var host: IosVoiceHost? = null
        private set

    private var listener: IosVoiceEventListener? = null

    fun registerHost(host: IosVoiceHost) {
        this.host = host
    }

    fun setListener(listener: IosVoiceEventListener?) {
        this.listener = listener
    }

    fun emitReconnecting(connection: Int) {
        listener?.onReconnecting(connection)
    }

    fun emitReconnected(connection: Int) {
        listener?.onReconnected(connection)
    }

    fun emitDisconnected(
        connection: Int,
        channelDeleted: Boolean,
    ) {
        listener?.onDisconnected(connection, channelDeleted)
    }

    fun emitRoster(
        connection: Int,
        listeners: List<String>,
        openMics: List<String>,
    ) {
        listener?.onRoster(connection, listeners, openMics)
    }

    fun emitSpeaking(
        connection: Int,
        seats: List<String>,
    ) {
        listener?.onSpeaking(connection, seats)
    }

    fun emitInterrupted() {
        listener?.onInterrupted()
    }

    fun emitResumed(
        afterMillis: Long,
        asAsked: Boolean,
    ) {
        listener?.onResumed(afterMillis, asAsked)
    }

    fun emitMicrophoneLost(issueCode: String) {
        listener?.onMicrophoneLost(issueCode)
    }

    fun emitOutputChanged(name: String?) {
        listener?.onOutputChanged(name)
    }

    fun emitMeterLevel(level: Double) {
        listener?.onMeterLevel(level)
    }
}
