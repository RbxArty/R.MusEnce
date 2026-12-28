package ru.rbarty.ymusence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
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
    var draftSize by androidx.compose.runtime.remember(fontSizePercent) {
        androidx.compose.runtime.mutableFloatStateOf(fontSizePercent.coerceIn(80, 140).toFloat())
    }
    val previewScale = draftSize / 100f
    val choices = listOf(
        "inter" to stringResource(R.string.font_family_inter),
        "modern" to stringResource(R.string.font_family_modern),
        "tempo" to stringResource(R.string.font_family_tempo),
        "sakura" to stringResource(R.string.font_family_sakura),
        "jellybean" to stringResource(R.string.font_family_jellybean),
        "8bit" to stringResource(R.string.font_family_8bit),
        "mainframe" to stringResource(R.string.font_family_mainframe),
        "journal" to stringResource(R.string.font_family_journal),
        "headbang" to stringResource(R.string.font_family_headbang),
        "serif" to stringResource(R.string.font_family_serif),
        "yandex_music" to stringResource(R.string.font_family_yandex_music)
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
                            Modifier.weight(if (rowChoices.size == 1) 2f else 1f).clip(RoundedCornerShape(12.dp))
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
                            Text(if (id == "8bit") "Aa 12" else "Aa Бб 123", color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = appFontFamily(id), fontSize = if (id == "8bit") 13.sp else 18.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .35f), RoundedCornerShape(18.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.typography_size), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${draftSize.toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SizeStepButton("−", enabled = draftSize > 80f) {
                    draftSize = (draftSize - 5f).coerceAtLeast(80f)
                    onFontSizeChanged(draftSize.toInt())
                }
                CustomTextSizeSlider(
                    value = draftSize,
                    onValueChange = {
                        draftSize = it
                        onFontSizeChanged(it.toInt())
                    },
                    modifier = Modifier.weight(1f)
                )
                SizeStepButton("+", enabled = draftSize < 140f) {
                    draftSize = (draftSize + 5f).coerceAtMost(140f)
                    onFontSizeChanged(draftSize.toInt())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("80%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                Text("140%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            }
            Text(
                stringResource(R.string.typography_preview_title),
                fontFamily = appFontFamily(selectedFontId),
                fontSize = 18.sp * previewScale,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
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
        TextButton(
            onClick = { draftSize = 100f; onFontSelected("inter"); onFontSizeChanged(100) },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(stringResource(R.string.typography_reset))
        }
    }
}


@Composable
private fun CustomTextSizeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceVariant
    val dot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
    BoxWithConstraints(modifier.height(58.dp)) {
        val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
        Canvas(
            Modifier.fillMaxWidth().height(58.dp)
                .pointerInput(widthPx) {
                    detectTapGestures { point ->
                        val fraction = (point.x / size.width).coerceIn(0f, 1f)
                        onValueChange((80f + fraction * 60f).let { (it / 5f).toInt() * 5f }.coerceIn(80f, 140f))
                    }
                }
                .pointerInput(widthPx) {
                    detectDragGestures { change, _ ->
                        val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        onValueChange((80f + fraction * 60f).let { (it / 5f).toInt() * 5f }.coerceIn(80f, 140f))
                        change.consume()
                    }
                }
        ) {
            val centerY = size.height / 2f
            val trackHeight = 16.dp.toPx()
            val thumbWidth = 10.dp.toPx()
            val thumbHeight = 54.dp.toPx()
            val fraction = ((value - 80f) / 60f).coerceIn(0f, 1f)
            val thumbX = size.width * fraction
            drawRoundRect(
                color = inactive,
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
            )
            drawRoundRect(
                color = active,
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = androidx.compose.ui.geometry.Size(thumbX.coerceAtLeast(trackHeight / 2f), trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
            )
            for (step in 0..12) {
                val x = size.width * step / 12f
                drawCircle(
                    color = if (step <= ((value - 80f) / 5f).toInt()) inactive else active,
                    radius = 3.dp.toPx(),
                    center = Offset(x, centerY)
                )
            }
            drawRoundRect(
                color = active,
                topLeft = Offset((thumbX - thumbWidth / 2f).coerceIn(0f, size.width - thumbWidth), centerY - thumbHeight / 2f),
                size = androidx.compose.ui.geometry.Size(thumbWidth, thumbHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(thumbWidth / 2f)
            )
        }
    }
}

@Composable
private fun SizeStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .4f), fontSize = 20.sp)
    }
}
