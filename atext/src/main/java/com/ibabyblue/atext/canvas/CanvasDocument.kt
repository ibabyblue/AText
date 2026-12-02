package com.ibabyblue.atext.canvas

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Persistent geometry uses UTF-16 offsets and fractions of the usable text width, as on iOS. */
data class CanvasImage(
    val resourceKey: String,
    val id: String = UUID.randomUUID().toString(),
    val accessibilityLabel: String = "Image",
    val anchorOffset: Int = 0,
    val xRatio: Double = .25,
    val yOffset: Double = 0.0,
    val widthRatio: Double = .4,
    val aspectRatio: Double = 1.0,
    val rotationDegrees: Double = 0.0,
)

data class CanvasDocument(val text: String = "", val images: List<CanvasImage> = emptyList()) {
    fun toJson(): String {
        val items = JSONArray()
        for (image in images) items.put(
            JSONObject().apply {
                put("id", image.id)
                put("resourceKey", image.resourceKey)
                put("accessibilityLabel", image.accessibilityLabel)
                put("anchorOffset", image.anchorOffset)
                put("xRatio", image.xRatio)
                put("yOffset", image.yOffset)
                put("widthRatio", image.widthRatio)
                put("aspectRatio", image.aspectRatio)
                put("rotationDegrees", image.rotationDegrees)
            }
        )
        return JSONObject().put("text", text).put("images", items).toString()
    }

    companion object {
        /**
         * Reads the same JSON field names as ITextCanvasDocument. Invalid required fields throw
         * JSONException.
         */
        fun fromJson(json: String): CanvasDocument {
            val root = JSONObject(json)
            val items = root.getJSONArray("images")
            return CanvasDocument(
                root.getString("text"),
                List(items.length()) { index ->
                        val obj = items.getJSONObject(index)
                        CanvasImage(
                            obj.getString("resourceKey"),
                            obj.getString("id"),
                            obj.optString("accessibilityLabel", "Image"),
                            obj.optInt("anchorOffset"),
                            obj.optDouble("xRatio", .25),
                            obj.optDouble("yOffset", 0.0),
                            obj.optDouble("widthRatio", .4),
                            obj.optDouble("aspectRatio", 1.0),
                            obj.optDouble("rotationDegrees", 0.0),
                        )
                    }
                    .distinctBy { it.id },
            )
        }
    }
}

enum class CanvasWrapping {
    RotatedRectangle,
    BoundingBox,
}

data class CanvasConfig(
    val textSizeSp: Float = 17f,
    val textColor: Int? = null,
    val typeface: android.graphics.Typeface = android.graphics.Typeface.DEFAULT,
    val alignment: android.text.Layout.Alignment = android.text.Layout.Alignment.ALIGN_NORMAL,
    val insetDp: Float = 12f,
    val imageSpacingDp: Float = 6f,
    val wrapping: CanvasWrapping = CanvasWrapping.RotatedRectangle,
    val longPressMillis: Long = 350,
    val allowsImageOverlap: Boolean = false,
)

internal class DocumentHistory(private val limit: Int = 100) {
    private val undo = ArrayDeque<CanvasDocument>()
    private val redo = ArrayDeque<CanvasDocument>()
    val canUndo
        get() = undo.isNotEmpty()

    val canRedo
        get() = redo.isNotEmpty()

    fun record(previous: CanvasDocument) {
        if (undo.size == limit) undo.removeFirst()
        undo.addLast(previous)
        redo.clear()
    }

    fun undo(current: CanvasDocument): CanvasDocument? = transfer(current, undo, redo)

    fun redo(current: CanvasDocument): CanvasDocument? = transfer(current, redo, undo)

    fun clear() {
        undo.clear()
        redo.clear()
    }

    private fun transfer(
        current: CanvasDocument,
        from: ArrayDeque<CanvasDocument>,
        to: ArrayDeque<CanvasDocument>,
    ): CanvasDocument? {
        val next = from.removeLastOrNull() ?: return null
        to.addLast(current)
        return next
    }
}

internal fun CanvasImage.afterEdit(start: Int, removed: Int, added: Int): CanvasImage {
    val offset =
        when {
            anchorOffset < start -> anchorOffset
            anchorOffset >= start + removed -> anchorOffset + added - removed
            else -> start + added
        }
    return if (offset == anchorOffset) this else copy(anchorOffset = offset)
}
