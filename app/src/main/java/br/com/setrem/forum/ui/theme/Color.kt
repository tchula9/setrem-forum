package br.com.setrem.forum.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Azul institucional SETREM — base da identidade. */
val SetremBlue = Color(0xFF0B3D91)

/** Acento verde-água discreto (usado no "Útil" e em detalhes da marca). */
val SetremTeal = Color(0xFF00796B)

internal val LightColors = lightColorScheme(
    primary = SetremBlue,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE5F8),
    onPrimaryContainer = Color(0xFF082C6B),
    inversePrimary = Color(0xFFA8C4FF),
    secondary = Color(0xFF4A5A75),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E8F1),
    onSecondaryContainer = Color(0xFF1B2638),
    tertiary = SetremTeal,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEFEA),
    onTertiaryContainer = Color(0xFF00423A),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F1419),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1419),
    surfaceVariant = Color(0xFFEFF3F4),
    onSurfaceVariant = Color(0xFF536471),
    surfaceTint = SetremBlue,
    inverseSurface = Color(0xFF1C2733),
    inverseOnSurface = Color(0xFFE7ECF0),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE7E9),
    onErrorContainer = Color(0xFF7A1219),
    outline = Color(0xFF8B98A5),
    outlineVariant = Color(0xFFE1E8ED),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE6EBEE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9F9),
    surfaceContainer = Color(0xFFF2F5F7),
    surfaceContainerHigh = Color(0xFFECF0F2),
    surfaceContainerHighest = Color(0xFFE6EBEE),
)

/** Escuro "dim": azul-ardósia em vez de preto puro, mais confortável para leitura longa. */
internal val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C4FF),
    onPrimary = Color(0xFF062A66),
    primaryContainer = Color(0xFF1F4C9C),
    onPrimaryContainer = Color(0xFFDCE5F8),
    inversePrimary = SetremBlue,
    secondary = Color(0xFFB9C6DC),
    onSecondary = Color(0xFF23324A),
    secondaryContainer = Color(0xFF2B3A52),
    onSecondaryContainer = Color(0xFFDCE4F2),
    tertiary = Color(0xFF5FD3C3),
    onTertiary = Color(0xFF003731),
    tertiaryContainer = Color(0xFF0F4F47),
    onTertiaryContainer = Color(0xFFC4F1EA),
    background = Color(0xFF141C26),
    onBackground = Color(0xFFE7ECF0),
    surface = Color(0xFF141C26),
    onSurface = Color(0xFFE7ECF0),
    surfaceVariant = Color(0xFF1E2A36),
    onSurfaceVariant = Color(0xFF8B98A5),
    surfaceTint = Color(0xFFA8C4FF),
    inverseSurface = Color(0xFFE7ECF0),
    inverseOnSurface = Color(0xFF141C26),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5F0B0B),
    errorContainer = Color(0xFF7A1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF5B6B7B),
    outlineVariant = Color(0xFF2C3A48),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2A3746),
    surfaceDim = Color(0xFF0F161E),
    surfaceContainerLowest = Color(0xFF0F161E),
    surfaceContainerLow = Color(0xFF18222D),
    surfaceContainer = Color(0xFF1B2531),
    surfaceContainerHigh = Color(0xFF222E3B),
    surfaceContainerHighest = Color(0xFF2A3746),
)

/** Cores semânticas que o esquema Material não cobre. */
@Immutable
data class ForumExtraColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val like: Color,
    val saved: Color,
    val warning: Color,
    val unreadBackground: Color,
    val bannerBackground: Color,
    val onBanner: Color,
)

internal val LightExtra = ForumExtraColors(
    success = Color(0xFF1E7B34),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDDF3E2),
    onSuccessContainer = Color(0xFF0E4A1E),
    like = SetremTeal,
    saved = SetremBlue,
    warning = Color(0xFFB25E00),
    unreadBackground = Color(0xFFEEF3FC),
    bannerBackground = Color(0xFFFFF4D6),
    onBanner = Color(0xFF5C4300),
)

internal val DarkExtra = ForumExtraColors(
    success = Color(0xFF5CC97A),
    onSuccess = Color(0xFF0A2E15),
    successContainer = Color(0xFF173B24),
    onSuccessContainer = Color(0xFFBDEBC9),
    like = Color(0xFF5FD3C3),
    saved = Color(0xFFA8C4FF),
    warning = Color(0xFFF2B84B),
    unreadBackground = Color(0xFF1A2840),
    bannerBackground = Color(0xFF3A2F12),
    onBanner = Color(0xFFFFE3A3),
)

/** Paleta dos avatares: todas com contraste AA para iniciais brancas em negrito. */
internal val AvatarPalette = listOf(
    Color(0xFF0B3D91), // azul SETREM
    Color(0xFF00695C), // verde-água escuro
    Color(0xFF6A1B9A), // roxo
    Color(0xFFAD1457), // framboesa
    Color(0xFFC62828), // vermelho
    Color(0xFF2E7D32), // verde
    Color(0xFF37474F), // grafite
    Color(0xFF4527A0), // índigo
    Color(0xFF8D4E00), // âmbar queimado
    Color(0xFF00838F), // ciano
)
