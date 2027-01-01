package io.github.aedev.flow.ui.screens.onboarding

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.R
import io.github.aedev.flow.data.backup.BackupCoordinator
import io.github.aedev.flow.data.backup.BackupOperation
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.local.playerPreferencesDataStore
import io.github.aedev.flow.data.profile.ProfileRepository
import io.github.aedev.flow.data.profile.RunningProfile
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class FathomOnboardingScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = PlayerPreferences(context)
    private val backup = mockk<BackupCoordinator>(relaxed = true) { every { operation } returns MutableStateFlow(BackupOperation.Idle) }
    private val profiles = mockk<ProfileRepository>(relaxed = true) { every { running() } returns RunningProfile("d", isDefault = true) }
    private val viewModel by lazy {
        OnboardingViewModel(
            SavedStateHandle(),
            mockk(relaxed = true),
            backup,
            mockk(relaxed = true),
            mockk(relaxed = true),
            preferences,
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            profiles,
        )
    }

    @Before
    fun setUp() = runBlocking<Unit> { context.playerPreferencesDataStore.edit { it.clear() } }

    private fun shown(id: Int) = rule.onAllNodesWithText(context.getString(id)).fetchSemanticsNodes().isNotEmpty()

    private fun openQuestion() {
        rule.setContent { MaterialTheme { FathomOnboardingScreen({}, viewModel) } }
        assertThat(shown(R.string.onboarding_services_title)).isFalse()
        rule.runOnIdle { viewModel.next() }
        rule.waitUntil(WAIT_MS) { shown(R.string.onboarding_services_title) }
    }

    private fun answer() {
        rule.onNodeWithText(context.getString(R.string.onboarding_btn_continue)).performClick()
        rule.waitUntil(WAIT_MS) { !shown(R.string.onboarding_services_title) }
    }

    private fun home() = runBlocking { preferences.homeContentSourceFilter.first() }

    @Test
    fun `the question names where Settings holds the switch`() {
        openQuestion()
        val path = "${context.getString(R.string.settings)} › ${context.getString(R.string.settings_group_watching)}"
        assertThat(rule.onAllNodesWithText(path, substring = true).fetchSemanticsNodes()).isNotEmpty()
    }

    @Test
    fun `left unticked, Home stays on YouTube`() {
        openQuestion()
        answer()

        assertThat(viewModel.state.value.step).isEqualTo(OnboardingStep.INTERESTS)
        assertThat(home()).isEqualTo(HomeContentSourceFilter.YOUTUBE)
    }

    @Test
    fun `ticking Bilibili starts Home mixed`() {
        openQuestion()
        rule.onNodeWithText("Bilibili").performClick()
        answer()

        rule.waitUntil(WAIT_MS) { runBlocking { preferences.bilibiliEnabled.first() } }
        assertThat(home()).isEqualTo(HomeContentSourceFilter.MIX)
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
