# AText

AText provides styled text, animated text and an editable document canvas for Jetpack Compose on Android API 23 and newer.

| Component | Use |
| --- | --- |
| `StyledText` | Gradient fill, outward outline and rich text |
| `Modifier.shimmerText()` | Sweep over the rendered glyphs |
| `RotatingText` | Cycle through variable-height messages |
| `MarqueeText` | Scroll a single line when it overflows |
| `TypewriterText` | Reveal one grapheme at a time |
| `TextCanvas` | Edit text around movable, rotatable pictures |

## Run the example

Open this directory in Android Studio, select `example` and run on Android 6.0 (API 23) or newer. The offline example opens the image canvas in Compose. The text effects page includes playback and shimmer controls.

```sh
./gradlew :example:installDebug
adb shell am start -n com.ibabyblue.atext.example/.MainActivity
```

## Use the library

The example depends on `implementation(project(":atext"))`. To consume the local release from another project, run `./gradlew :atext:publishReleasePublicationToMavenLocal`, add `mavenLocal()` to that project's repositories and declare `implementation("io.github.ibabyblue:atext:0.1.0")`. Java 17 and Android SDK 36 are used to build the repository.

### Text effects

```kotlin
val heading = TextStyle(
    fill = TextBrush.Gradient(Color.MAGENTA, Color.BLUE),
    outline = TextOutline(TextBrush.Solid(Color.WHITE), widthDp = 2f)
)
MarqueeText(
    text = "A long status message",
    modifier = Modifier.fillMaxWidth(),
    style = heading,
    playback = if (playing) PlaybackState.Playing else PlaybackState.Paused,
)
TypewriterText("Hi 👨‍👩‍👧‍👦", config = TypewriterConfig(charactersPerSecond = 12f))
```

Use `android.graphics.Color` for brush colors and `com.ibabyblue.atext.TextStyle` for the effect. Pass a Compose `AnnotatedString` to preserve rich text ranges. Marquee and rotation accept `PlaybackState`. Pausing retains elapsed time, stopping restarts the sequence, and the rotator calls `onSettled` when the next message settles.

### Image canvas

```kotlin
@Composable
fun DocumentEditor(initial: CanvasDocument, pictures: Map<String, Drawable>) {
    var document by remember(initial) { mutableStateOf(initial) }
    val controls = rememberTextCanvasControls()
    val provider: (String) -> Drawable? = remember(pictures) { { key -> pictures[key] } }
    Column {
        Button(onClick = controls::undo, enabled = controls.canUndo) { Text("Undo") }
        TextCanvas(
            document = document,
            onDocumentChange = { document = it },
            controls = controls,
            imageProvider = provider,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}
```

Supply a bounded viewport. Long-press a picture to move it, or place two fingers on it and twist. Adding or lifting a finger rebases gesture deltas. An accepted gesture publishes once on release. Cancellation restores the original pose. The editor supports plain text, composing input, selection, copy/paste, read-only mode and 100 undoable document operations. Identical external assignments preserve history. A replacement during composing input is deferred until composition commits.

`CanvasDocument.toJson()` and `CanvasDocument.fromJson()` use the ITextKit image canvas field names. An image placement has its own ID and resource key. Anchors count UTF-16 units. Position and width are fractions of the usable text width. Rotation is clockwise in degrees. The caller supplies loaded drawables, and `reloadImages()` refreshes them when available. Documents contain geometry and resource keys, so the host can choose how to load pictures and where to save the JSON.

### Rendering and validation

A single Compose text field owns input and selection. A baseline text layout resolves image anchors. Line fragments determine the visual line breaks and gaps, with offset mapping back to the original document. Left-to-right text can flow on both sides of a picture. During a gesture the canvas reuses the text layout and cached images.

```sh
./gradlew :atext:testDebugUnitTest :atext:lintDebug :example:lintDebug
./gradlew :atext:connectedDebugAndroidTest
./gradlew :atext:assembleRelease :example:assembleDebug
```

Device tests cover incremental reflow, bidirectional text, editing and history, gesture commit and cancellation, image caching, text effects and pixel rendering.
