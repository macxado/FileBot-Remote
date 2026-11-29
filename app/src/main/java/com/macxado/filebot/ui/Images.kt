package com.macxado.filebot.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.macxado.filebot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Poster loader: TMDB image URLs, in-memory LRU cache (nothing written to disk). */
object Img {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

    /** TMDB poster path ("/abc.jpg") or a full URL → URL of the given size. */
    fun url(path: String?, size: String): String? {
        if (path.isNullOrBlank() || path == "null") return null
        if (path.startsWith("http")) return path.replace(Regex("/t/p/w\\d+/"), "/t/p/$size/")
        return "https://image.tmdb.org/t/p/$size" + (if (path.startsWith("/")) path else "/$path")
    }

    fun cached(url: String?): Bitmap? = url?.let { cache.get(it) }

    /** Puts an image in the cache for every size of [path] (used by screenshot tests). */
    fun prime(path: String, bmp: Bitmap) { listOf("w185", "w342", "w780").forEach { s -> url(path, s)?.let { cache.put(it, bmp) } } }

    suspend fun load(url: String?): Bitmap? {
        if (url == null) return null
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 15000
                try { c.inputStream.use { BitmapFactory.decodeStream(it) } } finally { c.disconnect() }
            } catch (_: Exception) { null }
        }?.also { cache.put(url, it) }
    }
}

@Composable
fun rememberPoster(path: String?, size: String = "w185"): ImageBitmap? {
    val url = Img.url(path, size)
    val bmp by produceState(Img.cached(url), url) { value = Img.load(url) }
    return bmp?.asImageBitmap()
}

/** Where the last tapped poster was on screen: the viewer "flies" out of it. */
object ZoomOrigin { var rect: Rect? = null }

/** Poster with a placeholder icon; tap opens it full screen when [onZoom] is set. */
@Composable
fun Poster(path: String?, movie: Boolean, width: Dp, height: Dp, modifier: Modifier = Modifier, onZoom: ((String) -> Unit)? = null) {
    val img = rememberPoster(path)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(modifier.size(width, height).onGloballyPositioned { coords = it }.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
        .then(if (onZoom != null && path != null && img != null) Modifier.bounceClick {
            ZoomOrigin.rect = coords?.takeIf { it.isAttached }?.let { c -> Rect(c.localToScreen(Offset.Zero), c.size.toSize()) }
            onZoom(path)
        } else Modifier),
        contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(if (movie) R.drawable.ic_movie else R.drawable.ic_tv), null, Modifier.size(width / 2.4f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Full-screen poster that grows out of the tapped poster (and shrinks back on close). Small cached version first, then the large one. */
@Composable
fun PosterViewer(path: String, onClose: () -> Unit) {
    val origin = remember { ZoomOrigin.rect }
    val scope = rememberCoroutineScope()
    val p = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch { p.animateTo(0f, tween(220)); onClose() }
    }
    Dialog(::close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val small = rememberPoster(path, "w185")
        val big = rememberPoster(path, "w780")
        LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
        var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { root = it }.drawBehind { drawRect(Color.Black.copy(alpha = 0.82f * p.value.coerceIn(0f, 1f))) }
            .clickable(remember { MutableInteractionSource() }, null) { close() }) {
            val r = root
            val img = big ?: small
            if (r != null && img != null) {
                val d = LocalDensity.current
                val sw = r.size.width.toFloat(); val sh = r.size.height.toFloat()
                val pad = with(d) { 24.dp.toPx() }
                var tw = sw - 2 * pad
                var th = tw * img.height / img.width.coerceAtLeast(1)
                val maxH = sh - with(d) { 160.dp.toPx() }
                if (th > maxH) { th = maxH; tw = th * img.width / img.height.coerceAtLeast(1) }
                val target = Rect(Offset((sw - tw) / 2, (sh - th) / 2), Size(tw, th))
                val rootPos = r.localToScreen(Offset.Zero)
                val from = origin?.translate(-rootPos) ?: Rect(target.center - Offset(tw * 0.4f, th * 0.4f), Size(tw * 0.8f, th * 0.8f))
                val t = p.value
                val cur = Rect(lerp(from.topLeft, target.topLeft, t), Size(lerpF(from.width, target.width, t), lerpF(from.height, target.height, t)))
                Image(img, null, Modifier
                    .offset { IntOffset(cur.left.roundToInt(), cur.top.roundToInt()) }
                    .size(with(d) { cur.width.toDp() }, with(d) { cur.height.toDp() })
                    .clip(RoundedCornerShape(lerpF(12f, 22f, t.coerceIn(0f, 1f)).dp)), contentScale = ContentScale.Crop)
            }
            IconButton(::close, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp).graphicsLayer { alpha = p.value.coerceIn(0f, 1f) }
                .background(Color(0x66000000), CircleShape)) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), tint = Color.White)
            }
        }
    }
}

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
