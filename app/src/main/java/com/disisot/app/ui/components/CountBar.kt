package com.disisot.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.ui.theme.Bricolage
import com.disisot.app.ui.theme.DanceTheme

/**
 * La barra de 8 tiempos, elemento propio de la marca: una raya por tiempo, de color en los
 * tiempos con paso y apagada en las pausas. El tiempo 1 usa el color de acento.
 * [activeCount] resalta el tiempo que está sonando (o null).
 */
@Composable
fun CountBar(
    counts: Int,
    stepCounts: Set<Int>,
    modifier: Modifier = Modifier,
    activeCount: Int? = null,
    cellWidth: Dp = 32.dp,
    large: Boolean = false,
) {
    val colors = DanceTheme.colors
    val stepsText = stepCounts.sorted().joinToString(", ")
    val description = pluralStringResource(R.plurals.count_bar_description, counts, counts, stepsText)
    val gap = if (large) 10.dp else 6.dp
    Row(
        modifier = modifier
            .widthIn(max = cellWidth * counts + gap * (counts - 1))
            .fillMaxWidth()
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        for (count in 1..counts) {
            val isStep = count in stepCounts
            val isActive = count == activeCount
            val ruleColor = when {
                count == 1 && isStep -> colors.accent
                isStep -> MaterialTheme.colorScheme.primary
                else -> colors.line
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isActive) 9.dp else 5.dp)
                        .background(ruleColor, RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(if (isActive) 4.dp else 8.dp))
                Text(
                    text = count.toString(),
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall,
                    color = when {
                        isActive -> colors.brandText
                        isStep -> MaterialTheme.colorScheme.onBackground
                        else -> colors.muted
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
