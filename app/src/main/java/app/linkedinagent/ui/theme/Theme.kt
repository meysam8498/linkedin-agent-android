package app.linkedinagent.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BrandBlue = Color(0xFF0A66C2)
private val BrandBlueDark = Color(0xFF004182)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E7F9),
    onPrimaryContainer = BrandBlueDark,
    secondary = Color(0xFF3D5A73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3ECF4),
    onSecondaryContainer = Color(0xFF172A3A),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF171B1F),
    surface = Color.White,
    onSurface = Color(0xFF171B1F),
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = Color(0xFF44515C),
    error = Color(0xFFB3261E),
    onError = Color.White,
    outline = Color(0xFF71808D),
    outlineVariant = Color(0xFFC9D3DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FC1F2),
    onPrimary = Color(0xFF00294B),
    primaryContainer = Color(0xFF0B3F6B),
    onPrimaryContainer = Color(0xFFD6E7F9),
    secondary = Color(0xFFB4C8D9),
    onSecondary = Color(0xFF1F3240),
    secondaryContainer = Color(0xFF33475A),
    onSecondaryContainer = Color(0xFFD6E7F9),
    background = Color(0xFF101417),
    onBackground = Color(0xFFE3E6E9),
    surface = Color(0xFF171C20),
    onSurface = Color(0xFFE3E6E9),
    surfaceVariant = Color(0xFF26303A),
    onSurfaceVariant = Color(0xFFBCC8D2),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    outline = Color(0xFF8B98A3),
    outlineVariant = Color(0xFF3E4A55),
)

@Composable
fun LinkedInAgentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
