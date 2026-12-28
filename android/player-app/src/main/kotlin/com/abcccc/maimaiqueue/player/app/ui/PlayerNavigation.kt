package com.abcccc.maimaiqueue.player.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.player.OnlineJoinAudience
import com.abcccc.maimaiqueue.player.OnlineJoinStep
import com.abcccc.maimaiqueue.player.ScanStep
import top.yukonga.miuix.kmp.nav.core.*
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

/**
 * The subpage transition of maimaid: the same geometry and gesture curves as MiuixDefault, with
 * the slow 400 ms FastOutSlowInEasing programmatic curve so the page slides and the background
 * dims gradually instead of turning dark at once (maimaid's SettingsDetailTransition).
 */
private val PlayerDetailTransition = object : NavTransition by NavTransitions.MiuixDefault {
    override val motion: NavMotion = NavMotion(
        commit = NavTransitions.MiuixDefault.motion.commit,
        cancel = NavTransitions.MiuixDefault.motion.cancel,
        programmatic = NavSettleSpec.Tween(
            durationMillis = 400,
            easing = FastOutSlowInEasing,
        ),
    )
}

// The original flows return to their specified parent, not to every previously visited screen.
// Keep the same lifetime as AppState: a restored join route without its session would be invalid.
internal class PlayerEntry(val screen: Screen) : NavKey {
    var back: (() -> Unit)? = null
}

internal class PlayerNavigation {
    val stack = navBackStackOf(PlayerEntry(Screen.Welcome))
    val top
        get() = stack.last() as PlayerEntry

    fun show(target: Screen, hasVenue: Boolean) {
        if (target == top.screen) return
        val path = destinations(target, hasVenue)
        Snapshot.withMutableSnapshot {
            val shared =
                stack
                    .zip(path)
                    .takeWhile { (entry, screen) -> (entry as PlayerEntry).screen == screen }
                    .size
            while (stack.size > shared) stack.removeAt(stack.lastIndex)
            path.drop(shared).forEach { stack.add(PlayerEntry(it)) }
        }
    }
}

internal fun destinations(target: Screen, hasVenue: Boolean): List<Screen> {
    val home = if (hasVenue) Screen.Main else Screen.Welcome
    return when (target) {
        Screen.Main,
        Screen.Welcome -> listOf(target)
        Screen.OtherOnlineJoin -> listOf(Screen.Main, Screen.OnlineJoin, target)
        is Screen.Scan -> destinations(target.returnTo, hasVenue) + target
        is Screen.VenueAddress ->
            if (target.fromVenueSystem) listOf(home, Screen.VenueSystem, target) else listOf(home, target)
        Screen.Login,
        Screen.ProfileCreation,
        Screen.AccountBinding -> listOf(home, target)
        else -> listOf(Screen.Main, target)
    }
}

private val LocalEntry = staticCompositionLocalOf<PlayerEntry> { error("No player destination") }

// Both sides of a transition may be composed. A callback belongs to its own entry only.
@Composable
internal fun PlayerBack(onBack: () -> Unit) {
    val entry = LocalEntry.current
    val latest by rememberUpdatedState(onBack)
    DisposableEffect(entry) {
        entry.back = { latest() }
        onDispose { entry.back = null }
    }
}

private fun AppState.backStaysInForm() =
    when (screen) {
        Screen.ProfileCreation ->
            creation?.let { it.reviewing || it.step != CreationStep.IDENTITY } == true
        Screen.OnlineJoin, Screen.OtherOnlineJoin ->
            onlineJoin?.let {
                it.audience == OnlineJoinAudience.OTHER && (
                    it.state.step == OnlineJoinStep.CONFIRM ||
                        (screen == Screen.OtherOnlineJoin && it.state.step != OnlineJoinStep.LOOKUP)
                    )
            } == true
        Screen.ScanJoin ->
            scanJoin?.let {
                it.state.step == ScanStep.CONFIRM && it.completing && !it.showingCompletion
            } == true
        // It asks first (ProfilePageScreen).
        Screen.Profile -> profilePage?.changed == true
        else -> false
    }

@Composable
internal fun PlayerNavHost(state: AppState, render: @Composable (Screen) -> Unit) {
    val nav = state.navigation
    val top = nav.top
    val detailTransition = if (Effect.SLIDE in LocalAppearance.current) PlayerDetailTransition else NavTransitions.MiuixDefault
    val predictive = LocalAppearance.current.predictive && !state.backStaysInForm()
    val commit: () -> Unit = {
        if (nav.top === top) {
            val action = top.back
            if (action != null) action()
            else if (top.screen == Screen.ProfileCreation && state.creation?.outcome != CreationOutcome.FORM)
                state.leaveAccountFlow()
        }
    }
    NavDisplay(
        backStack = nav.stack,
        modifier = Modifier.fillMaxSize(),
        transition = NavTransitions.MiuixDefault,
        effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
        onBack = commit,
    ) {
        entry<PlayerEntry>(
            transition = detailTransition,
            swipeDismiss = if (predictive) NavSwipeDirection.LeftToRight else NavSwipeDirection.None
        ) { entry ->
            CompositionLocalProvider(LocalEntry provides entry) {
                Box(Modifier.fillMaxSize().background(PageBackground)) { render(entry.screen) }
            }
        }
    }
    BackHandler(enabled = !predictive && nav.stack.size > 1, onBack = commit)
}
