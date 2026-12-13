package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ReaderAppearanceSettings
import com.example.ui.theme.LocalAppTheme

object ReaderModeJsBuilder {
    fun buildApplyReaderJs(settings: ReaderAppearanceSettings): String {
        val (bgHex, fgHex) = paletteForTheme(settings.theme)
        val fontCss = if (settings.fontFamily == "sans") {
            "system-ui,-apple-system,sans-serif"
        } else {
            "Georgia,'Times New Roman',serif"
        }
        val fontSize = settings.clampedFontSize
        return """
            (function() {
                try {
                    var existing = document.getElementById('browson-reader-root');
                    if (!existing) {
                        var el = document.querySelector('article, main, [role="main"]') || document.body;
                        if (!el) return;
                        var title = (document.title || '').replace(/</g, '&lt;').replace(/>/g, '&gt;');
                        var contentHtml = el.innerHTML;
                        document.body.innerHTML = '<div id="browson-reader-root"><h1 id="browson-reader-title">' + title + '</h1>' + contentHtml + '</div>';
                        document.querySelectorAll('#browson-reader-root nav,#browson-reader-root aside,#browson-reader-root footer,#browson-reader-root script,#browson-reader-root iframe,#browson-reader-root ins').forEach(function(n){ n.remove(); });
                    }
                    var st = document.getElementById('browson-reader-style');
                    if (!st) {
                        st = document.createElement('style');
                        st.id = 'browson-reader-style';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    st.textContent = 'html,body{margin:0!important;padding:0!important;background:$bgHex!important;color:$fgHex!important;}' +
                        '#browson-reader-root{max-width:700px;margin:0 auto;padding:24px 18px 80px;font-family:$fontCss;font-size:${fontSize}px;line-height:1.7;color:$fgHex;background:$bgHex;}' +
                        '#browson-reader-root h1{font-size:${fontSize + 8}px;line-height:1.3;margin:0 0 18px;color:$fgHex;}' +
                        '#browson-reader-root img{max-width:100%;height:auto;border-radius:10px;}' +
                        '#browson-reader-root a{color:#3B82F6;}';
                } catch (e) {}
            })();
        """.trimIndent()
    }

    private fun paletteForTheme(theme: String): Pair<String, String> = when (theme.lowercase()) {
        "sepia" -> "#F4ECD8" to "#3B2F23"
        "dark" -> "#1A1C1E" to "#E2E4E9"
        "amoled" -> "#000000" to "#E5E7EB"
        else -> "#FFFFFF" to "#111827"
    }
}

@Composable
fun ReaderModeBar(
    settings: ReaderAppearanceSettings,
    onUpdateSettings: (ReaderAppearanceSettings) -> Unit,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("reader_mode_bar"),
        shape = RoundedCornerShape(18.dp),
        color = appTheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, appTheme.cardBorder),
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reader Mode",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BouncyIconButton(
                        onClick = {
                            onUpdateSettings(settings.copy(fontSizePx = (settings.clampedFontSize - 2).coerceAtLeast(14)))
                        },
                        modifier = Modifier.size(36.dp).testTag("reader_font_decrease")
                    ) {
                        Icon(Icons.Filled.TextDecrease, contentDescription = "Decrease font size", tint = appTheme.onSurface)
                    }
                    Text(
                        text = "${settings.clampedFontSize}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.primary
                    )
                    BouncyIconButton(
                        onClick = {
                            onUpdateSettings(settings.copy(fontSizePx = (settings.clampedFontSize + 2).coerceAtMost(26)))
                        },
                        modifier = Modifier.size(36.dp).testTag("reader_font_increase")
                    ) {
                        Icon(Icons.Filled.TextIncrease, contentDescription = "Increase font size", tint = appTheme.onSurface)
                    }
                    BouncyIconButton(
                        onClick = onCloseReader,
                        modifier = Modifier.size(36.dp).testTag("reader_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit Reader mode", tint = appTheme.onSurfaceVariant)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "light" to "Light",
                    "sepia" to "Sepia",
                    "dark" to "Dark",
                    "amoled" to "AMOLED"
                ).forEach { (id, label) ->
                    val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.90f)
                    FilterChip(
                        selected = settings.theme == id,
                        onClick = chipBounce.wrap { onUpdateSettings(settings.copy(theme = id)) },
                        interactionSource = chipBounce.interactionSource,
                        modifier = Modifier.bouncyScale(chipBounce),
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
                val fontBounce = rememberBouncyClickAnimation(pressedScale = 0.90f)
                FilterChip(
                    selected = settings.fontFamily == "sans",
                    onClick = fontBounce.wrap {
                        val nextFont = if (settings.fontFamily == "serif") "sans" else "serif"
                        onUpdateSettings(settings.copy(fontFamily = nextFont))
                    },
                    interactionSource = fontBounce.interactionSource,
                    modifier = Modifier.bouncyScale(fontBounce),
                    label = {
                        Text(
                            text = if (settings.fontFamily == "serif") "Serif" else "Sans",
                            fontSize = 11.sp,
                            color = Color.Unspecified
                        )
                    }
                )
            }
        }
    }
}
