package com.ikylalok.qr.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ikylalok.qr.data.ArtworkItem
import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.ui.bitmap.ArtworkBitmapCache
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors
import com.ikylalok.qr.ui.theme.monoTextStyle

@Composable
fun BrowseAllSheet(
    onDismiss: () -> Unit,
    onSelectArtwork: (indexInCatalog: Int) -> Unit,
    onEditArtwork: (artworkId: Int) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var query by remember { mutableStateOf("") }

    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            ArtworksCatalog.artworks.mapIndexed { idx, item -> idx to item }
        } else {
            ArtworksCatalog.artworks.mapIndexedNotNull { idx, item ->
                if (item.title.lowercase().contains(q) || item.id.toString() == q) {
                    idx to item
                } else {
                    null
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(QrColors.Lilac.copy(alpha = 0.96f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val columns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ALL ${ArtworksCatalog.TOTAL_ARTWORKS} QR CODES",
                    style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "CLOSE ×",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                    )
                }
            }

            // Optional clean title filter bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(QrColors.Panel)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = QrColors.Muted,
                    modifier = Modifier.height(18.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Filter ${ArtworksCatalog.TOTAL_ARTWORKS} artworks by title...",
                            fontFamily = GeneralSansFontFamily,
                            fontSize = 13.sp,
                            color = QrColors.Muted,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = GeneralSansFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = QrColors.Ink,
                        ),
                        cursorBrush = SolidColor(QrColors.Ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear filter",
                        tint = QrColors.Muted,
                        modifier = Modifier
                            .height(18.dp)
                            .clickable { query = "" },
                    )
                }
            }

            HorizontalDivider(color = QrColors.Ink.copy(alpha = 0.08f))

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { _, pair -> pair.second.id },
                ) { _, (catalogIdx, item) ->
                    BrowseCard(
                        item = item,
                        onOpenLightbox = { onSelectArtwork(catalogIdx) },
                        onEdit = { onEditArtwork(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseCard(
    item: ArtworkItem,
    onOpenLightbox: () -> Unit,
    onEdit: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(item.id) {
        mutableStateOf<ImageBitmap?>(ArtworkBitmapCache.getThumbImmediate(item.id))
    }

    LaunchedEffect(item.id) {
        if (thumb == null) {
            thumb = ArtworkBitmapCache.loadThumb(context, item)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(16.dp), clip = false)
            .clip(RoundedCornerShape(16.dp))
            .background(QrColors.White)
            .clickable(onClick = onOpenLightbox)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(QrColors.White),
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "QR code: ${item.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${item.id.toString().padStart(2, '0')} · ${item.title}",
                fontFamily = GeneralSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = QrColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(QrColors.ControlSurface)
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Edit",
                    fontFamily = GeneralSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = QrColors.Ink,
                )
            }
        }
    }
}
