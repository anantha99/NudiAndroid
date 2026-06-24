package com.apps.unmute.whisper

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperModelManagerTest {
    @Test
    fun state_reportsMissingModel() {
        val manager = WhisperModelManager(Files.createTempDirectory("unmute-models").toFile())

        assertEquals(WhisperModelState.NotInstalled, manager.state(WhisperModel.SmallEnglish))
    }

    @Test
    fun state_reportsCorruptEmptyModel() {
        val directory = Files.createTempDirectory("unmute-models").toFile()
        val manager = WhisperModelManager(directory)
        manager.ensureModelDirectory()
        manager.modelFile(WhisperModel.SmallEnglish).writeBytes(byteArrayOf())

        assertEquals(WhisperModelState.Corrupt, manager.state(WhisperModel.SmallEnglish))
    }

    @Test
    fun state_reportsInstalledModel() {
        val directory = Files.createTempDirectory("unmute-models").toFile()
        val manager = WhisperModelManager(directory)
        manager.ensureModelDirectory()
        manager.modelFile(WhisperModel.SmallEnglish).writeBytes(byteArrayOf(1, 2, 3))
        manager.verifiedMarkerFile(WhisperModel.SmallEnglish).writeText("${WhisperModel.SmallEnglish.sha1}:3")

        val state = manager.state(WhisperModel.SmallEnglish)

        assertTrue(state is WhisperModelState.Installed)
        assertEquals(3L, (state as WhisperModelState.Installed).sizeBytes)
    }

    @Test
    fun state_rejectsNonEmptyUnverifiedModel() {
        val directory = Files.createTempDirectory("unmute-models").toFile()
        val manager = WhisperModelManager(directory)
        manager.ensureModelDirectory()
        manager.modelFile(WhisperModel.SmallEnglish).writeBytes(byteArrayOf(1, 2, 3))

        assertEquals(WhisperModelState.Corrupt, manager.state(WhisperModel.SmallEnglish))
    }
}
