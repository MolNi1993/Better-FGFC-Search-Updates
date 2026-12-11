package lu.fgfc.jobs

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import lu.fgfc.jobs.debug.DebugPolicy
import lu.fgfc.jobs.i18n.Languages
import lu.fgfc.jobs.i18n.LocaleHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class LocalizationAndDebugPolicyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** All 11 languages have their own texts, format correctly, and Arabic / Urdu run right-to-left. */
    @Test
    fun elevenLanguagesWithOwnTextsAndRtl() {
        assertEquals(11, Languages.ALL.size)
        val home = Languages.ALL.associate { it.tag to LocaleHelper.wrap(context, it.tag).getString(R.string.nav_home) }
        assertEquals("Start", home["de"])
        assertEquals("Home", home["en"])
        assertEquals(11, home.values.toSet().size)
        Languages.ALL.forEach { lang ->
            val c = LocaleHelper.wrap(context, lang.tag)
            val text = c.getString(R.string.result_counts, 1, 2, 3, 4)
            assertTrue("${lang.tag}: $text", text.isNotBlank())
            val rtl = c.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            assertEquals(lang.tag, lang.tag == "ar" || lang.tag == "ur", rtl)
        }
    }

    /** 24 h after installation, then only the chosen minutes after each start, manual and permanent mode. */
    @Test
    fun debugProtocolWindows() {
        val t0 = System.currentTimeMillis()
        DebugPolicy.init(context, t0)
        DebugPolicy.setManual(context, false)
        DebugPolicy.setStartMinutes(context, DebugPolicy.DEFAULT_START_MINUTES)
        assertEquals(DebugPolicy.Reason.FIRST_DAY, DebugPolicy.reason(t0 + 60_000))
        assertEquals(DebugPolicy.Reason.NONE, DebugPolicy.reason(t0 + 25L * 3600_000))

        // Restart two days later: only the first minute is logged.
        val restart = t0 + 48L * 3600_000
        DebugPolicy.init(context, restart)
        assertEquals(DebugPolicy.Reason.AFTER_START, DebugPolicy.reason(restart + 30_000))
        assertEquals(DebugPolicy.Reason.NONE, DebugPolicy.reason(restart + 61_000))

        DebugPolicy.setStartMinutes(context, 30)
        assertEquals(DebugPolicy.Reason.AFTER_START, DebugPolicy.reason(restart + 29L * 60_000))
        assertEquals(DebugPolicy.Reason.NONE, DebugPolicy.reason(restart + 31L * 60_000))

        DebugPolicy.setManual(context, true)
        assertEquals(DebugPolicy.Reason.MANUAL, DebugPolicy.reason(restart + 10L * 3600_000))
        DebugPolicy.setManual(context, false)

        DebugPolicy.setStartMinutes(context, DebugPolicy.FOREVER)
        assertEquals(DebugPolicy.Reason.PERMANENT, DebugPolicy.reason(restart + 100L * 3600_000))

        DebugPolicy.resetToDefaults(context)
        assertEquals(DebugPolicy.DEFAULT_START_MINUTES, DebugPolicy.startMinutes)
    }
}
