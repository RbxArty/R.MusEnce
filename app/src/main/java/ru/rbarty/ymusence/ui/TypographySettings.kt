package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.res.stringResource
import ru.rbarty.ymusence.R

@Composable
internal fun TypographySettingsScreen(
    selectedFontId: String,
    fontSizePercent: Int,
    onFontSelected: (String) -> Unit,
    onFontSizeChanged: (Int) -> Unit
) {
    var draftSize by androidx.compose.runtime.remember(fontSizePercent) { androidx.compose.runtime.mutableStateOf(fontSizePercent.toFloat()) }
    val previewScale = draftSize / 100f
    val choices = listOf(
        "inter" to stringResource(R.string.font_family_inter),
        "manrope" to stringResource(R.string.font_family_manrope),
        "rubik" to stringResource(R.string.font_family_rubik),
        "onest" to stringResource(R.string.font_family_onest),
        "nunito" to stringResource(R.string.font_family_nunito),
        "ibm_plex_sans" to stringResource(R.string.font_family_ibm_plex_sans),
        "serif" to stringResource(R.string.font_family_serif),
        "monospace" to stringResource(R.string.font_family_monospace)
    )
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .35f), RoundedCornerShape(18.dp))
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.typography_family), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            choices.chunked(2).forEach { rowChoices ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    rowChoices.forEach { (id, label) ->
                        val selected = selectedFontId == id
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
                                .border(
                                    if (selected) 1.5.dp else .7.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = .35f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onFontSelected(id) }
                                .padding(horizontal = 10.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(label, fontFamily = appFontFamily(id), color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text("Aa Бб 123", color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = appFontFamily(id), fontSize = 17.sp)
                        }
                    }
                    if (rowChoices.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .35f), RoundedCornerShape(18.dp))
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.typography_size), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                Text("${draftSize.toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            val next = (draftSize.toInt() - 5).coerceAtLeast(80)
                            draftSize = next.toFloat()
                            onFontSizeChanged(next)
                        },
                    contentAlignment = Alignment.Center
                ) { Text("−", color = MaterialTheme.colorScheme.onSurface, fontSize = 23.sp) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.typography_preview_title),
                        fontFamily = appFontFamily(selectedFontId),
                        fontSize = 18.sp * previewScale,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        "80%                                      140%",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 9.sp
                    )
                }
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            val next = (draftSize.toInt() + 5).coerceAtMost(140)
                            draftSize = next.toFloat()
                            onFontSizeChanged(next)
                        },
                    contentAlignment = Alignment.Center
                ) { Text("+", color = MaterialTheme.colorScheme.onSurface, fontSize = 23.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(80, 90, 100, 110, 120, 130, 140).forEach { size ->
                    val selected = draftSize.toInt() == size
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
                            .clickable {
                                draftSize = size.toFloat()
                                onFontSizeChanged(size)
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            size.toString(),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .35f), RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(stringResource(R.string.typography_preview), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            ProvideTextStyle(TextStyle(fontFamily = appFontFamily(selectedFontId))) {
                Text(stringResource(R.string.typography_preview_title), color = MaterialTheme.colorScheme.onSurface, fontSize = 22.sp * previewScale, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.typography_preview_track), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp * previewScale, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.typography_preview_artist), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp * previewScale)
                Text("Aa Bb Cc · Аа Бб Вв · 0123456789", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp * previewScale)
            }
        }
        TextButton(onClick = { draftSize = 100f; onFontSelected("inter"); onFontSizeChanged(100) }, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.typography_reset))
        }
    }
}
