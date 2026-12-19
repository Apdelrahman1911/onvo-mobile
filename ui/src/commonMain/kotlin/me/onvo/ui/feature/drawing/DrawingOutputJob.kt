package me.onvo.ui.feature.drawing

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Acknowledge before the shared editor's 15s deadline, even if platform IO ignores cancellation. */
internal fun launchDrawingOutput(
    scope: CoroutineScope,
    document: DrawingDocument,
    request: DrawingOutputRequest,
    operation: suspend () -> Unit,
    onSuccess: () -> Unit = {},
    onError: () -> Unit = {},
): Job {
    val work = scope.launch(start = CoroutineStart.LAZY) {
        var success = false
        var failed = false
        try {
            if (!document.isCurrentOutput(request)) return@launch
            operation()
            success = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally {
            val current = document.isCurrentOutput(request)
            document.completeOutput(request, success)
            if (current) {
                if (success) onSuccess()
                else if (failed) onError()
            }
        }
    }
    val deadline = scope.launch {
        delay(14_000)
        if (document.isCurrentOutput(request)) {
            document.completeOutput(request, false)
            work.cancel()
            onError()
        }
    }
    work.invokeOnCompletion { deadline.cancel() }
    work.start()
    return work
}
