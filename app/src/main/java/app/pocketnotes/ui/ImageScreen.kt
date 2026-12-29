package app.pocketnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.pocketnotes.data.SavedLink
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size

private const val CLOSEST = 8f

/** One image on the whole screen. Pinch or double-tap to look closer. */
@Composable
fun ImageScreen(link: SavedLink, onBack: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var room by remember { mutableStateOf(IntSize.Zero) }

    /** The point [around] stays where it is on the screen, apart from [pan]. */
    fun zoomTo(wanted: Float, around: Offset, pan: Offset = Offset.Zero) {
        val next = wanted.coerceIn(1f, CLOSEST)
        val fromMiddle = around - Offset(room.width / 2f, room.height / 2f)
        val moved = (shift - fromMiddle) * (next / zoom) + fromMiddle + pan
        val edge = Offset(room.width * (next - 1) / 2, room.height * (next - 1) / 2)
        shift = Offset(moved.x.coerceIn(-edge.x, edge.x), moved.y.coerceIn(-edge.y, edge.y))
        zoom = next
    }

    val context = LocalContext.current
    // In its full size, because text in a screenshot must stay sharp up close.
    val request = remember(link.url) { ImageRequest.Builder(context).data(imageSource(context, link.url)).size(Size(4096, 4096)).build() }
    StatusBarIcons(dark = false)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            request, link.title,
            Modifier.fillMaxSize().onSizeChanged { room = it }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { tapped ->
                        if (zoom > 1f) {
                            zoom = 1f
                            shift = Offset.Zero
                        } else {
                            zoomTo(3f, around = tapped)
                        }
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { center, pan, change, _ ->
                        zoomTo(zoom * change, center, pan)
                    }
                }
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = shift.x
                    translationY = shift.y
                },
            contentScale = ContentScale.Fit,
        )
        RoundIconButton(Icons.Back, "Back", onBack, Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp))
    }
}
