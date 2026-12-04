package com.disisot.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.disisot.app.R
import com.disisot.app.ui.theme.DanceTheme
import com.disisot.app.ui.theme.Sizes
import com.disisot.app.ui.theme.Spacing

/** Logotipo de texto: "Dance" con el punto en color de marca. */
@Composable
fun Wordmark(text: String, modifier: Modifier = Modifier) {
    val brand = DanceTheme.colors.brandText
    Text(
        text = buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = brand)) { append(".") }
        },
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

/** Etiqueta corta en mayúsculas sobre un título. */
@Composable
fun Kicker(text: String, modifier: Modifier = Modifier) {
    Text(
        // Del idioma de la configuración (observable): se actualiza si cambia el idioma del sistema.
        text = text.uppercase(LocalConfiguration.current.locales[0]),
        style = MaterialTheme.typography.labelMedium,
        color = DanceTheme.colors.brandText,
        modifier = modifier,
    )
}

/** Botón principal: relleno de marca, alto generoso para usarlo a distancia. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.xl),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.buttonHeight),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Botón de texto con flecha hacia atrás ("← Lecciones"). */
@Composable
fun BackTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = Spacing.sm),
        modifier = modifier.heightIn(min = Sizes.touchTarget),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_back),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
    }
}

/** Barra superior simple: contenido a la izquierda y a la derecha, sin fondo. */
@Composable
fun TopRow(
    modifier: Modifier = Modifier,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        start()
        Spacer(Modifier.weight(1f))
        end()
    }
}

/** true en horizontal o en pantallas anchas (tableta, televisor). */
fun BoxWithConstraintsScope.isWideLayout(): Boolean =
    (maxWidth > maxHeight && maxWidth >= 600.dp) || maxWidth >= 840.dp

/** Margen lateral según el ancho disponible. */
fun BoxWithConstraintsScope.horizontalMargin(): Dp =
    if (maxWidth >= 840.dp) Spacing.screenWide else Spacing.screen

@Composable
fun AdaptiveBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) = BoxWithConstraints(modifier = modifier, content = content)
