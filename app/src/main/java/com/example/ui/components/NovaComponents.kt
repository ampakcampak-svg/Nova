package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CrystalBorder
import com.example.ui.theme.CrystalBorderSoft
import com.example.ui.theme.CrystalFill
import com.example.ui.theme.CrystalFillStrong
import com.example.ui.theme.CrystalHighlight
import com.example.ui.theme.CrystalPearl
import com.example.ui.theme.CrystalPearlAlt
import com.example.ui.theme.IridescentCyan
import com.example.ui.theme.IridescentLavender
import com.example.ui.theme.IridescentMint
import com.example.ui.theme.IridescentPink
import com.example.ui.theme.IridescentWarm
import com.example.ui.theme.MidnightBase
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.OnCrystalPearl
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Shared delicate iridescent border gradient (pale cyan, lavender, soft pink, mint).
 */
fun iridescentBorderBrush(alpha: Float = 0.42f): Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = (alpha + 0.16f).coerceAtMost(0.65f)),
        IridescentCyan.copy(alpha = alpha),
        IridescentLavender.copy(alpha = alpha),
        IridescentPink.copy(alpha = alpha * 0.9f),
        IridescentMint.copy(alpha = alpha)
    )
)

/**
 * Deep midnight / soft charcoal backdrop with subtle, lightweight crystal light pools.
 */
@Composable
fun Modifier.obsidianBackdrop(): Modifier = this
    .background(
        Brush.verticalGradient(
            colors = listOf(
                MidnightBase,
                MidnightDeep,
                Color(0xFF0E121B)
            )
        )
    )
    .drawBehind {
        // Pale cyan atmospheric mist top-left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(IridescentCyan.copy(alpha = 0.11f), Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.08f),
                radius = size.width * 0.85f
            )
        )
        // Soft lavender diffusion top-right
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(IridescentLavender.copy(alpha = 0.13f), Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.18f),
                radius = size.width * 0.78f
            )
        )
        // Delicate pale pink glow mid-right
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(IridescentPink.copy(alpha = 0.07f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.62f),
                radius = size.width * 0.72f
            )
        )
        // Subtle mint reflection bottom-left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(IridescentMint.copy(alpha = 0.09f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.88f),
                radius = size.width * 0.75f
            )
        )
    }

/**
 * Frosted translucent white crystal-glass panel with subtle specular inner highlight and thin rim.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    borderColor: Color = CrystalBorder,
    accentGlow: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    useIridescentBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "glass_scale"
    )

    val fillBrush = if (accentGlow != null) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.13f),
                accentGlow.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.06f)
            ),
            start = Offset(0f, 0f),
            end = Offset(700f, 900f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.065f),
                Color.White.copy(alpha = 0.045f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 800f)
        )
    }

    val rimBrush = if (useIridescentBorder) {
        iridescentBorderBrush(alpha = 0.36f)
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.34f),
                borderColor.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    }

    val baseMod = modifier
        .scale(scale)
        .shadow(
            elevation = if (onClick != null) 10.dp else 6.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.38f),
            spotColor = (accentGlow ?: IridescentLavender).copy(alpha = 0.14f)
        )
        .clip(shape)
        .background(brush = fillBrush, shape = shape)
        .drawBehind {
            // Delicate top-edge crystal reflection sheen
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.28f
                )
            )
        }
        .border(width = 0.9.dp, brush = rimBrush, shape = shape)
        .let {
            if (onClick != null) {
                it.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                    onClick = onClick
                )
            } else it
        }
        .padding(contentPadding)

    Column(modifier = baseMod, content = content)
}

/**
 * Signature floating pearl-white crystal button with subtle iridescent edge glow & press spring.
 */
@Composable
fun CrystalPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 50.dp,
    cornerRadius: Dp = 26.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "crystal_btn_scale"
    )
    val bgAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.42f,
        animationSpec = tween(180),
        label = "crystal_btn_alpha"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(height)
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = shape,
                ambientColor = IridescentCyan.copy(alpha = 0.22f),
                spotColor = IridescentLavender.copy(alpha = 0.26f)
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f * bgAlpha),
                        CrystalPearl.copy(alpha = 0.90f * bgAlpha),
                        CrystalPearlAlt.copy(alpha = 0.88f * bgAlpha)
                    )
                ),
                shape = shape
            )
            .drawBehind {
                // Soft inner pearl highlight along top edge
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f * bgAlpha),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.45f
                    )
                )
            }
            .border(
                width = 1.2.dp,
                brush = iridescentBorderBrush(alpha = if (enabled) 0.58f else 0.20f),
                shape = shape
            )
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interactionSource,
                indication = ripple(color = OnCrystalPearl.copy(alpha = 0.14f)),
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = OnCrystalPearl,
                strokeWidth = 2.dp
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

/**
 * Frosted translucent secondary crystal button with crisp white ink & delicate iridescent edge.
 */
@Composable
fun CrystalSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    cornerRadius: Dp = 24.dp,
    accent: Color = Color.White,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "crystal_sec_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(height)
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
                        accent.copy(alpha = if (enabled) 0.08f else 0.03f)
                    )
                ),
                shape = shape
            )
            .border(
                width = 0.9.dp,
                color = accent.copy(alpha = if (enabled) 0.34f else 0.12f),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.22f)),
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/**
 * Floating circular pearl-white crystal AI action button with subtle rotating iridescent halo.
 */
@Composable
fun FloatingCrystalAiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp
) {
    val transition = rememberInfiniteTransition(label = "ai_halo")
    val haloRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_rot"
    )
    val haloScale by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_pulse"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "ai_press"
    )

    Box(
        modifier = modifier
            .size(size + 14.dp)
            .scale(pressScale),
        contentAlignment = Alignment.Center
    ) {
        // Subtle animated iridescent halo ring
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(haloScale)
                .rotate(haloRotation)
        ) {
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        IridescentCyan.copy(alpha = 0.65f),
                        IridescentLavender.copy(alpha = 0.65f),
                        IridescentPink.copy(alpha = 0.55f),
                        IridescentMint.copy(alpha = 0.65f),
                        IridescentCyan.copy(alpha = 0.65f)
                    )
                ),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                radius = (this.size.minDimension / 2f) - 2.dp.toPx()
            )
        }
        // Pearl-white floating crystal disc
        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = IridescentCyan.copy(alpha = 0.30f),
                    spotColor = IridescentLavender.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White,
                            CrystalPearl,
                            CrystalPearlAlt
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = OnCrystalPearl.copy(alpha = 0.14f)),
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Open AI Command Center",
                tint = OnCrystalPearl,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Refined frosted status pill with gentle translucent tint.
 */
@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color = color.copy(alpha = 0.14f),
    modifier: Modifier = Modifier,
    dot: Boolean = true
) {
    val animatedColor by animateColorAsState(color, animationSpec = tween(220), label = "pill_color")
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(0.75.dp, animatedColor.copy(alpha = 0.36f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dot) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(animatedColor)
            )
        }
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = animatedColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact frosted KPI tile with soft luminous icon gem.
 */
@Composable
fun KpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        accentGlow = accent,
        onClick = onClick,
        contentPadding = if (compact) 12.dp else 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 28.dp else 34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(0.75.dp, accent.copy(alpha = 0.38f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(if (compact) 15.dp else 17.dp)
                )
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.height(if (compact) 6.dp else 14.dp))
        Text(
            text = value,
            style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Smoothly expanding and collapsing crystal panel.
 */
@Composable
fun ExpandableCrystalPanel(
    title: String,
    subtitle: String? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = IridescentLavender,
    content: @Composable ColumnScope.() -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "expand_chevron"
    )
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow)),
        cornerRadius = 20.dp,
        accentGlow = if (expanded) accent else null,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary,
                    modifier = Modifier.rotate(rotation)
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                content = content
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(0.7.dp, CrystalBorderSoft, RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun NovaScreenTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("back_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CrystalFill)
                        .border(0.8.dp, CrystalBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun OfflineBanner(isOnline: Boolean) {
    AnimatedVisibility(
        visible = !isOnline,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
    ) {
        Surface(
            color = IridescentWarm.copy(alpha = 0.14f),
            border = BorderStroke(0.8.dp, IridescentWarm.copy(alpha = 0.42f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = "Offline status",
                    tint = IridescentWarm,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.offline_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = IridescentWarm
                )
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    description: String,
    accent: Color = IridescentLavender,
    action: @Composable (() -> Unit)? = null
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlow = accent,
        useIridescentBorder = true,
        contentPadding = 24.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.9.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(4.dp))
                action()
            }
        }
    }
}

@Composable
fun PhaseNoticeBanner(text: String, accent: Color = IridescentLavender) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
fun CrystalIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(CrystalFillStrong.copy(alpha = 0.48f))
                .border(0.8.dp, CrystalHighlight.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun CrystalTypingDots() {
    val transition = rememberInfiniteTransition(label = "crystal_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_phase"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        val colors = listOf(IridescentCyan, IridescentLavender, IridescentMint)
        colors.forEachIndexed { idx, col ->
            val distance = kotlin.math.abs(phase - (idx + 0.5f))
            val alpha = (1f - (distance * 0.5f)).coerceIn(0.28f, 1f)
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(col.copy(alpha = alpha))
            )
        }
    }
}
