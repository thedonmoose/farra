package com.thedonmoose.farra.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

@Immutable
data class CapTone(val top: Color, val bottom: Color) {
    companion object {
        fun from(base: Color, lift: Float = 0.018f, drop: Float = 0.14f): CapTone = CapTone(
            top = lerp(base, Color.White, lift),
            bottom = lerp(base, Color.Black, drop),
        )
    }
}

@Immutable
data class FarraColors(
    val chassis: Color,
    val bar: CapTone,
    val panel: Color,
    val well: Color,
    val recess: Color,
    val plate: Color,
    val plateRim: Color,
    val keycap: CapTone,
    val modCap: CapTone,
    val quietCap: CapTone,
    val accentCap: CapTone,
    val accentCapShadow: Color,
    val faderCap: CapTone,
    val capShadow: Color,
    val bevel: Color,
    val quietBevel: Color,
    val border: Color,
    val hairline: Color,
    val ink: Color,
    val inkMod: Color,
    val inkDim: Color,
    val inkFaint: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerInk: Color,
    val ledOff: Color,
    val scrim: Color,
    val schematicPadRim: Color,
    val schematicPadSelected: Color,
    val schematicModifier: Color,
    val schematicModifierSelected: Color,
)

val FieldDeckColors = FarraColors(
    chassis = Color(0xFF141517),
    bar = CapTone(top = Color(0xFF1B1D21), bottom = Color(0xFF141518)),
    panel = Color(0xFF191B1F),
    well = Color(0xFF1C1E22),
    recess = Color(0xFF0D0E10),
    plate = Color(0xFF23262C),
    plateRim = Color(0x2BFFFFFF),
    keycap = CapTone.from(Color(0xFF24272C)),
    modCap = CapTone.from(Color(0xFF1E2025)),
    quietCap = CapTone.from(Color(0xFF1A1C20)),
    accentCap = CapTone.from(Color(0xFFFF5500), lift = 0.1f, drop = 0.15f),
    accentCapShadow = Color(0xFF662000),
    faderCap = CapTone.from(Color(0xFFECEAE4), lift = 0f, drop = 0.24f),
    capShadow = Color(0xFF0A0B0D),
    bevel = Color(0x21FFFFFF),
    quietBevel = Color(0x12FFFFFF),
    border = Color(0x14FFFFFF),
    hairline = Color(0x0FFFFFFF),
    ink = Color(0xFFECEAE4),
    inkMod = Color(0xFFB7BAC2),
    inkDim = Color(0xFF8A8E96),
    inkFaint = Color(0xFF585C64),
    accent = Color(0xFFFF5500),
    onAccent = Color(0xFF111214),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444),
    dangerInk = Color(0xFFFCA5A5),
    ledOff = Color(0xFF3A3E46),
    scrim = Color(0xC70A0B0D),
    schematicPadRim = Color(0xFF4A4F58),
    schematicPadSelected = Color(0xFF46271A),
    schematicModifier = Color(0xFF2C2F35),
    schematicModifierSelected = Color(0xFF676C76),
)
