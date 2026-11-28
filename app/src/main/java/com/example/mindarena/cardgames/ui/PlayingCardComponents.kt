package com.example.mindarena.cardgames.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.cardgames.domain.PlayingCard

@Composable
fun PlayingCardFace(
    card: PlayingCard,
    isPlayable: Boolean = true,
    isSelected: Boolean = false,
    width: Dp = 62.dp,
    height: Dp = 90.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val suitColor = if (card.suit.isRed) Color(0xFFDC2626) else Color(0xFF0F172A)
    val borderColor = when {
        isSelected -> Color(0xFFFFD700)
        isPlayable -> Color(0xFF00E5FF)
        else -> Color(0xFF94A3B8)
    }

    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(12.dp))
            .let { if (onClick != null) it.clickable(enabled = isPlayable, onClick = onClick) else it },
        shape = RoundedCornerShape(12.dp),
        color = if (isPlayable) Color(0xFFFDFBF7) else Color(0xFFDDE3EC),
        border = BorderStroke(if (isSelected) 2.2.dp else 1.2.dp, borderColor),
        shadowElevation = if (isPlayable) 6.dp else 1.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            Column(modifier = Modifier.align(Alignment.TopStart)) {
                Text(
                    text = card.rank.shortLabel,
                    color = suitColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 13.sp
                )
                Text(
                    text = card.suit.symbol,
                    color = suitColor,
                    fontSize = 11.sp,
                    lineHeight = 11.sp
                )
            }

            Text(
                text = card.suit.symbol,
                color = suitColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )

            Text(
                text = card.rank.shortLabel,
                color = suitColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}

@Composable
fun PlayingCardBack(
    width: Dp = 62.dp,
    height: Dp = 90.dp,
    badgeText: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(12.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0F172A),
        border = BorderStroke(1.4.dp, Color(0xFFFFD700)),
        shadowElevation = 5.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1E293B), Color(0xFF0B3532), Color(0xFF172554))
                    )
                )
                .border(1.dp, Color(0x6600E5FF), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "✦",
                    color = Color(0xFFFFD700),
                    fontSize = 18.sp
                )
                if (!badgeText.isNullOrBlank()) {
                    Text(
                        text = badgeText,
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
fun FlippableMemoryCard(
    card: PlayingCard,
    isFaceUp: Boolean,
    isMatched: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scaleX by animateFloatAsState(
        targetValue = if (isFaceUp || isMatched) 1f else 0.96f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "memoryCardFlip"
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleX
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled && !isFaceUp && !isMatched, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isFaceUp || isMatched) {
            PlayingCardFace(
                card = card,
                isPlayable = true,
                isSelected = isMatched,
                width = 72.dp,
                height = 96.dp
            )
        } else {
            PlayingCardBack(
                width = 72.dp,
                height = 96.dp
            )
        }
    }
}
