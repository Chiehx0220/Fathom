package io.github.aedev.flow.ui.screens.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.setBilibiliEnabled
import io.github.aedev.flow.ui.components.shared.FlowMaxContentWidth
import io.github.aedev.flow.ui.components.shared.FlowSegmentedGap
import io.github.aedev.flow.ui.components.shared.FlowSwitchRow
import io.github.aedev.flow.ui.components.shared.flowRowGroupShape
import kotlinx.coroutines.launch

private val StepPadding = 24.dp

/** Bar variant: Back and Continue. */
private val BarState = OnboardingUiState(step = OnboardingStep.CHANNELS)

/** [OnboardingScreen] with the service question between Welcome and Interests. */
@Composable
fun FathomOnboardingScreen(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val preferences = remember(context) { PlayerPreferences(context) }
    val scope = rememberCoroutineScope()
    var answered by rememberSaveable { mutableStateOf(false) }
    var bilibili by rememberSaveable { mutableStateOf(false) }
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    LaunchedEffect(state.step) { if (state.step == OnboardingStep.WELCOME) answered = false }

    AnimatedContent(
        targetState = state.step == OnboardingStep.INTERESTS && !answered,
        transitionSpec = { (slideInHorizontally(slide) { it / 4 } + fadeIn(fade)) togetherWith fadeOut(fade) },
        label = "onboardingServices",
    ) { asking ->
        if (asking) {
            ServicesStep(
                bilibili = bilibili,
                onBilibiliChange = { bilibili = it },
                onBack = { viewModel.back() },
                onNext = {
                    scope.launch { preferences.setBilibiliEnabled(bilibili) }
                    answered = true
                },
            )
        } else {
            OnboardingScreen(onComplete, viewModel)
        }
    }
}

@Composable
private fun ServicesStep(
    bilibili: Boolean,
    onBilibiliChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val title = stringResource(R.string.onboarding_services_title)
    val subtitle =
        stringResource(
            R.string.onboarding_services_subtitle,
            stringResource(R.string.settings),
            stringResource(R.string.settings_group_watching),
        )
    val backdrop = MaterialTheme.colorScheme.surfaceContainer
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Spacer(Modifier.fillMaxSize().onboardingBackdrop(OnboardingStep.WELCOME, OnboardingStep.WELCOME, backdrop) { 1f })
        Column(Modifier.widthIn(max = FlowMaxContentWidth).fillMaxSize().statusBarsPadding()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = StepPadding)) {
                item(key = "top") { Spacer(Modifier.padding(top = StepPadding)) }
                stepHeader({ size -> OnboardingHero(OnboardingStep.WELCOME, OnboardingStep.WELCOME, size) }, title, subtitle)
                item(key = "rows") {
                    Column(verticalArrangement = Arrangement.spacedBy(FlowSegmentedGap)) {
                        FlowSwitchRow(
                            title = "YouTube",
                            supportingText = stringResource(R.string.onboarding_services_youtube),
                            checked = true,
                            onCheckedChange = {},
                            enabled = false,
                            shape = flowRowGroupShape(0, 2),
                        )
                        FlowSwitchRow(
                            title = "Bilibili",
                            supportingText = stringResource(R.string.onboarding_services_bilibili),
                            checked = bilibili,
                            onCheckedChange = onBilibiliChange,
                            shape = flowRowGroupShape(1, 2),
                        )
                    }
                }
            }
            OnboardingBottomBar(state = BarState, onBack = onBack, onNext = onNext, onRestore = {})
        }
    }
}
