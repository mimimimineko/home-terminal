package io.github.mimimimineko.luma.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

private val ink = Color(0xFF10262E)

/** 設定と配置の画面で使う色と書体。表示側のテーマには影響しない。 */
@Composable
fun AppChrome(content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.kaku() = copy(fontFamily = Fonts.kaku)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = ink, onPrimary = Color.White,
            secondaryContainer = ink, onSecondaryContainer = Color.White,
            surface = Color(0xFFEDF3F4), onSurface = ink, onSurfaceVariant = Color(0xFF3A545D),
            surfaceContainerHighest = Color(0xFFDCE6E8), background = Color(0xFFEDF3F4), onBackground = ink,
            outline = Color(0xFF3A545D), error = Color(0xFFB3380A),
        ),
        typography = Typography(
            headlineSmall = base.headlineSmall.kaku(), titleLarge = base.titleLarge.kaku(), titleMedium = base.titleMedium.kaku(),
            bodyLarge = base.bodyLarge.kaku(), bodyMedium = base.bodyMedium.kaku(), bodySmall = base.bodySmall.kaku(),
            labelLarge = base.labelLarge.kaku(), labelMedium = base.labelMedium.kaku(),
        ),
        content = content,
    )
}
