package com.patbaumgartner.android.spacedrepeater.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.patbaumgartner.android.spacedrepeater.R
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Accessibility regression test: the review-reminders row must be exposed to
 * TalkBack as one labelled switch, not as an unnamed thumb next to a label.
 */
@RunWith(AndroidJUnit4::class)
class SettingsAccessibilityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun allowNotifications() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        UiDevice.getInstance(instrumentation).executeShellCommand(
            "pm grant ${instrumentation.targetContext.packageName} android.permission.POST_NOTIFICATIONS",
        )
    }

    @Test
    fun reviewRemindersRowIsALabelledToggleableSwitch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        composeRule.onNodeWithContentDescription("Settings").performClick()
        val reminders = composeRule.onNodeWithText(context.getString(R.string.settings_reminders))

        reminders.assertIsDisplayed()
        val config = reminders.fetchSemanticsNode().config
        assertTrue("reminders row must be clickable for TalkBack", config.contains(SemanticsActions.OnClick))
        assertTrue(
            "reminders row must expose a toggle state to TalkBack",
            config.contains(SemanticsProperties.ToggleableState),
        )
    }
}
