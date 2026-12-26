package com.danielealbano.androidremotecontrolmcp.services.localmodel

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AxiomStarterModelTest {
    @Test
    fun `the starter model has a verified file size and direct public download`() {
        val model = LocalModelCatalog.QWEN_05B_STARTER

        assertEquals(397_813_696L, model.downloadBytes)
        assertEquals("3f8dca9ac6fd0a8c8300e1ff1141866ff2d0bc1388e3b74d9db08043b42ab758", model.weights.sha256)
        assertEquals(
            "https://huggingface.co/Dexter4471/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/Qwen2.5-0.5B-Instruct-Q4_K_M.gguf",
            model.weights.url,
        )
        assertEquals(2048, model.contextSize)
        assertEquals("HUGGING_FACE", model.hub)
        assertTrue(model.ramBytes >= model.weights.bytes)
        assertTrue(model.ramBytes <= 1_342_177_280L)
        assertTrue(model.summary.contains("may exceed its capability"))
    }
}
