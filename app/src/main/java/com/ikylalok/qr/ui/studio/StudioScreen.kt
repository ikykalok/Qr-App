package com.ikylalok.qr.ui.studio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ikylalok.qr.data.ArtworksCatalog
import com.ikylalok.qr.nativeengine.QrMatrixInfo
import com.ikylalok.qr.nativeengine.QrNativeEngine
import com.ikylalok.qr.ui.bitmap.ArtworkBitmapCache
import com.ikylalok.qr.ui.components.Backdrop
import com.ikylalok.qr.ui.theme.GeneralSansFontFamily
import com.ikylalok.qr.ui.theme.QrColors
import com.ikylalok.qr.ui.theme.monoTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private const val PREVIEW_PX = 900

@Composable
fun StudioScreen(
    initialArtworkId: Int?,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialArtwork = remember(initialArtworkId) { ArtworksCatalog.getById(initialArtworkId) }

    var state by remember {
        mutableStateOf(
            if (initialArtwork != null) StudioState.presetForArtwork() else StudioState.DEFAULT
        )
    }
    var activeTab by remember { mutableStateOf(StudioTab.CONTENT) }
    var hasImage by remember { mutableStateOf(false) }
    var imageName by remember { mutableStateOf<String?>(null) }
    var imageThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var isPreloadingArtwork by remember { mutableStateOf(initialArtwork != null) }

    var matrixInfo by remember { mutableStateOf<QrMatrixInfo?>(null) }
    var matrixError by remember { mutableStateOf<String?>(null) }
    var readability by remember { mutableStateOf(ReadabilityReport()) }

    var isExporting by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    // Reusable native preview bitmap + direct ByteBuffer
    val previewBitmap = remember {
        Bitmap.createBitmap(PREVIEW_PX, PREVIEW_PX, Bitmap.Config.ARGB_8888)
    }
    val previewBuffer = remember {
        ByteBuffer.allocateDirect(PREVIEW_PX * PREVIEW_PX * 4)
    }
    var previewRenderTick by remember { mutableIntStateOf(0) }
    var introPlayed by remember { mutableStateOf(initialArtwork != null) }
    var lastRisk by remember { mutableStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose {
            QrNativeEngine.clearSourceImage()
        }
    }

    // Load initial artwork from gallery if opened via "Edit this"
    LaunchedEffect(initialArtwork) {
        if (initialArtwork == null) {
            QrNativeEngine.clearSourceImage()
            hasImage = false
            imageName = null
            imageThumb = null
            isPreloadingArtwork = false
            return@LaunchedEffect
        }
        isPreloadingArtwork = true
        val bmp = ArtworkBitmapCache.loadRawArtworkBitmap(context, initialArtwork)
        if (bmp != null) {
            val loaded = withContext(Dispatchers.Default) {
                QrNativeEngine.setSourceImageFromBitmap(bmp)
            }
            if (loaded) {
                imageThumb = bmp.asImageBitmap()
                imageName = initialArtwork.title
                hasImage = true
                introPlayed = true
                state = StudioState.presetForArtwork()
            } else {
                bmp.recycle()
            }
        }
        isPreloadingArtwork = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = ArtworkBitmapCache.loadUserPhotoBitmap(context, uri, maxDim = 2048)
            if (bmp != null) {
                val ok = withContext(Dispatchers.Default) {
                    QrNativeEngine.setSourceImageFromBitmap(bmp)
                }
                if (ok) {
                    imageThumb = bmp.asImageBitmap()
                    imageName = resolveFileName(context, uri) ?: "Selected image"
                    hasImage = true
                    introPlayed = true
                } else {
                    bmp.recycle()
                }
            }
        }
    }

    fun pickImage() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun clearImage() {
        QrNativeEngine.clearSourceImage()
        hasImage = false
        imageName = null
        imageThumb = null
    }

    // Update QR matrix whenever link changes
    LaunchedEffect(state.link) {
        val result = withContext(Dispatchers.Default) {
            QrNativeEngine.getMatrixInfo(state.link)
        }
        result.onSuccess {
            matrixInfo = it
            matrixError = null
        }.onFailure {
            matrixInfo = null
            matrixError = it.message ?: "Content is too long for QR code"
        }
    }

    // Entrance animation (when opening Studio blank) + Live Rust Preview + Readability Check
    LaunchedEffect(matrixInfo, state, hasImage) {
        val mat = matrixInfo ?: return@LaunchedEffect

        if (!introPlayed) {
            val startNanos = System.nanoTime() + 150_000_000L
            while (true) {
                var elapsed = 0f
                withFrameNanos { now ->
                    elapsed = ((now - startNanos) / 1_000_000_000f).coerceAtLeast(0f)
                }
                val risk = withContext(Dispatchers.Default) {
                    QrNativeEngine.renderPreviewIntoBitmap(
                        payload = state.link,
                        reusableBuffer = previewBuffer,
                        targetBitmap = previewBitmap,
                        state = state,
                        hasImage = hasImage,
                        drawOutline = state.outlineOnly,
                        introTime = elapsed,
                    )
                }
                lastRisk = risk.coerceAtLeast(0f)
                previewRenderTick++
                if (elapsed >= 2.5f) {
                    introPlayed = true
                    break
                }
            }
        }

        val risk = withContext(Dispatchers.Default) {
            QrNativeEngine.renderPreviewIntoBitmap(
                payload = state.link,
                reusableBuffer = previewBuffer,
                targetBitmap = previewBitmap,
                state = state,
                hasImage = hasImage,
                drawOutline = state.outlineOnly,
                introTime = -1f,
            )
        }
        if (risk >= 0f) {
            lastRisk = risk
            previewRenderTick++
        }

        // Debounced live Rust rqrr readability check
        delay(220)
        val report = withContext(Dispatchers.Default) {
            QrNativeEngine.validateReadability(
                payload = mat.normalizedPayload,
                state = state,
                hasImage = hasImage,
                risk = lastRisk,
            )
        }
        readability = report
    }

    fun exportAndSaveToGallery() {
        if (isExporting || matrixError != null) return
        isExporting = true
        exportStatus = null
        scope.launch {
            val targetPx = state.scale.pixelSize
            val prefix = if (state.format == OutputFormat.STAMP) "stamp-" else ""
            val filename = "qr-code-$prefix${targetPx}px.png"
            val tempFile = File(context.cacheDir, "export_tmp_$filename")

            val result = withContext(Dispatchers.Default) {
                QrNativeEngine.exportPngToFile(
                    payload = state.link,
                    outFile = tempFile,
                    targetSize = targetPx,
                    state = state,
                    hasImage = hasImage,
                )
            }

            result.onSuccess {
                val savedOk = withContext(Dispatchers.IO) {
                    savePngToMediaStore(context, tempFile, filename)
                }
                tempFile.delete()
                exportStatus = if (savedOk) "Saved $filename to Pictures/Qr" else "Failed to save PNG"
            }.onFailure { err ->
                tempFile.delete()
                exportStatus = err.message ?: "Export failed"
            }
            isExporting = false
        }
    }

    fun exportAndShare() {
        if (isExporting || matrixError != null) return
        isExporting = true
        exportStatus = null
        scope.launch {
            val targetPx = state.scale.pixelSize
            val prefix = if (state.format == OutputFormat.STAMP) "stamp-" else ""
            val filename = "qr-code-$prefix${targetPx}px.png"
            val shareDir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
            val shareFile = File(shareDir, filename)

            val result = withContext(Dispatchers.Default) {
                QrNativeEngine.exportPngToFile(
                    payload = state.link,
                    outFile = shareFile,
                    targetSize = targetPx,
                    state = state,
                    hasImage = hasImage,
                )
            }

            result.onSuccess {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareFile,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share QR Code"))
            }.onFailure { err ->
                exportStatus = err.message ?: "Share failed"
            }
            isExporting = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QrColors.Lilac),
    ) {
        Backdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "← QR CODES",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                    )
                }

                Text(
                    text = "QR STUDIO",
                    style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                )
            }

            // Main Studio Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(QrColors.Panel)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Preview Header + Live Readability Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "PREVIEW",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (readability.label.isNotEmpty()) {
                            val isBad = readability.status == ReadabilityStatus.BAD
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isBad) QrColors.ErrorBg else QrColors.WarnBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = readability.label,
                                    style = monoTextStyle(
                                        size = 11.sp,
                                        weight = FontWeight.Medium,
                                        color = if (isBad) QrColors.ErrorRed else QrColors.WarnAmber,
                                    ),
                                )
                            }
                        } else if (matrixInfo != null) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(QrColors.ControlSurface)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "${matrixInfo!!.size}×${matrixInfo!!.size}",
                                    style = monoTextStyle(size = 11.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                                )
                            }
                        }
                    }
                }

                // Live QR Preview Card (interactive subject drag)
                var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
                val isStamp = state.format == OutputFormat.STAMP

                Box(
                    modifier = Modifier
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .then(
                                if (isStamp) Modifier
                                else Modifier
                                    .shadow(10.dp, RoundedCornerShape(10.dp), clip = false)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(QrColors.White)
                            )
                            .onSizeChanged { boxSize = it }
                            .pointerInput(state.subjectShape) {
                                if (state.subjectShape == SubjectShape.OFF) return@pointerInput
                                detectTapGestures { offset ->
                                    val nx = offset.x / boxSize.width.coerceAtLeast(1)
                                    val ny = offset.y / boxSize.height.coerceAtLeast(1)
                                    introPlayed = true
                                    state = state.copy(
                                        subjectX = ((nx - 0.5f) * 100f).roundToInt().coerceIn(-50, 50).toFloat(),
                                        subjectY = ((ny - 0.5f) * 100f).roundToInt().coerceIn(-50, 50).toFloat(),
                                    )
                                }
                            }
                            .pointerInput(state.subjectShape) {
                                if (state.subjectShape == SubjectShape.OFF) return@pointerInput
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val nx = change.position.x / boxSize.width.coerceAtLeast(1)
                                    val ny = change.position.y / boxSize.height.coerceAtLeast(1)
                                    introPlayed = true
                                    state = state.copy(
                                        subjectX = ((nx - 0.5f) * 100f).roundToInt().coerceIn(-50, 50).toFloat(),
                                        subjectY = ((ny - 0.5f) * 100f).roundToInt().coerceIn(-50, 50).toFloat(),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (matrixError != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(QrColors.White)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = "Could not generate the QR code",
                                    fontFamily = GeneralSansFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp,
                                    color = QrColors.ErrorBorder,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = matrixError!!,
                                    fontFamily = GeneralSansFontFamily,
                                    fontSize = 14.sp,
                                    color = QrColors.Muted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            val _tick = previewRenderTick
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val _redraw = _tick
                                val w = size.width.roundToInt().coerceAtLeast(1)
                                val h = size.height.roundToInt().coerceAtLeast(1)
                                drawImage(
                                    image = previewBitmap.asImageBitmap(),
                                    dstSize = IntSize(w, h),
                                )
                            }

                            if (!hasImage && !isPreloadingArtwork) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(QrColors.Ink)
                                        .clickable(onClick = ::pickImage)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "YOUR IMAGE GOES HERE",
                                        style = monoTextStyle(size = 11.sp, weight = FontWeight.SemiBold, color = QrColors.Bone),
                                    )
                                }
                            }
                        }
                    }
                }

                // Tabbed Mobile Controls Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(QrColors.White)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(QrColors.ControlSurface)
                            .padding(3.dp),
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) QrColors.White else Color.Transparent)
                                    .clickable { activeTab = tab },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.label.substringAfter(' '),
                                    style = monoTextStyle(
                                        size = 11.sp,
                                        weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) QrColors.Ink else QrColors.Muted,
                                    ),
                                )
                            }
                        }
                    }

                    when (activeTab) {
                        StudioTab.CONTENT -> ContentSection(
                            link = state.link,
                            matrixInfo = matrixInfo,
                            matrixError = matrixError,
                            onLinkChange = {
                                introPlayed = true
                                state = state.copy(link = it)
                            },
                        )

                        StudioTab.IMAGE -> ImageSection(
                            state = state,
                            hasImage = hasImage,
                            imageName = imageName,
                            imageThumb = imageThumb,
                            isPreloading = isPreloadingArtwork,
                            onPickImage = ::pickImage,
                            onClearImage = ::clearImage,
                            onUpdate = {
                                introPlayed = true
                                state = it
                            },
                        )

                        StudioTab.SUBJECT -> SubjectSection(
                            state = state,
                            onUpdate = {
                                introPlayed = true
                                state = it
                            },
                            onResetAll = {
                                introPlayed = true
                                state = StudioState.DEFAULT
                            },
                        )
                    }
                }

                // Format, Scale & Export Action Bar
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // CARD / STAMP toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(QrColors.ControlSurface)
                            .padding(3.dp),
                    ) {
                        OutputFormat.entries.forEach { fmt ->
                            val selected = state.format == fmt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) QrColors.White else Color.Transparent)
                                    .clickable {
                                        introPlayed = true
                                        state = state.copy(format = fmt)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fmt.label,
                                    style = monoTextStyle(
                                        size = 12.sp,
                                        weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) QrColors.Ink else QrColors.Muted,
                                    ),
                                )
                            }
                        }
                    }

                    // 1x..8x scale selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(QrColors.ControlSurface)
                            .padding(3.dp),
                    ) {
                        ExportScale.entries.forEach { sc ->
                            val selected = state.scale == sc
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) QrColors.White else Color.Transparent)
                                    .clickable { state = state.copy(scale = sc) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${sc.multiplier}×",
                                    style = monoTextStyle(
                                        size = 12.sp,
                                        weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) QrColors.Ink else QrColors.Muted,
                                    ),
                                )
                            }
                        }
                    }

                    val dimStr = NumberFormat.getIntegerInstance(Locale.US).format(state.scale.pixelSize)
                    Text(
                        text = "$dimStr × $dimStr PX",
                        style = monoTextStyle(size = 12.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isExporting || matrixError != null) QrColors.Ink.copy(alpha = 0.55f)
                                    else QrColors.Ink
                                )
                                .clickable(enabled = !isExporting && matrixError == null) {
                                    exportAndSaveToGallery()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = QrColors.Bone,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (isExporting) "RENDERING..." else "DOWNLOAD PNG",
                                    style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Bone),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(QrColors.ControlSurface)
                                .clickable(enabled = !isExporting && matrixError == null) {
                                    exportAndShare()
                                }
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share PNG",
                                    tint = QrColors.Ink,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "SHARE",
                                    style = monoTextStyle(size = 12.sp, weight = FontWeight.SemiBold, color = QrColors.Ink),
                                )
                            }
                        }
                    }

                    if (exportStatus != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = QrColors.Muted,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = exportStatus!!,
                                style = monoTextStyle(size = 11.sp, weight = FontWeight.Medium, color = QrColors.Muted),
                            )
                        }
                    }
                }
            }

            // FAQ Accordion Section
            FaqAccordion(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .padding(bottom = 28.dp),
            )
        }
    }
}

@Composable
private fun ContentSection(
    link: String,
    matrixInfo: QrMatrixInfo?,
    matrixError: String?,
    onLinkChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Link or text",
                fontFamily = GeneralSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = QrColors.Ink,
            )
            val statusText = when {
                matrixError != null -> "too much data"
                matrixInfo != null -> "${matrixInfo.size}×${matrixInfo.size}${if (matrixInfo.size > 33) " · shorten link" else ""}"
                else -> ""
            }
            Text(
                text = statusText,
                style = monoTextStyle(
                    size = 12.sp,
                    weight = FontWeight.Medium,
                    color = if (matrixError != null) QrColors.ErrorRed else QrColors.Muted,
                ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(QrColors.ControlSurface)
                .then(
                    if (matrixError != null) Modifier.border(1.dp, QrColors.ErrorBorder, RoundedCornerShape(8.dp))
                    else Modifier
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (link.isEmpty()) {
                    Text(
                        text = "https://example.com",
                        fontFamily = GeneralSansFontFamily,
                        fontSize = 13.sp,
                        color = QrColors.Muted,
                    )
                }
                BasicTextField(
                    value = link,
                    onValueChange = onLinkChange,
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
            if (link.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear link",
                    tint = QrColors.Muted,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onLinkChange("") },
                )
            }
        }
    }
}

@Composable
private fun ImageSection(
    state: StudioState,
    hasImage: Boolean,
    imageName: String?,
    imageThumb: ImageBitmap?,
    isPreloading: Boolean,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onUpdate: (StudioState) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(QrColors.ControlSurface)
                .clickable(onClick = onPickImage)
                .padding(if (hasImage) 12.dp else 20.dp),
        ) {
            if (hasImage && imageName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (imageThumb != null) {
                        Image(
                            bitmap = imageThumb,
                            contentDescription = imageName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(QrColors.White),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = imageName,
                            fontFamily = GeneralSansFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = QrColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isPreloading) "Preparing artwork..." else "Tap to replace image",
                            fontFamily = GeneralSansFontFamily,
                            fontSize = 12.sp,
                            color = QrColors.Muted,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(QrColors.White)
                            .clickable(onClick = onClearImage),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove image",
                            tint = QrColors.Ink,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(QrColors.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            tint = QrColors.Ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = if (isPreloading) "Preparing artwork..." else "Choose an image",
                        fontFamily = GeneralSansFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = QrColors.Ink,
                    )
                    Text(
                        text = "PNG, JPG, WebP · processed 100% on device",
                        fontFamily = GeneralSansFontFamily,
                        fontSize = 12.sp,
                        color = QrColors.Muted,
                    )
                }
            }
        }

        val def = StudioState.DEFAULT
        StudioSlider("Zoom", state.zoom, 0.5f, 3f, 0.05f, def.zoom, { String.format(Locale.US, "%.2f×", it) }, { onUpdate(state.copy(zoom = it)) })
        StudioSlider("Position X", state.posX, -50f, 50f, 1f, def.posX, { "${it.roundToInt()}%" }, { onUpdate(state.copy(posX = it)) })
        StudioSlider("Position Y", state.posY, -50f, 50f, 1f, def.posY, { "${it.roundToInt()}%" }, { onUpdate(state.copy(posY = it)) })
        StudioSlider("Brightness", state.brightness, 0.5f, 1.5f, 0.02f, def.brightness, { String.format(Locale.US, "%.2f×", it) }, { onUpdate(state.copy(brightness = it)) })
        StudioSlider("Contrast", state.contrast, 0.5f, 1.5f, 0.02f, def.contrast, { String.format(Locale.US, "%.2f×", it) }, { onUpdate(state.copy(contrast = it)) })
        StudioSlider("Saturation", state.saturation, 0f, 2f, 0.05f, def.saturation, { String.format(Locale.US, "%.2f×", it) }, { onUpdate(state.copy(saturation = it)) })
        StudioSlider("Opacity", state.opacity, 0f, 100f, 1f, def.opacity, { "${it.roundToInt()}%" }, { onUpdate(state.copy(opacity = it)) })
    }
}

@Composable
private fun SubjectSection(
    state: StudioState,
    onUpdate: (StudioState) -> Unit,
    onResetAll: () -> Unit,
) {
    val def = StudioState.DEFAULT
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Mark the part of your image that matters most. The dots get lighter there, so it stays visible. Drag on the preview to move it.",
            fontFamily = GeneralSansFontFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = QrColors.Muted,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Area",
                fontFamily = GeneralSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = QrColors.Ink,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(QrColors.ControlSurface)
                    .padding(3.dp),
            ) {
                SubjectShape.entries.forEach { shape ->
                    val selected = state.subjectShape == shape
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(if (selected) QrColors.White else Color.Transparent)
                            .clickable { onUpdate(state.copy(subjectShape = shape)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shape.label,
                            style = monoTextStyle(
                                size = 11.sp,
                                weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) QrColors.Ink else QrColors.Muted,
                            ),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onUpdate(state.copy(outlineOnly = !state.outlineOnly)) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = state.outlineOnly,
                onCheckedChange = { onUpdate(state.copy(outlineOnly = it)) },
                colors = CheckboxDefaults.colors(
                    checkedColor = QrColors.Ink,
                    checkmarkColor = QrColors.Bone,
                ),
            )
            Text(
                text = "Show outline preview only",
                fontFamily = GeneralSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = QrColors.Ink,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("POSITION", style = monoTextStyle(size = 11.sp, color = QrColors.Muted))
            StudioSlider("Horizontal", state.subjectX, -50f, 50f, 1f, def.subjectX, { "${it.roundToInt()}%" }, { onUpdate(state.copy(subjectX = it)) })
            StudioSlider("Vertical", state.subjectY, -50f, 50f, 1f, def.subjectY, { "${it.roundToInt()}%" }, { onUpdate(state.copy(subjectY = it)) })
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SIZE", style = monoTextStyle(size = 11.sp, color = QrColors.Muted))
            StudioSlider("Width", state.subjectWidth, 15f, 95f, 1f, def.subjectWidth, { "${it.roundToInt()}%" }, { onUpdate(state.copy(subjectWidth = it)) })
            StudioSlider("Height", state.subjectHeight, 15f, 95f, 1f, def.subjectHeight, { "${it.roundToInt()}%" }, { onUpdate(state.copy(subjectHeight = it)) })
            StudioSlider("Soft edge", state.softEdge, 0f, 100f, 1f, def.softEdge, { "${it.roundToInt()}%" }, { onUpdate(state.copy(softEdge = it)) })
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DOTS", style = monoTextStyle(size = 11.sp, color = QrColors.Muted))
            StudioSlider("On the subject", state.dotsOnSubject, 0f, 100f, 1f, def.dotsOnSubject, { "${it.roundToInt()}%" }, { onUpdate(state.copy(dotsOnSubject = it)) })
            StudioSlider("On the background", state.dotsOnBackground, 0f, 100f, 1f, def.dotsOnBackground, { "${it.roundToInt()}%" }, { onUpdate(state.copy(dotsOnBackground = it)) })
            StudioSlider("Scan protection", state.scanProtection, 0f, 100f, 1f, def.scanProtection, { "${it.roundToInt()}%" }, { onUpdate(state.copy(scanProtection = it)) })
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onResetAll)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.RotateLeft,
                contentDescription = null,
                tint = QrColors.Muted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "RESET ALL",
                style = monoTextStyle(size = 11.sp, weight = FontWeight.SemiBold, color = QrColors.Muted),
            )
        }
    }
}

private fun savePngToMediaStore(context: Context, sourceFile: File, displayName: String): Boolean {
    return try {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Qr")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { inp -> inp.copyTo(out) }
        } ?: return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        }
        true
    } catch (_: Exception) {
        false
    }
}

private fun resolveFileName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    }
}
