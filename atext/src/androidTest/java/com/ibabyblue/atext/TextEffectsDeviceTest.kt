package com.ibabyblue.atext

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.*
import com.ibabyblue.atext.canvas.*
import com.ibabyblue.atext.compose.*
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TextEffectsDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun outlineAndGradientRenderInCompose() {
        compose.setContent {
            StyledText(
                "MMMM",
                Modifier.testTag("label"),
                TextStyle(
                    TextBrush.Gradient(AndroidColor.RED, AndroidColor.BLUE),
                    TextOutline(TextBrush.Solid(AndroidColor.GREEN), 2f),
                ),
                TextAppearance(34.sp),
            )
        }
        val pixels = compose.onNodeWithTag("label").captureToImage().toPixelMap()
        var red = 0
        var green = 0
        var blue = 0
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            val c = pixels[x, y]
            if (c.green > .8f && c.red < .2f) green++
            if (c.red > c.blue + .2f) red++
            if (c.blue > c.red + .2f) blue++
        }
        assertTrue("red=$red green=$green blue=$blue", red > 20 && green > 20 && blue > 20)
    }

    @Test
    fun composingInputDefersReplacementAndHistoryRoundTrips() {
        val image = CanvasImage("mountain", anchorOffset = 2)
        val initial = CanvasDocument("abc", listOf(image))
        val state = CanvasEditor(initial)
        state.input(TextFieldValue("你abc", TextRange(1), TextRange(0, 1)))
        assertEquals(initial, state.document)
        val external = CanvasDocument("external", listOf(image))
        state.external(external)
        state.input(state.field.copy(composition = null))
        assertEquals(external, state.document)
        state.input(TextFieldValue("！external"))
        assertEquals(3, state.document.images.single().anchorOffset)
        state.undo()
        assertEquals(external, state.document)
        state.redo()
        assertEquals(state.document, CanvasDocument.fromJson(state.document.toJson()))
    }

    @Test
    fun editingUsesComposeSemanticsAndRetainsImageCache() {
        val image = CanvasImage("image")
        var document by mutableStateOf(CanvasDocument("Hello", listOf(image)))
        var loads = 0
        val provider: (String) -> android.graphics.drawable.Drawable? = {
            loads++
            null
        }
        compose.setContent {
            TextCanvas(
                document,
                { document = it },
                Modifier.size(260.dp, 300.dp),
                imageProvider = provider,
            )
        }
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement("updated 中文")
        compose.runOnIdle {
            assertEquals("updated 中文", document.text)
            assertEquals(1, loads)
        }
    }

    @Test
    fun twoFingerRotationCommitsOnceAndUndoRestoresPose() {
        val initial =
            CanvasDocument(
                "text ".repeat(75),
                listOf(
                    CanvasImage(
                        "shape",
                        accessibilityLabel = "shape",
                        widthRatio = .5,
                        xRatio = .15,
                        yOffset = .1,
                    )
                ),
            )
        var document by mutableStateOf(initial)
        lateinit var controls: TextCanvasControls
        var changes = 0
        compose.setContent {
            controls = rememberTextCanvasControls()
            TextCanvas(
                document,
                {
                    document = it
                    changes++
                },
                Modifier.size(300.dp, 400.dp),
                controls = controls,
            )
        }
        val image = compose.onNodeWithContentDescription("shape")
        image.performTouchInput {
            down(0, center - Offset(22f, 0f))
            down(1, center + Offset(22f, 0f))
            updatePointerTo(0, center - Offset(18f, 16f))
            updatePointerTo(1, center + Offset(18f, 16f))
            move()
            cancel()
        }
        compose.runOnIdle { assertEquals(0, changes) }
        image.performTouchInput {
            down(0, center - Offset(22f, 0f))
            down(1, center + Offset(22f, 0f))
            updatePointerTo(0, center - Offset(18f, 16f))
            updatePointerTo(1, center + Offset(18f, 16f))
            move()
            up(1)
            up(0)
        }
        compose.runOnIdle {
            assertEquals(1, changes)
            assertTrue(abs(document.images.single().rotationDegrees) > 20)
            controls.undo()
            assertEquals(initial, document)
        }
    }

    @Test
    fun longPressMovesImageAndReadOnlyKeepsPlacement() {
        val original =
            CanvasDocument(
                "word ".repeat(80),
                listOf(CanvasImage("x", accessibilityLabel = "picture", widthRatio = .3)),
            )
        var doc by mutableStateOf(original)
        var editable by mutableStateOf(true)
        var updates = 0
        compose.setContent {
            TextCanvas(
                doc,
                {
                    doc = it
                    updates++
                },
                Modifier.size(280.dp, 360.dp),
                editable = editable,
            )
        }
        val picture = compose.onNodeWithContentDescription("picture")
        picture.performTouchInput {
            down(center)
            advanceEventTime(550)
            moveBy(Offset(24f, 20f))
            up()
        }
        compose.runOnIdle {
            assertEquals(1, updates)
            assertTrue(doc.images.single().xRatio > original.images.single().xRatio)
            editable = false
        }
        picture.performTouchInput {
            down(center)
            advanceEventTime(550)
            moveBy(Offset(20f, 15f))
            up()
        }
        compose.runOnIdle { assertEquals(1, updates) }
    }

    @Composable
    private fun FocusedWindow(content: @Composable () -> Unit) {
        val host = LocalWindowInfo.current
        val window =
            remember(host) {
                object : WindowInfo by host {
                    override val isWindowFocused = true
                }
            }
        CompositionLocalProvider(LocalWindowInfo provides window, content = content)
    }

    @Test
    fun rotatorPausesResumesAndStops() {
        var state by mutableStateOf(PlaybackState.Playing)
        var settled = -1
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FocusedWindow {
                RotatingText(
                    listOf("one", "two"),
                    config = RotatorConfig(200, 100),
                    playback = state,
                    onSettled = { i, _ -> settled = i },
                )
            }
        }
        compose.mainClock.advanceTimeBy(370)
        compose.onNodeWithText("two").assertExists()
        compose.runOnIdle {
            assertEquals(1, settled)
            state = PlaybackState.Paused
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("two").assertExists()
        compose.runOnIdle { state = PlaybackState.Stopped }
        compose.mainClock.advanceTimeBy(64)
        compose.onNodeWithText("one").assertExists()
    }

    @Test
    fun typewriterRevealsWholeGraphemes() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FocusedWindow {
                TypewriterText(AnnotatedString("A👨‍👩‍👧‍👦B"), config = TypewriterConfig(10f))
            }
        }
        repeat(30) {
            if (compose.onAllNodesWithText("A👨‍👩‍👧‍👦").fetchSemanticsNodes().isEmpty())
                compose.mainClock.advanceTimeByFrame()
        }
        assertTrue(
            compose.onRoot().printToString(),
            compose.onAllNodesWithText("A👨‍👩‍👧‍👦").fetchSemanticsNodes().isNotEmpty(),
        )
        compose.mainClock.advanceTimeBy(240)
        compose.onNodeWithText("A👨‍👩‍👧‍👦B").assertExists()
    }
}
