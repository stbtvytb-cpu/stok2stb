package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.AppSettings
import com.example.data.GradientPreset
import com.example.data.ThemeMode
import java.io.File

private val DarkColorScheme = darkColorScheme(
    primary = DarkMintPrimary,
    onPrimary = DarkOnMintPrimary,
    primaryContainer = DarkForestContainer,
    onPrimaryContainer = DarkOnForestContainer,
    secondary = DarkAmberSecondary,
    onSecondary = DarkOnAmberSecondary,
    secondaryContainer = DarkAmberContainer,
    onSecondaryContainer = DarkOnAmberContainer,
    tertiary = DarkEmeraldTertiary,
    onTertiary = DarkOnEmeraldTertiary,
    tertiaryContainer = DarkEmeraldContainer,
    onTertiaryContainer = DarkOnEmeraldContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkAlertRed,
    onError = DarkOnAlertRed,
    errorContainer = DarkAlertRedContainer,
    onErrorContainer = DarkOnAlertRedContainer,
)

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = OnForestPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = OnSagePrimaryContainer,
    secondary = TerracottaSecondary,
    onSecondary = OnTerracottaSecondary,
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = OnWarmAmberContainer,
    tertiary = EmeraldTertiary,
    onTertiary = OnEmeraldTertiary,
    tertiaryContainer = MintTertiaryContainer,
    onTertiaryContainer = OnMintTertiaryContainer,
    background = WarmBackground,
    onBackground = InkOnSurface,
    surface = WarmSurface,
    onSurface = InkOnSurface,
    surfaceVariant = WarmSurfaceContainer,
    onSurfaceVariant = MutedOnSurfaceVariant,
    surfaceContainerLow = WarmSurfaceContainerLow,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    outline = WarmOutline,
    outlineVariant = SoftOutlineVariant,
    error = AlertRed,
    onError = OnAlertRed,
    errorContainer = AlertRedContainer,
    onErrorContainer = OnAlertRedContainer,
)

private val FluentLightColorScheme = lightColorScheme(
    primary = FluentLightPrimary,
    onPrimary = FluentLightOnPrimary,
    primaryContainer = FluentLightPrimaryContainer,
    onPrimaryContainer = FluentLightOnPrimaryContainer,
    secondary = FluentLightSecondary,
    onSecondary = FluentLightOnSecondary,
    secondaryContainer = FluentLightSecondaryContainer,
    onSecondaryContainer = FluentLightOnSecondaryContainer,
    tertiary = FluentLightTertiary,
    onTertiary = FluentLightOnTertiary,
    tertiaryContainer = FluentLightTertiaryContainer,
    onTertiaryContainer = FluentLightOnTertiaryContainer,
    background = FluentLightBackground,
    onBackground = FluentLightOnSurface,
    surface = FluentLightSurface,
    onSurface = FluentLightOnSurface,
    surfaceVariant = FluentLightSurfaceContainer,
    onSurfaceVariant = FluentLightOnSurfaceVariant,
    surfaceContainerLow = FluentLightSurfaceContainerLow,
    surfaceContainer = FluentLightSurfaceContainer,
    surfaceContainerHigh = FluentLightSurfaceContainerHigh,
    outline = FluentLightOutline,
    outlineVariant = FluentLightOutlineVariant,
    error = AlertRed,
    onError = OnAlertRed,
    errorContainer = AlertRedContainer,
    onErrorContainer = OnAlertRedContainer,
)

private val FluentDarkColorScheme = darkColorScheme(
    primary = FluentDarkPrimary,
    onPrimary = FluentDarkOnPrimary,
    primaryContainer = FluentDarkPrimaryContainer,
    onPrimaryContainer = FluentDarkOnPrimaryContainer,
    secondary = FluentDarkSecondary,
    onSecondary = FluentDarkOnSecondary,
    secondaryContainer = FluentDarkSecondaryContainer,
    onSecondaryContainer = FluentDarkOnSecondaryContainer,
    tertiary = FluentDarkTertiary,
    onTertiary = FluentDarkOnTertiary,
    tertiaryContainer = FluentDarkTertiaryContainer,
    onTertiaryContainer = FluentDarkOnTertiaryContainer,
    background = FluentDarkBackground,
    onBackground = FluentDarkOnSurface,
    surface = FluentDarkSurface,
    onSurface = FluentDarkOnSurface,
    surfaceVariant = FluentDarkSurfaceContainer,
    onSurfaceVariant = FluentDarkOnSurfaceVariant,
    surfaceContainerLow = FluentDarkSurfaceContainerLow,
    surfaceContainer = FluentDarkSurfaceContainer,
    surfaceContainerHigh = FluentDarkSurfaceContainerHigh,
    outline = FluentDarkOutline,
    outlineVariant = FluentDarkOutlineVariant,
    error = DarkAlertRed,
    onError = DarkOnAlertRed,
    errorContainer = DarkAlertRedContainer,
    onErrorContainer = DarkOnAlertRedContainer,
)

val StokKuShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

val FluentShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

val LocalFluentDesignEnabled = staticCompositionLocalOf { false }

@Composable
fun fluentCardBorder(selected: Boolean = false): BorderStroke? {
    if (!LocalFluentDesignEnabled.current) return null
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isLight -> Color(0x1F000000)
        else -> Color(0x36FFFFFF)
    }
    return BorderStroke(width = if (selected) 1.5.dp else 1.dp, color = borderColor)
}

@Composable
fun fluentHairlineDividerColor(): Color {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return if (isLight) Color(0x1E000000) else Color(0x2EFFFFFF)
}

@Composable
fun StokKuTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    gradientPreset: GradientPreset = GradientPreset.EMERALD_PINE,
    dynamicColor: Boolean = false,
    fluentDesign: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> {
            if (fluentDesign) {
                if (useDynamic) {
                    dynamicLightColorScheme(context).copy(
                        background = FluentLightBackground,
                        surface = FluentLightSurface,
                        surfaceContainerLow = FluentLightSurfaceContainerLow,
                        surfaceContainer = FluentLightSurfaceContainer,
                        surfaceContainerHigh = FluentLightSurfaceContainerHigh,
                        onBackground = FluentLightOnSurface,
                        onSurface = FluentLightOnSurface,
                        onSurfaceVariant = FluentLightOnSurfaceVariant,
                        outlineVariant = FluentLightOutlineVariant,
                    )
                } else {
                    FluentLightColorScheme
                }
            } else if (useDynamic) {
                dynamicLightColorScheme(context).copy(
                    background = WarmBackground,
                    surface = WarmSurface,
                    onBackground = InkOnSurface,
                    onSurface = InkOnSurface,
                    onSurfaceVariant = MutedOnSurfaceVariant,
                )
            } else {
                LightColorScheme
            }
        }

        ThemeMode.DARK -> {
            if (fluentDesign) {
                if (useDynamic) {
                    dynamicDarkColorScheme(context).copy(
                        background = FluentDarkBackground,
                        surface = FluentDarkSurface,
                        surfaceContainerLow = FluentDarkSurfaceContainerLow,
                        surfaceContainer = FluentDarkSurfaceContainer,
                        surfaceContainerHigh = FluentDarkSurfaceContainerHigh,
                        onBackground = FluentDarkOnSurface,
                        onSurface = FluentDarkOnSurface,
                        onSurfaceVariant = FluentDarkOnSurfaceVariant,
                        outlineVariant = FluentDarkOutlineVariant,
                    )
                } else {
                    FluentDarkColorScheme
                }
            } else if (useDynamic) {
                dynamicDarkColorScheme(context).copy(
                    background = DarkBackground,
                    surface = DarkSurface,
                    onBackground = DarkOnSurface,
                    onSurface = DarkOnSurface,
                    onSurfaceVariant = DarkOnSurfaceVariant,
                )
            } else {
                DarkColorScheme
            }
        }

        ThemeMode.GRADIENT -> when (gradientPreset) {
            GradientPreset.EMERALD_PINE -> DarkColorScheme.copy(
                primary = if (fluentDesign) Color(0xFF7BE5C8) else Color(0xFF8CE6C3),
                onPrimary = Color(0xFF012418),
                primaryContainer = Color(0xFF1A4B3C),
                onPrimaryContainer = Color(0xFFD6FAEB),
                background = Color(0xFF0A1D17),
                onBackground = Color(0xFFFFFFFF),
                surface = Color(0xFF13221D),
                onSurface = Color(0xFFFFFFFF),
                onSurfaceVariant = Color(0xFFE4EFEA),
                surfaceContainerLow = Color(0xFF12211C).copy(alpha = if (fluentDesign) 0.74f else 0.89f),
                surfaceContainer = Color(0xFF182A24).copy(alpha = if (fluentDesign) 0.80f else 0.92f),
                surfaceContainerHigh = Color(0xFF1F352E),
                surfaceVariant = Color(0xFF182A24),
                outline = Color(0xFFA0B3AA),
                outlineVariant = if (fluentDesign) Color(0x47FFFFFF) else Color(0xFF53665E),
            )

            GradientPreset.OCEAN_INDIGO -> DarkColorScheme.copy(
                primary = if (fluentDesign) Color(0xFF74C9FF) else Color(0xFF8FD6FF),
                onPrimary = Color(0xFF00263B),
                primaryContainer = Color(0xFF174463),
                onPrimaryContainer = Color(0xFFD7F0FF),
                secondary = Color(0xFFFFC196),
                onSecondary = Color(0xFF471F00),
                secondaryContainer = Color(0xFF5F3315),
                onSecondaryContainer = Color(0xFFFFE4D1),
                background = Color(0xFF0A1424),
                onBackground = Color(0xFFFFFFFF),
                surface = Color(0xFF111D2D),
                onSurface = Color(0xFFFFFFFF),
                onSurfaceVariant = Color(0xFFE0EBF6),
                surfaceContainerLow = Color(0xFF101B2A).copy(alpha = if (fluentDesign) 0.74f else 0.89f),
                surfaceContainer = Color(0xFF162436).copy(alpha = if (fluentDesign) 0.80f else 0.92f),
                surfaceContainerHigh = Color(0xFF1E2F45),
                surfaceVariant = Color(0xFF162436),
                outline = Color(0xFF99ACC2),
                outlineVariant = if (fluentDesign) Color(0x47FFFFFF) else Color(0xFF4C6076),
            )

            GradientPreset.WARM_SUNSET -> DarkColorScheme.copy(
                primary = if (fluentDesign) Color(0xFFFFB285) else Color(0xFFFFB98F),
                onPrimary = Color(0xFF451900),
                primaryContainer = Color(0xFF5E2D21),
                onPrimaryContainer = Color(0xFFFFE1D0),
                secondary = Color(0xFFFFCF86),
                onSecondary = Color(0xFF3E2200),
                secondaryContainer = Color(0xFF593613),
                onSecondaryContainer = Color(0xFFFFE7C4),
                tertiary = Color(0xFF8BE5BC),
                onTertiary = Color(0xFF003521),
                background = Color(0xFF1C101B),
                onBackground = Color(0xFFFFFFFF),
                surface = Color(0xFF23161B),
                onSurface = Color(0xFFFFFFFF),
                onSurfaceVariant = Color(0xFFF3E4E0),
                surfaceContainerLow = Color(0xFF22161A).copy(alpha = if (fluentDesign) 0.74f else 0.89f),
                surfaceContainer = Color(0xFF2C1D22).copy(alpha = if (fluentDesign) 0.80f else 0.92f),
                surfaceContainerHigh = Color(0xFF36242A),
                surfaceVariant = Color(0xFF2C1D22),
                outline = Color(0xFFBBA4A1),
                outlineVariant = if (fluentDesign) Color(0x47FFFFFF) else Color(0xFF6B5453),
            )
        }

        ThemeMode.IMAGE -> DarkColorScheme.copy(
            primary = if (fluentDesign) Color(0xFF72C8FF) else Color(0xFF8EE8C5),
            onPrimary = if (fluentDesign) Color(0xFF00243C) else Color(0xFF012418),
            primaryContainer = if (fluentDesign) Color(0xFF14466B) else Color(0xFF1B4B3C),
            onPrimaryContainer = Color(0xFFE0F4FF),
            background = Color(0xFF0B110E),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF141C18),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFFEAF2EE),
            surfaceContainerLow = Color(0xFF131A17).copy(alpha = if (fluentDesign) 0.74f else 0.90f),
            surfaceContainer = Color(0xFF19221E).copy(alpha = if (fluentDesign) 0.81f else 0.93f),
            surfaceContainerHigh = Color(0xFF212C27),
            surfaceVariant = Color(0xFF19221E),
            outline = Color(0xFFA8B5AE),
            outlineVariant = if (fluentDesign) Color(0x4DFFFFFF) else Color(0xFF5A6A62),
        )
    }

    CompositionLocalProvider(LocalFluentDesignEnabled provides fluentDesign) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = if (fluentDesign) FluentShapes else StokKuShapes,
            content = content,
        )
    }
}

fun gradientColorsFor(preset: GradientPreset): List<Color> = when (preset) {
    GradientPreset.EMERALD_PINE -> listOf(
        Color(0xFF0A1D17),
        Color(0xFF143C2E),
        Color(0xFF1C2C26),
        Color(0xFF0E1714),
    )

    GradientPreset.OCEAN_INDIGO -> listOf(
        Color(0xFF0A1424),
        Color(0xFF12364F),
        Color(0xFF1D2948),
        Color(0xFF0D131F),
    )

    GradientPreset.WARM_SUNSET -> listOf(
        Color(0xFF1C101B),
        Color(0xFF42211D),
        Color(0xFF2B2228),
        Color(0xFF141115),
    )
}

fun gradientGlowColorFor(preset: GradientPreset): Color = when (preset) {
    GradientPreset.EMERALD_PINE -> Color(0xFF3CB389)
    GradientPreset.OCEAN_INDIGO -> Color(0xFF4BA3D9)
    GradientPreset.WARM_SUNSET -> Color(0xFFE08B55)
}

@Composable
fun ThemeBackdropBox(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val isFluent = settings.isFluentDesignActive

    Box(modifier = modifier.fillMaxSize()) {
        when (settings.themeMode) {
            ThemeMode.LIGHT -> {
                val baseModifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                Box(
                    modifier = if (isFluent) {
                        baseModifier.background(
                            Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                                    Color.Transparent,
                                ),
                                center = Offset(900f, 180f),
                                radius = 1100f,
                            )
                        )
                    } else {
                        baseModifier
                    },
                )
            }

            ThemeMode.DARK -> {
                val baseModifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                Box(
                    modifier = if (isFluent) {
                        baseModifier.background(
                            Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    Color.Transparent,
                                ),
                                center = Offset(900f, 180f),
                                radius = 1050f,
                            )
                        )
                    } else {
                        baseModifier
                    },
                )
            }

            ThemeMode.GRADIENT -> {
                val baseColors = gradientColorsFor(settings.gradientPreset)
                val glowColor = gradientGlowColorFor(settings.gradientPreset)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.linearGradient(
                                colors = baseColors,
                                start = Offset(0f, 0f),
                                end = Offset(1100f, 1900f),
                            ),
                        )
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = if (isFluent) 0.30f else 0.22f),
                                    Color.Transparent,
                                ),
                                center = Offset(850f, 220f),
                                radius = 950f,
                            ),
                        )
                        .background(Color(0xFF060B09).copy(alpha = if (isFluent) 0.10f else 0.14f)),
                )
            }

            ThemeMode.IMAGE -> {
                val customFile = settings.customBackgroundImagePath
                    .takeIf { it.isNotBlank() }
                    ?.let { File(it) }
                    ?.takeIf { it.exists() }

                val previewPainter = if (isInspection) {
                    painterResource(R.drawable.img_theme_bg)
                } else {
                    null
                }

                val imageModel = if (customFile != null) {
                    ImageRequest.Builder(context)
                        .data(customFile)
                        .setParameter("bg_version", settings.customBackgroundVersion)
                        .crossfade(true)
                        .build()
                } else {
                    R.drawable.img_theme_bg
                }

                AsyncImage(
                    model = imageModel,
                    contentDescription = null,
                    placeholder = previewPainter,
                    error = painterResource(R.drawable.img_theme_bg),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF080E0B).copy(alpha = if (isFluent) 0.52f else 0.56f),
                                    Color(0xFF080E0B).copy(alpha = if (isFluent) 0.64f else 0.68f),
                                ),
                            ),
                        ),
                )
            }
        }

        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}
