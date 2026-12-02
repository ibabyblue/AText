package com.ibabyblue.atext.example

import android.graphics.*
import android.graphics.drawable.Drawable
import com.ibabyblue.atext.*
import com.ibabyblue.atext.canvas.*

internal val demoStyle =
    TextStyle(
        TextBrush.Gradient(0xff086058.toInt(), 0xff2679aa.toInt()),
        TextOutline(TextBrush.Solid(0xffd0ece3.toInt()), 1.5f),
    )
internal val demoMessages =
    listOf<CharSequence>("文字轮播", "长短不同的消息会根据文本自动调整高度。\n第二行也参与切换。", "Ready for the next message.")
internal const val marqueeMessage = "一段连续滚动的消息  ·  Jetpack Compose  ·  AText"
internal const val paragraph =
    "在文字中摆放一张图片。长按后可以移动它，也可以用双指旋转。文字会沿着倾斜的边缘重新排列。\n\nFloating images keep their position relative to the text. Try editing this paragraph, moving a picture, and saving your layout. 👨‍👩‍👧‍👦\n\n"

internal fun demoDocument() =
    CanvasDocument(
        paragraph.repeat(5),
        listOf(
            CanvasImage(
                "lake",
                accessibilityLabel = "青色山景",
                xRatio = .08,
                yOffset = .08,
                widthRatio = .38,
                aspectRatio = 1.25,
                rotationDegrees = -12.0,
            ),
            CanvasImage(
                "sunset",
                accessibilityLabel = "夕阳山景",
                anchorOffset = 200,
                xRatio = .55,
                widthRatio = .35,
                aspectRatio = 1.25,
                rotationDegrees = 15.0,
            ),
        ),
    )

internal val imageProvider: (String) -> Drawable? = { key -> Landscape(key == "sunset") }

private class Landscape(private val sunset: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ridge =
        Path().apply {
            moveTo(0f, 244f)
            lineTo(120f, 64f)
            lineTo(248f, 244f)
            close()
        }
    private val hill =
        Path().apply {
            moveTo(72f, 256f)
            lineTo(245f, 110f)
            lineTo(320f, 204f)
            lineTo(320f, 256f)
            close()
        }

    override fun getIntrinsicWidth() = 320

    override fun getIntrinsicHeight() = 256

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 320f, bounds.height() / 256f)
        canvas.drawColor(if (sunset) 0xffef8a45.toInt() else 0xff269e9f.toInt())
        paint.color = 0xffffdc65.toInt()
        canvas.drawCircle(250f, 65f, 30f, paint)
        paint.color = 0xffe1ede7.toInt()
        canvas.drawPath(ridge, paint)
        paint.color = 0xff536f9c.toInt()
        canvas.drawPath(hill, paint)
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Deprecated in Android") override fun getOpacity() = PixelFormat.OPAQUE
}
