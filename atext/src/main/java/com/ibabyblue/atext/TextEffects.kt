package com.ibabyblue.atext

enum class PlaybackState {
    Playing,
    Paused,
    Stopped,
}

data class RotatorConfig(val intervalMillis: Long = 3000, val transitionMillis: Long = 350)

data class MarqueeConfig(
    val speedDpPerSecond: Float = 30f,
    val spacingDp: Float = 24f,
    val initialDelayMillis: Long = 1000,
)

data class TypewriterConfig(val charactersPerSecond: Float = 20f, val initialDelayMillis: Long = 0)
