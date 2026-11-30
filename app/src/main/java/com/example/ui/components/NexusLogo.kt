package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class NexusLogoVariant {
    HORIZONTAL,
    VERTICAL,
    COMPACT
}

/**
 * Logotipo oficial de NE><US AI basado en el boceto enmarcado del usuario:
 * Un recuadro rectangular estilizado con borde limpio que encierra N, E, >, <, U, S.
 */
@Composable
fun NexusFramedLogo(
    modifier: Modifier = Modifier,
    variant: NexusLogoVariant = NexusLogoVariant.HORIZONTAL,
    showAiTag: Boolean = true,
    borderColor: Color = MaterialTheme.colorScheme.primary,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null
) {
    val clickableModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    when (variant) {
        NexusLogoVariant.VERTICAL -> {
            NexusVerticalBoxLogo(
                modifier = clickableModifier,
                borderColor = borderColor,
                textColor = textColor,
                accentColor = accentColor,
                showAiTag = showAiTag
            )
        }
        NexusLogoVariant.COMPACT -> {
            NexusCompactBoxLogo(
                modifier = clickableModifier,
                borderColor = borderColor,
                textColor = textColor,
                accentColor = accentColor
            )
        }
        NexusLogoVariant.HORIZONTAL -> {
            NexusHorizontalBoxLogo(
                modifier = clickableModifier,
                borderColor = borderColor,
                textColor = textColor,
                accentColor = accentColor,
                showAiTag = showAiTag
            )
        }
    }
}

@Composable
private fun NexusHorizontalBoxLogo(
    modifier: Modifier = Modifier,
    borderColor: Color,
    textColor: Color,
    accentColor: Color,
    showAiTag: Boolean
) {
    Row(
        modifier = modifier
            .semantics { contentDescription = "Logotipo enmarcado NE><US AI" }
            .testTag("nexus_framed_logo_horizontal"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Enclosing rectangular box
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accentColor.copy(alpha = 0.08f),
            border = BorderStroke(2.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "NE",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = textColor
                )
                // Chevrons > < forming the iconic convergence
                Text(
                    text = "><",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = accentColor
                )
                Text(
                    text = "US",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = textColor
                )
            }
        }

        if (showAiTag) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Text(
                    text = "AI",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Réplica vertical idéntica al boceto dibujado a mano en la tira de papel:
 * [ N / E / > / < / U / S ]
 */
@Composable
private fun NexusVerticalBoxLogo(
    modifier: Modifier = Modifier,
    borderColor: Color,
    textColor: Color,
    accentColor: Color,
    showAiTag: Boolean
) {
    Column(
        modifier = modifier
            .semantics { contentDescription = "Logotipo vertical enmarcado NE><US" }
            .testTag("nexus_framed_logo_vertical"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = accentColor.copy(alpha = 0.08f),
            border = BorderStroke(2.5.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val letterStyle = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 20.sp
                )
                Text(text = "N", style = letterStyle, color = textColor)
                Text(text = "E", style = letterStyle, color = textColor)
                Text(text = ">", style = letterStyle, color = accentColor)
                Text(text = "<", style = letterStyle, color = accentColor)
                Text(text = "U", style = letterStyle, color = textColor)
                Text(text = "S", style = letterStyle, color = textColor)
            }
        }

        if (showAiTag) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Text(
                    text = "AI",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun NexusCompactBoxLogo(
    modifier: Modifier = Modifier,
    borderColor: Color,
    textColor: Color,
    accentColor: Color
) {
    Surface(
        modifier = modifier
            .semantics { contentDescription = "Insignia compacta NE><US" }
            .testTag("nexus_framed_logo_compact"),
        shape = RoundedCornerShape(6.dp),
        color = accentColor.copy(alpha = 0.10f),
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = "NE",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                ),
                color = textColor
            )
            Text(
                text = "><",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                ),
                color = accentColor
            )
            Text(
                text = "US",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                ),
                color = textColor
            )
        }
    }
}
