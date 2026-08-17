package com.checkyoursenior.guardian.feature.home

import java.util.Locale

internal fun formatPercent(value: Double, locale: Locale = Locale.getDefault()): String =
    String.format(locale, "%.1f", value)
