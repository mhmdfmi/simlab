package com.example.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.StatusSkyBg
import com.example.ui.theme.StatusSkyText
import com.example.ui.theme.StatusVioletBg
import com.example.ui.theme.StatusVioletText

enum class BadgeVariant {
    SUCCESS,
    WARNING,
    DANGER,
    INFO,
    PURPLE,
    NEUTRAL
}

@Composable
fun SimlabStatusBadge(
    text: String,
    variant: BadgeVariant,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 11.sp,
    horizontalPadding: Dp = 8.dp
) {
    val (bgColor, textColor, borderColor) = when (variant) {
        BadgeVariant.SUCCESS -> Triple(StatusGreenBg, StatusGreenText, StatusGreenText.copy(alpha = 0.35f))
        BadgeVariant.WARNING -> Triple(StatusAmberBg, StatusAmberText, StatusAmberText.copy(alpha = 0.35f))
        BadgeVariant.DANGER -> Triple(StatusRedBg, StatusRedText, StatusRedText.copy(alpha = 0.35f))
        BadgeVariant.INFO -> Triple(StatusSkyBg, StatusSkyText, StatusSkyText.copy(alpha = 0.35f))
        BadgeVariant.PURPLE -> Triple(StatusVioletBg, StatusVioletText, StatusVioletText.copy(alpha = 0.35f))
        BadgeVariant.NEUTRAL -> Triple(Color(0x2094A3B8), Color(0xFF94A3B8), Color(0x3394A3B8))
    }

    Box(
        modifier = modifier
            .background(color = bgColor, shape = RoundedCornerShape(999.dp))
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(999.dp))
            .padding(horizontal = horizontalPadding, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
