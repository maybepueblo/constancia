package com.constancia.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.constancia.app.R

/** Nunito (licencia OFL, ver licenses/). Redondeada, como la roca. */
private val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private fun TextStyle.nunito(weight: FontWeight) = copy(fontFamily = Nunito, fontWeight = weight)

/** Tamaños de Material 3; cambia la letra y el peso: títulos rotundos, texto ligero. */
val ConstanciaTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.nunito(FontWeight.ExtraBold),
        displayMedium = displayMedium.nunito(FontWeight.ExtraBold),
        displaySmall = displaySmall.nunito(FontWeight.ExtraBold),
        headlineLarge = headlineLarge.nunito(FontWeight.ExtraBold),
        headlineMedium = headlineMedium.nunito(FontWeight.ExtraBold),
        headlineSmall = headlineSmall.nunito(FontWeight.ExtraBold),
        titleLarge = titleLarge.nunito(FontWeight.ExtraBold),
        titleMedium = titleMedium.nunito(FontWeight.Bold),
        titleSmall = titleSmall.nunito(FontWeight.Bold),
        bodyLarge = bodyLarge.nunito(FontWeight.Normal),
        bodyMedium = bodyMedium.nunito(FontWeight.Normal),
        bodySmall = bodySmall.nunito(FontWeight.Normal),
        labelLarge = labelLarge.nunito(FontWeight.Bold),
        labelMedium = labelMedium.nunito(FontWeight.SemiBold),
        labelSmall = labelSmall.nunito(FontWeight.SemiBold),
    )
}

val ConstanciaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)
