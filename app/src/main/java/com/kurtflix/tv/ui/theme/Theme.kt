package com.kurtflix.tv.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Kurtflix colours: deep navy-black background, white text, purple accent. */
object K {
    val Background = Color(0xFF0B0D12)
    val Surface = Color(0xFF161A22)
    val SurfaceHigh = Color(0xFF232836)
    val Glass = Color(0xE61C2030)
    val Accent = Color(0xFF8B5CF6)
    val AccentSoft = Color(0xFFB79CFF)
    val Text = Color(0xFFFFFFFF)
    val TextDim = Color(0xFFB8BCC8)
    val TextFaint = Color(0xFF7D8290)
    val Badge = Color(0xCC12141B)
    val ProgressTrack = Color(0x66FFFFFF)
}

private val softShadow = Shadow(Color(0x99000000), Offset(0f, 2f), 6f)

object KType {
    val Display = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Black, color = K.Text, shadow = softShadow, lineHeight = 46.sp)
    val Title = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = K.Text, shadow = softShadow)
    val RowTitle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = K.Text, shadow = softShadow)
    val Meta = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = K.Text, shadow = softShadow)
    val Body = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = K.Text, lineHeight = 20.sp, shadow = softShadow)
    val Small = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = K.TextDim, lineHeight = 16.sp)
    val Button = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val Badge = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = K.Text)
}

/** Plain text in Kurtflix style. */
@Composable
fun KText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    fontSize: TextUnit = TextUnit.Unspecified,
) {
    val merged = style.merge(
        TextStyle(
            color = if (color != Color.Unspecified) color else style.color,
            fontSize = fontSize,
        )
    )
    BasicText(
        text = text,
        modifier = modifier,
        style = merged,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
