package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * Pure Kotlin fling-velocity guard for Material 3 PullToRefreshBox.
 *
 * When a user pulls halfway down (below the refresh threshold) and releases quickly,
 * PullToRefreshModifierNode springs the indicator back while returning Velocity.Zero,
 * leaking residual downward velocity into LazyColumn's Stretch OverscrollEffect.
 * This guard consumes strictly downward residual velocity only when a pull-to-refresh
 * gesture was active, leaving normal upward scrolling & bottom stretch 100% intact.
 */
object PullToRefreshFlingGuard {
    private const val ACTIVE_DISTANCE_EPSILON = 0.001f

    fun shouldConsumeDownwardFling(
        availableY: Float,
        distanceFraction: Float,
        sawDownwardPull: Boolean
    ): Boolean {
        if (availableY <= 0f) return false
        return sawDownwardPull || distanceFraction > ACTIVE_DISTANCE_EPSILON
    }

    fun consumedVelocityY(
        availableY: Float,
        distanceFraction: Float,
        sawDownwardPull: Boolean
    ): Float = if (shouldConsumeDownwardFling(availableY, distanceFraction, sawDownwardPull)) {
        availableY
    } else {
        0f
    }
}

private class PullGestureTracker {
    var sawDownwardPull: Boolean = false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnowflakePullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    contentAlignment: Alignment = Alignment.TopStart,
    indicator: @Composable BoxScope.() -> Unit = {
        Indicator(
            modifier = Modifier.align(Alignment.TopCenter),
            isRefreshing = isRefreshing,
            state = state
        )
    },
    content: @Composable BoxScope.() -> Unit
) {
    val tracker = remember { PullGestureTracker() }
    val guardConnection = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && state.distanceFraction <= 0.001f) {
                    tracker.sawDownwardPull = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    tracker.sawDownwardPull = true
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                // Runs AFTER outer PullToRefreshModifierNode.onPreFling (outer -> inner dispatch),
                // so refresh trigger / snap-back has already been decided without interference.
                val consumedY = PullToRefreshFlingGuard.consumedVelocityY(
                    availableY = available.y,
                    distanceFraction = state.distanceFraction,
                    sawDownwardPull = tracker.sawDownwardPull
                )
                if (consumedY > 0f) {
                    tracker.sawDownwardPull = false
                    return Velocity(0f, consumedY)
                }
                if (available.y <= 0f) {
                    tracker.sawDownwardPull = false
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val consumedY = PullToRefreshFlingGuard.consumedVelocityY(
                    availableY = available.y,
                    distanceFraction = state.distanceFraction,
                    sawDownwardPull = tracker.sawDownwardPull
                )
                tracker.sawDownwardPull = false
                return if (consumedY > 0f) Velocity(0f, consumedY) else Velocity.Zero
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        contentAlignment = contentAlignment,
        indicator = indicator
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(guardConnection),
            content = content
        )
    }
}
