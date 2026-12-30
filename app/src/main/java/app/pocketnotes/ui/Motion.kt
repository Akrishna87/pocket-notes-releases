package app.pocketnotes.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/*
 * All movement is short, and follows the phone's own setting: with animations turned off there, nothing moves.
 */

const val QUICK = 180
const val CALM = 320

/** Lets a picture travel from a list to the page of its link and back. */
@OptIn(ExperimentalSharedTransitionApi::class)
class PictureTravel(val shared: SharedTransitionScope, val screen: AnimatedVisibilityScope)

val LocalPictureTravel = compositionLocalOf<PictureTravel?> { null }

/** Put it before the size of the picture of the link with this id. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.travels(linkId: Long): Modifier {
    val travel = LocalPictureTravel.current ?: return this
    return with(travel.shared) {
        this@travels.sharedBounds(
            rememberSharedContentState("picture $linkId"), travel.screen,
            boundsTransform = { _, _ -> tween(CALM, easing = FastOutSlowInEasing) },
        )
    }
}

/** For what lies on such a picture, which would otherwise be hidden while it travels. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.aboveTravel(): Modifier {
    val travel = LocalPictureTravel.current ?: return this
    return with(travel.shared) {
        with(travel.screen) { this@aboveTravel.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f).animateEnterExit() }
    }
}

/** A card to tap, which gives way a little under the finger. */
@Composable
fun Modifier.cardButton(onClickLabel: String? = null, onClick: () -> Unit): Modifier {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, tween(QUICK), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.card().clickable(touches, LocalIndication.current, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
}
