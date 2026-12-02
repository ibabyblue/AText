package com.ibabyblue.atext.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ibabyblue.atext.*
import com.ibabyblue.atext.canvas.*
import com.ibabyblue.atext.compose.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle =
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.DKGRAY,
                )
        )
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xff086058))) { Gallery() }
        }
    }
}

@Composable
private fun Gallery() {
    var canvas by rememberSaveable { mutableStateOf(true) }
    var stored by rememberSaveable { mutableStateOf(demoDocument().toJson()) }
    val document = remember(stored) { CanvasDocument.fromJson(stored) }
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    var editable by rememberSaveable { mutableStateOf(true) }
    var selection by remember { mutableStateOf<String?>(null) }
    val controls = rememberTextCanvasControls()
    fun changed(next: CanvasDocument) {
        stored = next.toJson()
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            Text(
                "AText",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            PrimaryTabRow(selectedTabIndex = if (canvas) 0 else 1) {
                Tab(canvas, { canvas = true }, text = { Text("图文画布") })
                Tab(!canvas, { canvas = false }, text = { Text("文字效果") })
            }
            if (canvas) {
                Text(
                    "长按图片拖动，双指旋转。点正文可编辑。",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row {
                    TextButton(
                        onClick = {
                            val image =
                                CanvasImage(
                                    "sunset",
                                    accessibilityLabel = "夕阳山景",
                                    anchorOffset = document.text.length / 2,
                                    widthRatio = .3,
                                    aspectRatio = 1.25,
                                )
                            controls.insertImage(image)
                        },
                        enabled = editable,
                    ) {
                        Text("加图")
                    }
                    TextButton({ controls.undo() }, enabled = editable && controls.canUndo) {
                        Text("撤销")
                    }
                    TextButton({ controls.redo() }, enabled = editable && controls.canRedo) {
                        Text("重做")
                    }
                    TextButton({ editable = !editable }) { Text(if (editable) "只读" else "编辑") }
                }
                Row {
                    TextButton({
                        controls.finishEditing()
                        saved = stored
                    }) {
                        Text("保存")
                    }
                    TextButton({ saved?.let { stored = it } }, enabled = saved != null) {
                        Text("恢复")
                    }
                    Text(
                        "${document.images.size} 张图片",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                val bounds = Modifier.fillMaxWidth().weight(1f)
                TextCanvas(
                    document,
                    ::changed,
                    bounds,
                    editable = editable,
                    imageProvider = imageProvider,
                    controls = controls,
                    onImageTap = { selection = it },
                )
            } else Effects()
        }
    }
    val selected = document.images.find { it.id == selection }
    if (selected != null && editable)
        AlertDialog(
            onDismissRequest = { selection = null },
            title = { Text(selected.accessibilityLabel) },
            confirmButton = {
                TextButton({
                    controls.rotateImage(selected.id, selected.rotationDegrees.toFloat() + 15)
                    selection = null
                }) {
                    Text("旋转 15°")
                }
            },
            dismissButton = {
                TextButton({
                    controls.removeImage(selected.id)
                    selection = null
                }) {
                    Text("移除图片")
                }
            },
        )
}

@Composable
private fun Effects() {
    var playback by remember { mutableStateOf(PlaybackState.Playing) }
    var sweep by remember { mutableStateOf(true) }
    val title = remember {
        buildAnnotatedString {
            append("Gradient ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("文字") }
        }
    }
    Row {
        TextButton({
            playback =
                if (playback == PlaybackState.Playing) PlaybackState.Paused
                else PlaybackState.Playing
        }) {
            Text(if (playback == PlaybackState.Playing) "暂停" else "播放")
        }
        TextButton({ playback = PlaybackState.Stopped }) { Text("停止") }
        TextButton({ sweep = !sweep }) { Text(if (sweep) "关闭扫光" else "开启扫光") }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("渐变描边", style = MaterialTheme.typography.labelLarge)
        StyledText(title, style = demoStyle, appearance = TextAppearance(32.sp))
        Text("跑马灯", style = MaterialTheme.typography.labelLarge)
        MarqueeText(marqueeMessage, Modifier.fillMaxWidth(), playback = playback)
        Text("轮播", style = MaterialTheme.typography.labelLarge)
        RotatingText(demoMessages, Modifier.fillMaxWidth(), playback = playback)
        Text("打字机", style = MaterialTheme.typography.labelLarge)
        TypewriterText("Hello 👨‍👩‍👧‍👦，一次显示一个完整字符。", config = TypewriterConfig(6f))
        Text("扫光", style = MaterialTheme.typography.labelLarge)
        Text(
            "Shimmer · 流动高光",
            Modifier.shimmerText(sweep),
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}
