package app.shopping

import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** End-to-end flows against the mock backends (no network, no account). */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class MockFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun reset() {
        // Clear through the cached instance first: on API 26 deleteSharedPreferences
        // removes the file but the process keeps serving the old values.
        ctx.getSharedPreferences("shopping_secure", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        ctx.deleteSharedPreferences("shopping_secure")
        ctx.noBackupFilesDir.resolve("keep_state.json").delete()
    }

    @After fun close() {
        scenario?.close()
    }

    private fun launch() {
        val intent = Intent(ctx, MainActivity::class.java)
            .putExtra("mock_fail_rate", 0f)
            .putExtra("mock_offline", false)
            .putExtra("mock_reset", true)
        scenario = ActivityScenario.launch(intent)
    }

    /** Delivers mock test controls to the running activity (singleTop -> onNewIntent). */
    private fun sendControls(offline: Boolean) {
        ctx.startActivity(
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("mock_offline", offline)
                .putExtra("mock_fail_rate", 0f),
        )
    }

    private fun waitTag(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), 20_000)
    private fun waitText(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 20_000)

    private fun signInToKeepGroceries() {
        waitTag("choose_keep")
        compose.onNodeWithTag("choose_keep").performClick()
        waitTag("email")
        compose.onNodeWithTag("email").performTextInput("tester@example.com")
        compose.onNodeWithTag("use_password").performClick()
        compose.onNodeWithTag("password").performTextInput("app-password")
        compose.onNodeWithTag("password_sign_in").performClick()
        waitText("Groceries")
        compose.onNodeWithText("Groceries").performClick()
        waitTag("list_title")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Mark Milk as done"), 20_000)
    }

    @Test fun keepAddCompleteUntick() {
        launch()
        signInToKeepGroceries()

        compose.onNodeWithTag("add_field").performTextInput("Test item")
        compose.onNodeWithTag("add_field").performImeAction()
        waitText("Test item")

        compose.onNode(hasContentDescription("Mark Milk as done")).performClick()
        compose.waitUntilDoesNotExist(hasContentDescription("Mark Milk as done"), 10_000)

        compose.onNodeWithTag("open_completed").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Mark Milk as not done"), 10_000)

        compose.onNode(hasContentDescription("Mark Milk as not done")).performClick()
        compose.waitUntilDoesNotExist(hasContentDescription("Mark Milk as not done"), 10_000)

        compose.onNodeWithTag("back").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Mark Milk as done"), 10_000)
    }

    @Test fun backClosesSettingsAndCompletedBeforeExit() {
        launch()
        signInToKeepGroceries()

        compose.onNodeWithTag("open_settings").performClick()
        waitTag("settings")
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("settings"), 5_000)
        waitTag("list_title")

        compose.onNodeWithTag("open_completed").performClick()
        waitTag("completed_items")
        Espresso.pressBack()
        compose.waitUntilDoesNotExist(hasTestTag("completed_items"), 5_000)
        waitTag("list_title")

        var finishing = true
        scenario!!.onActivity { finishing = it.isFinishing }
        assertFalse(finishing)
    }

    @Test fun themePresetRecoloursAndPersists() {
        launch()
        signInToKeepGroceries()
        compose.onNodeWithTag("open_settings").performClick()
        waitTag("preset_white_black")
        compose.onNodeWithTag("preset_white_black").performClick()
        compose.waitForIdle()
        scenario!!.close()

        // Relaunch without reset: theme and list must persist.
        scenario = ActivityScenario.launch(Intent(ctx, MainActivity::class.java))
        waitTag("list_title")
        compose.onNodeWithTag("open_settings").performClick()
        waitTag("preset_white_black")
        compose.onNode(hasTestTag("preset_white_black").and(androidx.compose.ui.test.isSelected())).assertExists()
    }

    @Test fun todoistBadTokenThenListFlow() {
        launch()
        waitTag("choose_todoist")
        compose.onNodeWithTag("choose_todoist").performClick()
        waitTag("todoist_token")
        compose.onNodeWithTag("todoist_token").performTextInput("bad")
        compose.onNodeWithTag("todoist_connect").performClick()
        waitText("Todoist token rejected")

        compose.onNodeWithTag("todoist_token").performTextInput("-but-now-good")
        compose.onNodeWithTag("todoist_connect").performClick()
        waitText("Weekly shop")
        compose.onNodeWithText("Weekly shop").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Mark Oat milk as done"), 20_000)

        compose.onNodeWithTag("add_field").performTextInput("Butter")
        compose.onNodeWithTag("add_field").performImeAction()
        waitText("Butter")
        compose.onNode(hasContentDescription("Mark Oat milk as done")).performClick()
        compose.waitUntilDoesNotExist(hasContentDescription("Mark Oat milk as done"), 10_000)
    }

    @Test fun offlineIndicatorShowsAndChangesAreKept() {
        launch()
        signInToKeepGroceries()
        sendControls(offline = true)
        waitTag("offline")
        compose.onNodeWithTag("add_field").performTextInput("Offline item")
        compose.onNodeWithTag("add_field").performImeAction()
        waitText("Offline item")
        sendControls(offline = false)
        compose.waitUntilDoesNotExist(hasTestTag("offline"), 15_000)
        waitText("Offline item")
    }
}
