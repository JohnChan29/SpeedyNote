package com.pdfnote.ui.viewer

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pdfnote.annotations.ToolType
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    viewModel: PdfViewerViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var isToolbarVisible by remember { mutableStateOf(true) }
    val stylusState = rememberStylusState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        val intent = (context as? android.app.Activity)?.intent
        val data: Uri? = intent?.data ?: intent?.getParcelableExtra(android.content.Intent.EXTRA_STREAM)
        if (data != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(data)
                val tempFile = File(context.cacheDir, "temp_pdf_${System.currentTimeMillis()}.pdf")
                inputStream?.use { input -> tempFile.outputStream().use { output -> input.copyTo(output) } }
                viewModel.openPdf(tempFile)
            } catch (e: Exception) { }
        }
    }

    LaunchedEffect(uiState.currentPage) {
        viewModel.loadPage(uiState.currentPage)
    }

    Scaffold(
        topBar = {
            AnimatedVisibility(visible = isToolbarVisible, enter = slideInVertically() + fadeIn(), exit = slideOutVertically() + fadeOut()) {
                TopAppBar(
                    title = { Text(text = uiState.fileName, style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") } },
                    actions = {
                        IconButton(onClick = { viewModel.toggleBookmark() }) {
                            Icon(Icons.Default.Bookmark, contentDescription = "书签",
                                tint = if (uiState.isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = { }) { Icon(Icons.Default.Search, contentDescription = "搜索") }
                        IconButton(onClick = { }) { Icon(Icons.Default.Share, contentDescription = "分享") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, titleContentColor = MaterialTheme.colorScheme.onSurface)
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(visible = isToolbarVisible, enter = slideInVertically() + fadeIn(), exit = slideOutVertically() + fadeOut()) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (stylusState.isConnected) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.padding(end = 4.dp)) {
                            Text(
                                text = if (stylusState.capabilities.isXiaomiDevice) "小米触控笔 · ${stylusState.capabilities.maxPressure}级压感" else "触控笔已连接",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    FloatingActionButton(
                        onClick = { viewModel.toggleAnnotationMode() },
                        containerColor = if (uiState.isAnnotationMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "标注",
                            tint = if (uiState.isAnnotationMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
                .onSizeChanged { size: IntSize ->
                    viewModel.setViewSize(size.width, size.height)
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    HighPerformanceViewer(ctx).apply {
                        setStrokeCompletedListener { points, tool, pageIndex, strokeWidth ->
                            viewModel.finishDrawingFromNative(points.map { floatArrayOf(it[0], it[1], it[2]) })
                        }
                        setToolSwitchListener { viewModel.setTool(it) }
                        setToggleToolbarListener { isToolbarVisible = !isToolbarVisible }
                        setOnScaleChangedListener { scale ->
                            val offset = getCurrentOffset()
                            viewModel.updateGeometry(scale, offset.first, offset.second.toInt())
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { viewer ->
                    viewer.setPdfBitmap(uiState.currentBitmap)
                    viewer.setPreviewBitmap(uiState.previewBitmap)
                    viewer.setPageInfo(uiState.currentPage, uiState.pageCount)
                    viewer.setAnnotationMode(uiState.isAnnotationMode)
                    val scale = viewer.getCurrentScale()
                    val offset = viewer.getCurrentOffset()
                    viewModel.updateGeometry(scale, offset.first, offset.second.toInt())
                    viewer.configureDrawing(
                        uiState.currentTool, uiState.currentColor.toInt(), uiState.currentStrokeWidth,
                        scale, offset.first, offset.second
                    )
                }
            )

            if (uiState.isLoading && uiState.previewBitmap == null) {
                Surface(modifier = Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), shadowElevation = 4.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("加载中...", style = MaterialTheme.typography.bodyMedium)
                        if (uiState.pageCount > 0) {
                            Text("${uiState.currentPage + 1} / ${uiState.pageCount}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (!uiState.isHighQuality && uiState.previewBitmap != null) {
                Surface(modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp), shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)) {
                    Text("高清渲染中", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }

            Surface(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp), shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), shadowElevation = 2.dp) {
                Text(
                    text = buildString {
                        append("${uiState.currentPage + 1} / ${uiState.pageCount}")
                        if (uiState.pageWidth > 0) append(" · ${uiState.pageWidth}×${uiState.pageHeight}")
                        if (uiState.cacheUsed > 0) append(" · 缓存${uiState.cacheUsed}页")
                        if (uiState.annotations.isNotEmpty()) append(" · ${uiState.annotations.size}条标注")
                        if (uiState.hasUnsavedChanges) append(" · 未保存")
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        AnimatedVisibility(visible = uiState.isAnnotationMode, enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            AnnotationToolbar(
                currentTool = uiState.currentTool, currentColor = uiState.currentColor,
                onToolSelected = { viewModel.setTool(it) }, onColorSelected = { viewModel.setColor(it) },
                onUndo = { viewModel.undo() }, onRedo = { viewModel.redo() }, onSave = { viewModel.saveAnnotations() }
            )
        }
    }
}
