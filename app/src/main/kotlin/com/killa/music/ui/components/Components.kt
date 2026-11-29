package com.killa.music.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.killa.music.LocalContainer
import com.killa.music.model.Track
import com.killa.music.ui.theme.LocalKillaColors
import com.killa.music.ui.theme.OpenSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

// ------------------------------------------------------------------ text

@Composable
fun KText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    semibold: Boolean = false,
    color: Color = LocalKillaColors.current.text,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size,
        fontFamily = OpenSans,
        fontWeight = if (semibold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, maxLines: Int = Int.MAX_VALUE, textAlign: TextAlign? = null) =
    KText(text, modifier, size, color = LocalKillaColors.current.textMuted, maxLines = maxLines, textAlign = textAlign)

@Composable
fun CaptionText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, textAlign: TextAlign? = null) =
    MutedText(text, modifier, size = 12.sp, maxLines = maxLines, textAlign = textAlign)

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, top: Dp = 20.dp, bottom: Dp = 8.dp) {
    KText(
        text = text.uppercase(Locale.getDefault()),
        modifier = modifier.padding(start = 20.dp, top = top, end = 20.dp, bottom = bottom),
        size = 12.sp,
        semibold = true,
        color = LocalKillaColors.current.textMuted,
    )
}

// ------------------------------------------------------------------ buttons

enum class IconTone { Default, Muted, Accent, OnAccent }

@Composable
fun KIconButton(
    icon: KIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: IconTone = IconTone.Default,
    active: Boolean = false,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
    description: String? = null,
) {
    val colors = LocalKillaColors.current
    val tint = when {
        active -> colors.accent
        tone == IconTone.Muted -> colors.textMuted
        tone == IconTone.Accent -> colors.accent
        tone == IconTone.OnAccent -> colors.onAccent
        else -> colors.text
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = description,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
        )
    }
}

enum class PillKind { Primary, Outline }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PillKind = PillKind.Primary,
    enabled: Boolean = true,
) {
    val colors = LocalKillaColors.current
    val background = if (kind == PillKind.Primary) colors.accent else colors.surfaceAlt
    val foreground = if (kind == PillKind.Primary) colors.onAccent else colors.accent
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(if (enabled) background else background.copy(alpha = 0.5f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        KText(text, size = 14.sp, semibold = true, color = foreground, maxLines = 1)
    }
}

// ------------------------------------------------------------------ surfaces

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalKillaColors.current.outline))
}

fun Modifier.card(radius: Dp = 16.dp): Modifier = composedCard(radius, soft = false)

fun Modifier.cardSoft(radius: Dp = 16.dp): Modifier = composedCard(radius, soft = true)

private fun Modifier.composedCard(radius: Dp, soft: Boolean): Modifier = composed {
    val colors = LocalKillaColors.current
    val shape = RoundedCornerShape(radius)
    if (soft) {
        this.clip(shape).background(colors.surfaceAlt, shape)
    } else {
        this.clip(shape).background(colors.surface, shape).border(1.dp, colors.outline, shape)
    }
}

/** Thin horizontal progress bar (no thumb), used by the mini player and downloads. */
@Composable
fun KProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val colors = LocalKillaColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height))
            .background(colors.outline),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(height)
                .background(colors.accent),
        )
    }
}

// ------------------------------------------------------------------ images

private object BitmapMemoryCache : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
}

private fun decodeSampled(path: String, maxPixels: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPixels && bounds.outHeight / (sample * 2) >= maxPixels) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}

/** Cover image loaded through the app's disk cache (see Settings → Cover image cache). */
@Composable
fun CachedImage(
    url: String,
    modifier: Modifier = Modifier,
    fallbackUrl: String? = null,
    maxPixels: Int = 480,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val images = LocalContainer.current.images
    val key = "$url|$maxPixels"
    var bitmap by remember(key) { mutableStateOf<ImageBitmap?>(BitmapMemoryCache.get(key)) }

    LaunchedEffect(key, fallbackUrl) {
        if (bitmap == null && url.isNotBlank()) {
            val path = images.getImagePath(url, fallbackUrl)
            if (path != null) {
                val decoded = withContext(Dispatchers.IO) { decodeSampled(path, maxPixels) }
                if (decoded != null) {
                    BitmapMemoryCache.put(key, decoded)
                    bitmap = decoded
                }
            }
        }
    }

    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Image(
            painter = androidx.compose.ui.res.painterResource(com.killa.music.R.drawable.bird_blue),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
    }
}

// ------------------------------------------------------------------ track row

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKillaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 9.dp, end = 6.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 96.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceAlt),
        ) {
            CachedImage(
                url = track.thumbnailUrl,
                modifier = Modifier.matchParentSize(),
                maxPixels = 400,
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xBF080D16))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                KText(track.durationText, size = 11.sp, semibold = true, color = Color.White, maxLines = 1)
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            KText(track.title, size = 14.5.sp, semibold = true, maxLines = 2)
            CaptionText(track.author, maxLines = 1)
        }
        KIconButton(
            icon = KIcon.More,
            onClick = onMore,
            tone = IconTone.Muted,
            description = "More options",
        )
    }
}
