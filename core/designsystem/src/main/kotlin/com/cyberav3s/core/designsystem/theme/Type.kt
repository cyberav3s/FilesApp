package com.cyberav3s.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cyberav3s.core.designsystem.R

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(weight: Int) = FontFamily(
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    ),
)

private val InterRegular = inter(400)
private val InterMedium = inter(500)
private val InterBold = inter(700)
val FilesTypography = Typography().copy(
    headlineSmall = TextStyle(fontFamily = InterBold, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = InterBold, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = InterBold, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = InterBold, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 17.sp, letterSpacing = (-0.14).sp),
    bodyLarge = TextStyle(fontFamily = InterMedium, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    bodyMedium = TextStyle(fontFamily = InterRegular, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = InterMedium, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = (-0.11).sp),
    labelLarge = TextStyle(fontFamily = InterBold, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = InterMedium, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)
