package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Deep Midnight & Soft Charcoal Base Hierarchy
val MidnightBase = Color(0xFF0A0C12)
val MidnightDeep = Color(0xFF0E1119)
val CharcoalSurface = Color(0xFF141824)
val CharcoalElevated = Color(0xFF1B2030)

// Translucent White Crystal Glass Surfaces
val CrystalFillStrong = Color(0x28FFFFFF)    // ~16% white
val CrystalFill = Color(0x18FFFFFF)          // ~9.5% white
val CrystalFillSubtle = Color(0x0EFFFFFF)    // ~5.5% white
val CrystalHighlight = Color(0x38FFFFFF)     // ~22% specular edge
val CrystalBorder = Color(0x36FFFFFF)        // ~21% crisp frosted rim
val CrystalBorderSoft = Color(0x1FFFFFFF)    // ~12% delicate hairline
val CrystalPearl = Color(0xEEF5F7FC)         // Pearl-white floating button fill
val CrystalPearlAlt = Color(0xD8E8EEF9)      // Soft ice-pearl gradient stop
val OnCrystalPearl = Color(0xFF0E121B)       // Crisp obsidian ink on pearl buttons

// Subtle Iridescent Edge Accents (Pale & Refined — Never Harsh Neon)
val IridescentCyan = Color(0xFF9BE8F5)
val IridescentLavender = Color(0xFFCBB8FF)
val IridescentMint = Color(0xFFA8F0D1)
val IridescentPink = Color(0xFFF6C4DB)
val IridescentWarm = Color(0xFFF2DCB0)

// Soft Translucent Semantic Tints
val TintCyan = Color(0x249BE8F5)
val TintLavender = Color(0x28CBB8FF)
val TintMint = Color(0x24A8F0D1)
val TintPink = Color(0x26F6C4DB)
val TintWarm = Color(0x24F2DCB0)

// Typography Contrast Colors (High Readability on Midnight Glass)
val TextPrimary = Color(0xFFF5F7FC)
val TextSecondary = Color(0xFFC2C9DA)
val TextMuted = Color(0xFF8B94AA)

// Backward-compatible semantic aliases mapping existing references to Crystal Glass palette
val ObsidianVoid = MidnightBase
val ObsidianSurface = MidnightDeep
val ObsidianGlass = CrystalFill
val ObsidianElevated = CharcoalElevated
val ObsidianHighlight = CrystalFillStrong
val ObsidianStroke = CrystalBorder
val ObsidianStrokeSubtle = CrystalBorderSoft

val NeonGreen = IridescentMint
val NeonGreenSoft = IridescentCyan
val NeonGreenDim = TintMint
val NeonGreenBorder = Color(0x55A8F0D1)

val ElectricViolet = IridescentLavender
val VioletGlow = Color(0xFFE0D4FF)
val VioletDim = TintLavender
val VioletBorder = Color(0x55CBB8FF)

val StatusAmber = IridescentWarm
val StatusAmberDim = TintWarm
val StatusRose = IridescentPink
val StatusRoseDim = TintPink
val StatusCyan = IridescentCyan
val StatusCyanDim = TintCyan

val OnNeonGreen = OnCrystalPearl
val OnViolet = OnCrystalPearl
