package com.ikylalok.qr.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.ui.bitmap.ArtworkBitmapCache
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors
import com.ikylalok.qr.ui.theme.monoTextStyle

@Composable
fun LightboxOverlay(
    activeIndex: Int,
    onChangeIndex: (Int) -> Unit,
    onClose: () -> Unit,
    onEdit: (artworkId: Int) -> Unit,
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val total = ArtworksCatalog.TOTAL_ARTWORKS
    val safeIndex = ((activeIndex % total) + total) % total
    val artwork = ArtworksCatalog.artworks[safeIndex]

    var galleryBitmap by remember(artwork.id) { mutableStateOf<ImageBitmap?>(null) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val popScale = remember { Animatable(0.92f) }
    val popAlpha = remember { Animatable(0f) }

    LaunchedEffect(artwork.id) {
        popScale.snapTo(0.95f)
        popAlpha.snapTo(0.4f)
        galleryBitmap = ArtworkBitmapCache.loadGallery(context, artwork)
        popScale.animateTo(1f, tween(280))
        popAlpha.animateTo(1f, tween(220))
        ArtworkBitmapCache.preloadGalleryNeighbors(context, safeIndex)
    }

    fun step(delta: Int) {
        onChangeIndex(((safeIndex + delta) % total + total) % total)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QrColors.Lilac.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            )
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Escape -> { onClose(); true }
                    Key.DirectionLeft -> { step(-1); true }
                    Key.DirectionRight -> { step(1); true }
                    Key.Enter -> { onEdit(artwork.id); true }
                    else -> false
                }
            }
            .pointerInput(safeIndex) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                    onDragEnd = {
                        if (dragAccum < -75f) step(1)
                        else if (dragAccum > 75f) step(-1)
                    },
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        // Top counter & close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${artwork.id.toString().padStart(2, '0')} / ${total.toString().padStart(2, '0')}",
                style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "CLOSE ×",
                    style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                )
            }
        }

        // Center card + title + actions
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = popScale.value
                        scaleY = popScale.value
                        alpha = popAlpha.value
                    }
                    .shadow(22.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(QrColors.White),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = galleryBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "QR code: ${artwork.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CircularProgressIndicator(
                        color = QrColors.Ink,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Text(
                text = artwork.title,
                fontFamily = GeneralSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                letterSpacing = (-0.02).em,
                color = QrColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { step(-1) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "← PREV",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                    )
                }

                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(QrColors.Ink)
                        .clickable { onEdit(artwork.id) }
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Edit this",
                        style = monoTextStyle(size = 13.sp, weight = FontWeight.SemiBold, color = QrColors.Bone),
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { step(1) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "NEXT →",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                    )
                }
            }
        }
    }
}
