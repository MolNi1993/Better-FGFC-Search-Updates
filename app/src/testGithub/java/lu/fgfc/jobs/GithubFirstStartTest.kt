package lu.fgfc.jobs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import lu.fgfc.jobs.i18n.LanguageStore
import lu.fgfc.jobs.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** GitHub edition: first start in English with the language screen, then the chosen language. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GithubFirstStartTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstStartAsksForLanguageInEnglish() {
        assertTrue(LanguageStore.needsFirstStartChoice(compose.activity))
        compose.onNodeWithText("Choose your language").assertIsDisplayed()
        compose.onNodeWithText("Deutsch").assertIsDisplayed()
        compose.onNodeWithText("العربية").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("English").performClick()
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("en", LanguageStore.current(compose.activity))
        assertTrue(!LanguageStore.needsFirstStartChoice(compose.activity))
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Check now", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("FGFC").assertIsDisplayed()
    }
}
