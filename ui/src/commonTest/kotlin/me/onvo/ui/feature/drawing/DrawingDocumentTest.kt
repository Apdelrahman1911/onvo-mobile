package me.onvo.ui.feature.drawing

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*

@OptIn(ExperimentalEncodingApi::class, ExperimentalCoroutinesApi::class)
class DrawingDocumentTest {
    @Test fun readySendsOnlyTheCurrentHostConfigurationWithoutResettingSharedTools() {
        val fixture = Fixture(ready = false)
        fixture.document.updateHost(fixture.token, DrawingHostConfiguration("ar", "light", canRotate = true, active = true))
        assertTrue(fixture.sent.isEmpty())
        fixture.ready()
        assertEquals(listOf("host"), fixture.sent.map { it.string("action") })
        assertEquals("ar", fixture.sent.single().string("locale"))
        assertEquals("light", fixture.sent.single().string("theme"))
        assertTrue(fixture.sent.single().bool("canRotate"))
        assertTrue(fixture.sent.single().bool("active"))
        assertTrue(fixture.document.interactive)
    }

    @Test fun stateTracksRetainedArtworkWithoutSendingCommandsBackToTheEditor() {
        val fixture = Fixture()
        val commands = fixture.sent.size
        fixture.document.receive("""{"kind":"state","hasContent":true,"canUndo":true,"canRedo":false,"background":"#123456"}""")
        assertTrue(fixture.document.hasContent)
        assertTrue(fixture.document.canUndo)
        assertFalse(fixture.document.canRedo)
        assertEquals("#123456", fixture.document.background)
        assertEquals(commands, fixture.sent.size)
    }

    @Test fun disposingAnOldHostCannotDetachOrControlItsReplacement() {
        val fixture = Fixture()
        var newCloses = 0
        var newRotations = 0
        val replacement = fixture.document.attachHost(DrawingHostCallbacks({ newCloses++ }, { newRotations++ }, {}))
        fixture.document.updateHost(replacement, DrawingHostConfiguration(canRotate = true, active = true))
        fixture.document.detachHost(fixture.token)
        fixture.document.updateHost(fixture.token, DrawingHostConfiguration(active = false))
        fixture.document.receive("""{"kind":"close"}""")
        fixture.document.receive("""{"kind":"rotate"}""")
        assertTrue(fixture.document.hostConfiguration.active)
        assertEquals(1, newCloses)
        assertEquals(1, newRotations)
        assertEquals(0, fixture.closes)
        assertEquals(0, fixture.rotations)
    }

    @Test fun systemBackGoesToSharedPanelsAndSaveLockWhileBusyPreventsNativeCloseOrRotation() {
        val fixture = Fixture()
        fixture.document.updateHost(fixture.token, DrawingHostConfiguration(canRotate = true, active = true))
        fixture.document.receive("""{"kind":"busy","value":true}""")
        assertTrue(fixture.document.exporting)
        assertFalse(fixture.document.interactive)
        assertTrue(fixture.document.requestBack())
        assertEquals("back", fixture.sent.last().string("action"))
        fixture.document.receive("""{"kind":"close"}""")
        fixture.document.receive("""{"kind":"rotate"}""")
        assertEquals(0, fixture.closes)
        assertEquals(0, fixture.rotations)
        fixture.document.receive("""{"kind":"busy","value":false}""")
        fixture.document.receive("""{"kind":"close"}""")
        fixture.document.receive("""{"kind":"rotate"}""")
        assertEquals(1, fixture.closes)
        assertEquals(1, fixture.rotations)
    }

    @Test fun validUseAndDownloadDeliverPngAndWaitForNativeAcknowledgment() {
        val fixture = Fixture()
        fixture.output("use", "use-1")
        val use = fixture.outputs.single()
        assertEquals(DrawingOutput.Use, use.output)
        assertContentEquals(decodeDrawingPng(PNG), use.png)
        assertTrue(fixture.document.exporting)
        fixture.document.completeOutput(use, true)
        assertEquals("hostResult", fixture.sent.last().string("action"))
        assertEquals("use-1", fixture.sent.last().string("requestId"))
        assertTrue(fixture.sent.last().bool("ok"))
        assertFalse(fixture.document.exporting)
        fixture.output("download", "download-2")
        assertEquals(DrawingOutput.Download, fixture.outputs.last().output)
        fixture.document.completeOutput(fixture.outputs.last(), false)
        assertFalse(fixture.sent.last().bool("ok"))
    }

    @Test fun duplicateOutputsNeverAttachOrSaveTwiceAndConcurrentOutputIsRejected() {
        val fixture = Fixture()
        fixture.output("use", "one")
        fixture.output("use", "one")
        fixture.output("download", "two")
        assertEquals(1, fixture.outputs.size)
        assertEquals("two", fixture.sent.last().string("requestId"))
        assertFalse(fixture.sent.last().bool("ok"))
        fixture.document.completeOutput(fixture.outputs.single(), true)
        fixture.output("use", "one")
        assertEquals(1, fixture.outputs.size)
        assertTrue(fixture.sent.last().bool("ok"))
        val count = fixture.sent.size
        fixture.document.completeOutput(fixture.outputs.single(), false)
        assertEquals(count, fixture.sent.size)
    }

    @Test fun invalidAndHiddenOutputsCannotReachNativeAttachmentOrGallery() {
        val fixture = Fixture()
        fixture.output("use", "bad", "iVBORw0KGgoA")
        assertTrue(fixture.outputs.isEmpty())
        assertFalse(fixture.sent.last().bool("ok"))
        fixture.document.detachHost(fixture.token)
        fixture.output("download", "hidden")
        assertTrue(fixture.outputs.isEmpty())
        assertEquals("hidden", fixture.sent.last().string("requestId"))
        assertFalse(fixture.sent.last().bool("ok"))
        fixture.document.receive("""{"kind":"close"}""")
        fixture.document.receive("""{"kind":"busy","value":true}""")
        assertEquals(0, fixture.closes)
        assertFalse(fixture.document.exporting)
        assertFalse(fixture.document.requestBack())
    }

    @Test fun hidingCancelsHostOutputButRetainsNativeViewArtworkAndUndoHistory() {
        val fixture = Fixture()
        val platform = Any()
        fixture.document.platformHandle = platform
        var destroyed = 0
        fixture.document.destroyPlatform = { destroyed++ }
        fixture.output("use", "pending")
        fixture.document.detachHost(fixture.token)
        assertFalse(fixture.document.hostConfiguration.active)
        assertEquals("host", fixture.sent.last().string("action"))
        assertFalse(fixture.sent.last().bool("active"))
        assertFalse(fixture.sent.first { it.string("action") == "hostResult" }.bool("ok"))
        assertSame(platform, fixture.document.platformHandle)
        assertEquals(0, destroyed)
        assertTrue(fixture.document.ready)
        assertTrue(fixture.document.hasContent)
        assertTrue(fixture.document.canUndo)
    }

    @Test fun lateCompletionCannotAcknowledgeTheNewHostsRequest() {
        val fixture = Fixture()
        fixture.output("download", "old")
        val old = fixture.outputs.single()
        fixture.document.detachHost(fixture.token)
        val next = fixture.document.attachHost(DrawingHostCallbacks({}, {}, { fixture.outputs.add(it) }))
        fixture.document.updateHost(next, DrawingHostConfiguration(active = true))
        fixture.output("download", "new")
        val count = fixture.sent.size
        fixture.document.completeOutput(old, true)
        assertEquals(count, fixture.sent.size)
        assertTrue(fixture.document.exporting)
        assertFalse(fixture.document.isCurrentOutput(old))
        assertTrue(fixture.document.isCurrentOutput(fixture.outputs.last()))
    }

    @Test fun rendererFailureFailsPendingOutputAndRetryRecreatesOnlyTheFailedPlatform() {
        val fixture = Fixture()
        var destroyed = 0
        fixture.document.platformHandle = Any()
        fixture.document.destroyPlatform = { destroyed++ }
        fixture.output("download", "pending")
        fixture.document.fail()
        assertTrue(fixture.document.failed)
        assertFalse(fixture.document.ready)
        assertFalse(fixture.document.exporting)
        assertFalse(fixture.sent.last().bool("ok"))
        assertFalse(fixture.document.requestBack())
        fixture.document.retry()
        assertEquals(1, destroyed)
        assertEquals(1, fixture.document.platformGeneration)
        assertNull(fixture.document.platformHandle)
        assertNull(fixture.document.send)
        assertFalse(fixture.document.failed)
        assertFalse(fixture.document.hasContent)
        fixture.document.retry()
        assertEquals(1, destroyed)
    }

    @Test fun malformedBridgeMessagesCannotUnlockOrReplaceNativeState() {
        val fixture = Fixture(ready = false)
        listOf("not-json", "[]", "null", """{"kind":{},"canUndo":true}""", """{"kind":"ready","canUndo":[],"canRedo":false,"hasContent":true}""").forEach(fixture.document::receive)
        assertFalse(fixture.document.ready)
        assertFalse(fixture.document.hasContent)
        fixture.ready()
        fixture.document.receive("""{"kind":"state","canUndo":true,"canRedo":false,"hasContent":true,"background":"javascript:alert(1)"}""")
        assertEquals("#ffffff", fixture.document.background)
        fixture.output("use", "invalid\nid")
        assertTrue(fixture.outputs.isEmpty())
    }

    @Test fun disposeDestroysOnlyOwnedNativeCanvasAndDropsCommandChannel() {
        val fixture = Fixture()
        var destroyed = 0
        fixture.document.platformHandle = Any()
        fixture.document.destroyPlatform = { destroyed++ }
        fixture.document.dispose(); fixture.document.dispose()
        assertEquals(1, destroyed)
        assertNull(fixture.document.platformHandle)
        assertNull(fixture.document.send)
        assertFalse(fixture.document.ready)
        val count = fixture.sent.size
        fixture.ready()
        fixture.output("use", "disposed")
        assertFalse(fixture.document.ready)
        assertEquals(count, fixture.sent.size)
        assertTrue(fixture.outputs.isEmpty())
    }

    @Test fun pngValidationRejectsTruncationOversizedDimensionsAndTrailingPayloads() {
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng("aGVsbG8=") }
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng("A".repeat(4 * 1024 * 1024 + 1)) }
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng("iVBORw0KGgoA") }
        val png = decodeDrawingPng(PNG)
        assertEquals(137.toByte(), png[0])
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng(Base64.Default.encode(png.dropLast(1).toByteArray())) }
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng(Base64.Default.encode(png + byteArrayOf(1))) }
        val excessiveWidth = png.copyOf().apply { this[16] = 0x7f; this[17] = 0x7f }
        assertFailsWith<IllegalArgumentException> { decodeDrawingPng(Base64.Default.encode(excessiveWidth)) }
    }

    @Test fun externalExportRetainsRequestCorrelationAndReturnsValidatedPng() = runTest {
        val fixture = Fixture()
        val export = async(start = CoroutineStart.UNDISPATCHED) { fixture.document.exportPng() }
        val requestId = fixture.sent.last().string("requestId")
        assertEquals("export", fixture.sent.last().string("action"))
        assertTrue(fixture.document.exporting)
        fixture.output("export", "stale")
        assertFalse(export.isCompleted)
        fixture.output("export", requestId)
        assertContentEquals(decodeDrawingPng(PNG), export.await())
        assertFalse(fixture.document.exporting)
    }

    @Test fun cancellingExternalExportReleasesLockAndIgnoresLateResults() = runTest {
        val fixture = Fixture()
        val export = async(start = CoroutineStart.UNDISPATCHED) { fixture.document.exportPng() }
        val requestId = fixture.sent.last().string("requestId")
        export.cancel()
        assertEquals("cancelExport", fixture.sent.last().string("action"))
        assertEquals(requestId, fixture.sent.last().string("requestId"))
        assertFalse(fixture.document.exporting)
        fixture.output("export", requestId)
        val next = async(start = CoroutineStart.UNDISPATCHED) { fixture.document.exportPng() }
        val newId = fixture.sent.last().string("requestId")
        assertNotEquals(requestId, newId)
        fixture.output("export", requestId)
        assertFalse(next.isCompleted)
        fixture.output("export", newId)
        assertContentEquals(decodeDrawingPng(PNG), next.await())
    }

    @Test fun backgroundingImmediatelyCancelsExternalExportRatherThanWaitingForItsTimeout() = runTest {
        val fixture = Fixture()
        val export = async(start = CoroutineStart.UNDISPATCHED) { fixture.document.exportPng() }
        fixture.document.updateHost(fixture.token, DrawingHostConfiguration(active = false))
        runCurrent()
        assertTrue(export.isCancelled)
        assertFalse(fixture.document.exporting)
        assertTrue(fixture.sent.any { it.string("action") == "cancelExport" })
        assertFalse(fixture.document.interactive)
    }

    @Test fun externalExportTimeoutAndRendererFailureBothReleaseTheSaveLock() = runTest {
        val fixture = Fixture()
        val timed = async(start = CoroutineStart.UNDISPATCHED) { runCatching { fixture.document.exportPng() } }
        advanceTimeBy(15_001); runCurrent()
        assertTrue(timed.await().isFailure)
        assertFalse(fixture.document.exporting)
        assertEquals("cancelExport", fixture.sent.last().string("action"))
        val failed = async(start = CoroutineStart.UNDISPATCHED) { runCatching { fixture.document.exportPng() } }
        fixture.document.fail()
        assertTrue(failed.await().isFailure)
        assertFalse(fixture.document.exporting)
    }

    @Test fun nativeOutputDeadlineReleasesBusyEvenWhenGalleryIoIgnoresCancellation() = runTest {
        val fixture = Fixture()
        var errors = 0
        var successes = 0
        fixture.output("download", "slow")
        val old = fixture.outputs.single()
        val work = launchDrawingOutput(this, fixture.document, old,
            operation = { withContext(NonCancellable) { delay(60_000) } },
            onSuccess = { successes++ }, onError = { errors++ })
        runCurrent()
        advanceTimeBy(14_001); runCurrent()
        assertTrue(work.isCancelled)
        assertFalse(fixture.document.exporting)
        assertEquals("slow", fixture.sent.last().string("requestId"))
        assertFalse(fixture.sent.last().bool("ok"))
        assertEquals(1, errors)
        fixture.output("use", "next")
        val count = fixture.sent.size
        advanceTimeBy(60_000); runCurrent()
        assertEquals(count, fixture.sent.size)
        assertEquals(0, successes)
        assertEquals(1, errors)
        assertTrue(fixture.document.isCurrentOutput(fixture.outputs.last()))
        fixture.document.completeOutput(fixture.outputs.last(), true)
    }

    @Test fun successfulNativeOutputCancelsItsDeadlineAndAcknowledgesOnlyOnce() = runTest {
        val fixture = Fixture()
        var errors = 0
        var successes = 0
        fixture.output("download", "quick")
        launchDrawingOutput(this, fixture.document, fixture.outputs.single(),
            operation = { delay(500) }, onSuccess = { successes++ }, onError = { errors++ })
        advanceTimeBy(501); runCurrent()
        assertTrue(fixture.sent.last().bool("ok"))
        assertEquals(1, successes)
        val count = fixture.sent.size
        advanceTimeBy(20_000); runCurrent()
        assertEquals(count, fixture.sent.size)
        assertEquals(0, errors)
    }

    @Test fun cancellingNativeOutputFailsItsRequestWithoutAStaleSuccessOrErrorToast() = runTest {
        val fixture = Fixture()
        var feedback = 0
        fixture.output("download", "cancel")
        val work = launchDrawingOutput(this, fixture.document, fixture.outputs.single(),
            operation = { delay(60_000) }, onSuccess = { feedback++ }, onError = { feedback++ })
        runCurrent()
        work.cancel(); runCurrent()
        assertFalse(fixture.document.exporting)
        assertFalse(fixture.sent.last().bool("ok"))
        val count = fixture.sent.size
        advanceTimeBy(20_000); runCurrent()
        assertEquals(count, fixture.sent.size)
        assertEquals(0, feedback)
    }

    private class Fixture(ready: Boolean = true) {
        val document = DrawingDocument()
        val sent = mutableListOf<JsonObject>()
        val outputs = mutableListOf<DrawingOutputRequest>()
        var closes = 0
        var rotations = 0
        val token = document.attachHost(DrawingHostCallbacks({ closes++ }, { rotations++ }, { outputs.add(it) }))
        init {
            document.send = { sent.add(Json.parseToJsonElement(it).jsonObject) }
            document.updateHost(token, DrawingHostConfiguration(active = true))
            if (ready) ready()
        }
        fun ready() = document.receive("""{"kind":"ready","hasContent":true,"canUndo":true,"canRedo":false,"background":"#ffffff"}""")
        fun output(kind: String, id: String, png: String = PNG) = document.receive(buildJsonObject {
            put("kind", kind); put("requestId", id); put("data", png)
        }.toString())
    }

    companion object {
        private const val PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="
        private fun JsonObject.string(key: String) = this[key]?.jsonPrimitive?.content.orEmpty()
        private fun JsonObject.bool(key: String) = this[key]?.jsonPrimitive?.booleanOrNull ?: false
    }
}
