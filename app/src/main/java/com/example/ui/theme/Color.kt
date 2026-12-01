package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Telemetry Lab Palette
val DarkBackground = Color(0xFF090F17)
val DarkSurface = Color(0xFF0E1621)
val DarkSurfaceContainer = Color(0xFF131E2D)
val DarkSurfaceContainerHigh = Color(0xFF1A283B)
val DarkOutline = Color(0xFF283A52)
val DarkOutlineVariant = Color(0xFF1E2D40)

val CyanPrimaryDark = Color(0xFF22D3EE)
val OnCyanDark = Color(0xFF04222B)
val CyanContainerDark = Color(0xFF0C3644)
val OnCyanContainerDark = Color(0xFFA5F3FC)

val EmeraldSecondaryDark = Color(0xFF34D399)
val OnEmeraldDark = Color(0xFF04261B)
val EmeraldContainerDark = Color(0xFF0D3829)
val OnEmeraldContainerDark = Color(0xFFA7F3D0)

val AmberTertiaryDark = Color(0xFFFBBF24)
val OnAmberDark = Color(0xFF2B1C00)
val AmberContainerDark = Color(0xFF3F2B04)
val OnAmberContainerDark = Color(0xFFFDE68A)

val CoralErrorDark = Color(0xFFFB7185)
val OnCoralErrorDark = Color(0xFF380510)
val CoralContainerDark = Color(0xFF4C0D1B)
val OnCoralContainerDark = Color(0xFFFFCDD5)

val DarkOnSurface = Color(0xFFE6EEF8)
val DarkOnSurfaceVariant = Color(0xFF8DA2BC)

// Light Lab Porcelain Palette
val LightBackground = Color(0xFFF3F7FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceContainer = Color(0xFFEAF1F8)
val LightSurfaceContainerHigh = Color(0xFFDFEAFA)
val LightOutline = Color(0xFFBAC9DC)
val LightOutlineVariant = Color(0xFFD6E1EE)

val CyanPrimaryLight = Color(0xFF0284C7)
val OnCyanLight = Color(0xFFFFFFFF)
val CyanContainerLight = Color(0xFFD6F1FF)
val OnCyanContainerLight = Color(0xFF04344D)

val EmeraldSecondaryLight = Color(0xFF059669)
val OnEmeraldLight = Color(0xFFFFFFFF)
val EmeraldContainerLight = Color(0xFFD1FAE5)
val OnEmeraldContainerLight = Color(0xFF064E3B)

val AmberTertiaryLight = Color(0xFFD97706)
val OnAmberLight = Color(0xFFFFFFFF)
val AmberContainerLight = Color(0xFFFEF3C7)
val OnAmberContainerLight = Color(0xFF451A03)

val CoralErrorLight = Color(0xFFE11D48)
val OnCoralErrorLight = Color(0xFFFFFFFF)
val CoralContainerLight = Color(0xFFFFE4E6)
val OnCoralContainerLight = Color(0xFF4C0519)

val LightOnSurface = Color(0xFF0F1B2B)
val LightOnSurfaceVariant = Color(0xFF4B617A)

// Distinct telemetry trace palette for 5 flex channels & 3 IMU axes
object TelemetryColors {
    val FlexThumb = Color(0xFF22D3EE)   // Electric Cyan
    val FlexIndex = Color(0xFF34D399)   // Emerald
    val FlexMiddle = Color(0xFFFBBF24)  // Amber
    val FlexRing = Color(0xFFA78BFA)    // Violet
    val FlexPinky = Color(0xFFFB7185)   // Coral

    val FlexChannels = listOf(FlexThumb, FlexIndex, FlexMiddle, FlexRing, FlexPinky)

    val AxisX = Color(0xFFFB7185)       // Coral Red
    val AxisY = Color(0xFF34D399)       // Emerald Green
    val AxisZ = Color(0xFF38BDF8)       // Sky Blue
}
