package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalAppTheme

@Composable
fun TopAddressBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    defaultSearchEngine: String = "Google",
    httpsOnlyMode: Boolean = true,
    onVoiceSearchClick: () -> Unit = {},
    onQrScanClick: () -> Unit = {}
) {
    val appTheme = LocalAppTheme.current

    TopSearchBar(
        query = query,
        onQueryChange = onQueryChange,
        onSubmitUrl = onSubmit,
        modifier = modifier,
        placeholderText = stringResource(R.string.search_hint),
        defaultSearchEngine = defaultSearchEngine,
        httpsOnlyMode = httpsOnlyMode,
        allowSearchQueries = true,
        inputTestTag = "address_bar_input",
        goButtonTestTag = "address_bar_go_btn",
        trailingIdleContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onVoiceSearchClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("address_bar_voice_btn")
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (appTheme.isAmoled) Color(0xFF251A08)
                        else if (appTheme.isDark) Color(0xFF382915)
                        else Color(0xFFFEF3C7),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.action_voice_search),
                                tint = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onQrScanClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("address_bar_qr_btn")
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (appTheme.isAmoled) Color(0xFF091F2C)
                        else if (appTheme.isDark) Color(0xFF162F44)
                        else Color(0xFFE0F2FE),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.action_scan_qr),
                                tint = if (appTheme.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    )
}
