package com.thedonmoose.farra.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.thedonmoose.farra.R

@Immutable
data class FarraTypography(
    val wordmark: TextStyle,
    val modelCode: TextStyle,
    val panelTitle: TextStyle,
    val heading: TextStyle,
    val label: TextStyle,
    val body: TextStyle,
    val note: TextStyle,
    val value: TextStyle,
    val control: TextStyle,
    val keyLegend: TextStyle,
    val keyMono: TextStyle,
)

private const val NO_LIGATURES = "liga 0, calt 0"

private val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

private val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private val Sans = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium)
private val Mono = TextStyle(
    fontFamily = JetBrainsMono,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = NO_LIGATURES,
)

val FieldDeckTypography = FarraTypography(
    wordmark = Mono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.12.em),
    modelCode = Mono.copy(fontSize = 10.sp, letterSpacing = 0.06.em),
    panelTitle = Mono.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.em),
    heading = Sans.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    label = Sans.copy(fontSize = 14.sp, lineHeight = 18.sp),
    body = Sans.copy(fontSize = 12.sp, lineHeight = 16.sp),
    note = Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
    value = Mono.copy(fontSize = 12.sp, lineHeight = 16.sp),
    control = Mono.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em),
    keyLegend = Sans.copy(fontWeight = FontWeight.Bold),
    keyMono = Mono.copy(fontWeight = FontWeight.Bold),
)
