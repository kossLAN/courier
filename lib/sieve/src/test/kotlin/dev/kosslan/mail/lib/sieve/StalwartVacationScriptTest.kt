package dev.kosslan.mail.lib.sieve

import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StalwartVacationScriptTest {
    @Test
    fun `Stalwart v0_16_7 metadata-less vacation script stays editable`() {
        val script =
            checkNotNull(
                javaClass.classLoader?.getResourceAsStream(
                    "fixtures/stalwart-vacation-only.sieve",
                ),
            ).readBytes().toString(StandardCharsets.UTF_8)

        val result = parseScript(script)

        assertFalse(result.isOpaque)
        assertTrue(result.rules.isEmpty())
        assertEquals(
            VacationSieveConfig(
                isEnabled = true,
                subject = "Out of office",
                textBody = "I am away until Monday.",
            ),
            result.vacation,
        )
    }
}
