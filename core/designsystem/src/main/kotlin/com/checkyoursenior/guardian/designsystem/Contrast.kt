package com.checkyoursenior.guardian.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

const val TEXT_MINIMUM_RATIO: Double = 4.5

const val NON_TEXT_MINIMUM_RATIO: Double = 3.0

fun relativeLuminance(color: Color): Double =
    LUMINANCE_RED * expand(color.red) +
        LUMINANCE_GREEN * expand(color.green) +
        LUMINANCE_BLUE * expand(color.blue)

fun contrastRatio(a: Color, b: Color): Double {
    val first = relativeLuminance(a)
    val second = relativeLuminance(b)
    val lighter = maxOf(first, second)
    val darker = minOf(first, second)
    return (lighter + CONTRAST_OFFSET) / (darker + CONTRAST_OFFSET)
}

private fun expand(channel: Float): Double {
    val value = channel.toDouble()
    return if (value <= SRGB_LINEAR_THRESHOLD) {
        value / SRGB_LINEAR_DIVISOR
    } else {
        ((value + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_EXPONENT)
    }
}

private const val LUMINANCE_RED = 0.2126
private const val LUMINANCE_GREEN = 0.7152
private const val LUMINANCE_BLUE = 0.0722

private const val CONTRAST_OFFSET = 0.05

private const val SRGB_LINEAR_THRESHOLD = 0.03928
private const val SRGB_LINEAR_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_EXPONENT = 2.4
