package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElementZapperControlBar(
    host: String,
    selectedSelector: String?,
    selectedLabel: String?,
    canExpandParent: Boolean,
    hiddenCount: Int,
    onWidenSelection: () -> Unit,
    onHideSelected: () -> Unit,
    onUndoLastHide: () -> Unit,
    onClearAllHidden: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Surface(
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("element_zapper_bar"),
        shape = RoundedCornerShape(18.dp),
        color = appTheme.surface.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.45f)),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TouchApp,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedSelector.isNullOrBlank()) {
                                "Tap an element on ${host.ifBlank { "this page" }}"
                            } else {
                                "Selected ${selectedLabel?.ifBlank { "element" } ?: "element"}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("zapper_status_text")
                        )
                        Text(
                            text = selectedSelector?.takeIf { it.isNotBlank() }
                                ?: "Use Widen to expand selection • $hiddenCount hidden rule${if (hiddenCount == 1) "" else "s"}",
                            fontSize = 11.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (hiddenCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = appTheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$hiddenCount hidden",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BouncyOutlinedButton(
                    onClick = onWidenSelection,
                    enabled = !selectedSelector.isNullOrBlank() && canExpandParent,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("zapper_widen_btn")
                ) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = "Widen selection", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Widen", fontSize = 12.sp)
                }

                BouncyButton(
                    onClick = onHideSelected,
                    enabled = !selectedSelector.isNullOrBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("zapper_hide_btn")
                ) {
                    Icon(Icons.Filled.VisibilityOff, contentDescription = "Hide element", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hide", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                BouncyOutlinedButton(
                    onClick = onUndoLastHide,
                    enabled = hiddenCount > 0,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("zapper_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last hidden rule", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo", fontSize = 12.sp)
                }

                if (hiddenCount > 0) {
                    BouncyTextButton(
                        onClick = onClearAllHidden,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("zapper_clear_btn")
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = "Clear all hidden rules",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }

                BouncyButton(
                    onClick = onDone,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appTheme.primary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("zapper_done_btn")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Finish element zapper", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Done", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
