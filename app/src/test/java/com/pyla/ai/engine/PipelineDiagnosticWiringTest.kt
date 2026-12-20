package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Source-wiring checks only. Native callback timings are not physical game-effect proof. */
class PipelineDiagnosticWiringTest {
    @Test fun stageCpuAndWallBoundariesStayAligned() {
        val s = source("engine/StateFinder").substringAfter("private fun classifyScreen(")
        for (stage in listOf("results", "video", "chaos", "drops", "menus")) {
            assertTrue(s.contains("val ${stage}At = System.nanoTime()\n        val ${stage}Cpu = android.os.Debug.threadCpuTimeNanos()"))
        }
        assertTrue(s.contains("listOf(cpu, resultsCpu, videoCpu, chaosCpu, dropsCpu, menusCpu, endCpu)"))
        assertTrue(s.contains("stages_cpu_ms="))
    }

    @Test fun controllerCannotBeClassifiedAsGame() {
        val engine = source("engine/BotEngine")
        assertTrue(engine.contains("val gameInFront = fg == gamePackage"))
        assertTrue(engine.substringAfter("private fun mainLoop()").contains("if (fg != gamePackage)"))
        assertTrue(engine.substringAfter("private fun gameplayInputAllowed").substringBefore("private fun observeState").contains("foregroundPackage() == gamePackage"))
        assertFalse(engine.contains("val gameInFront = fg == null"))
    }

    @Test fun recoveryRemainsIndependentWhileCalibrationRequiresSeparateTicks() {
        val state = source("engine/BotEngine")
        assertFalse(state.contains("frameExchange.await("))
        assertTrue(state.contains("capture.copyLatestFrame(idleBuffer)"))
        assertTrue(state.contains("lobbyAutomator.checkForIdle(idleMat, idleGuard)"))
        val play = source("engine/Play")
        assertFalse(play.contains("confirmAttackControl("))
        val learning = play.substringAfter("val diagnosticControlStarted").substringBefore("private fun maybeReportObservedState")
        assertFalse(learning.contains("getLatestFrame()"))
        assertFalse(learning.contains("windowController.screenshot()"))
        assertEquals(1, learning.split("SavedAttackButtonCalibration.observeTemplate(").size - 1)
        assertTrue(learning.contains("calibrationLease, attackPoint, capturedAtMs, monotonicNowMs()"))
    }

    @Test fun changingEntityTiersNeverReconfiguresProcessWideOpenCvDuringClassification() {
        val app = source("PylaApp")
        assertFalse(source("engine/Detect").contains("Core.setNumThreads("))
        assertTrue(app.indexOf("Core.setNumThreads(1)") > app.indexOf("OpenCVLoader.initLocal()"))
        assertFalse(source("engine/BotEngine").contains("Process.THREAD_PRIORITY_BACKGROUND"))
    }

    @Test fun unsavedCalibrationCannotBlockMovementOrAuthorizeThisTick() {
        val s = source("engine/Play").substringAfter("fun main(").substringBefore("private fun maybeReportObservedState")
        val apply = s.indexOf("applyPlaystyleOutcome(")
        assertTrue(apply > 0)
        assertTrue(s.indexOf("locateAttackButton(frame)") > apply)
        assertEquals(1, s.split("locateAttackButton(").size - 1)
        assertTrue(s.substringBefore("applyPlaystyleOutcome(").contains("attackButtonEvidence.observe(savedAttackPoint,"))
        assertTrue(s.substringAfter("applyPlaystyleOutcome(").contains("SavedAttackButtonCalibration.current(calibrationLease)"))
    }

    private fun source(name: String): String = sequenceOf(
        File("src/main/java/com/pyla/ai/$name.kt"), File("app/src/main/java/com/pyla/ai/$name.kt")
    ).first { it.isFile }.readText()

    @Test fun originalCaptureTimestampFlowsToThreeObservationBoundaries() {
        val s = source("engine/Play")
        for (stage in listOf("START", "DECISION", "DISPATCH"))
            assertTrue(s.contains("PipelineTimingTelemetry.age(Stage.FRAME_AGE_$stage, capturedAtMs)"))
        assertTrue(s.contains("classificationCapturedAtMs = capturedAtMs"))
        assertTrue(s.contains("gameplayEvidence.observe(statePermitted, playerBoxes, boxValid, capturedAtMs, nowMs)"))
        assertFalse(s.contains("capturedAtMs = PipelineTimingTelemetry"))
    }

    @Test fun strategyAndControlTimingUsesFinallyWithoutReplacingOutcomes() {
        val s = source("engine/Play")
        assertTrue(s.contains("val outcome = try { runPlaystyle(brawler, data, frame) } finally"))
        assertTrue(s.contains("elapsed(Stage.PLAYSTYLE, diagnosticScriptStarted)"))
        assertTrue(s.contains("elapsed(Stage.CONTROL_RECOGNITION, diagnosticControlStarted)"))
        assertTrue(s.contains("elapsed(Stage.LOOP_TOTAL, diagnosticLoopStarted)"))
        assertTrue(s.contains("applyPlaystyleOutcome(outcome, frameGeneration, issuingThread)"))
    }

    @Test fun movementObservationDoesNotReplaceOriginalGuardOrQueue() {
        val s = source("engine/WindowController")
        val body = s.substringAfter("fun moveGuarded(").substringBefore("fun releaseMovement()")
        assertEquals(1, Regex("guard\\(\\)").findAll(body).count())
        assertTrue(body.contains("PipelineTimingTelemetry.movementRequest()"))
        assertTrue(body.contains("input.joystickMoveGuarded(sx, sy, guard)"))
        assertTrue(s.contains("PipelineTimingTelemetry.interruption(\"RELEASE_REQUEST\")"))
    }

    @Test fun nativeTimingWrapsActualDispatchAndBothOriginalCallbacks() {
        val s = source("input/InputService")
        assertEquals(2, Regex("elapsed\\(Stage.INPUT_CALLBACK, diagnosticNativeStarted\\)").findAll(s).count())
        assertTrue(s.contains("dispatchGesture(gesture, object : GestureResultCallback()"))
        assertTrue(s.contains("elapsed(Stage.INPUT_SUBMISSION, diagnosticNativeStarted)"))
        for (reason in listOf("ANDROID_CANCELLED", "ANDROID_REJECTED", "ANDROID_DISPATCH_EXCEPTION"))
            assertTrue(s.contains("interruption(\"$reason\")"))
    }

    @Test fun stopAndPauseSummariesFollowRevocationAndRelease() {
        val s = source("engine/BotEngine")
        val stop = s.substringAfter("fun stop() {").substringBefore("private fun markMainWorkerSettled")
        assertTrue(stop.indexOf("sessionAuthority.close()") < stop.indexOf("PipelineTimingTelemetry.flush()"))
        assertTrue(stop.indexOf("windowController.releaseMovement()") < stop.indexOf("PipelineTimingTelemetry.flush()"))
        assertTrue(stop.contains("if (owner && firstStop) {\n            PipelineTimingTelemetry.interruption(\"STOP\")"))
        val pause = s.substringAfter("fun setPaused(p: Boolean)").substringBefore("fun isPaused()")
        assertTrue(pause.indexOf("sessionAuthority.invalidate()") < pause.indexOf("PipelineTimingTelemetry.flush()"))
        assertTrue(pause.indexOf("windowController.releaseMovement()") < pause.indexOf("PipelineTimingTelemetry.flush()"))
    }
}