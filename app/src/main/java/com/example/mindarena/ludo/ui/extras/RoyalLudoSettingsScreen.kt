package com.example.mindarena.ludo.ui.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun RoyalLudoSettingsScreen(
    settings: LudoSettingsState,
    onUpdateSettings: ((LudoSettingsState) -> LudoSettingsState) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_settings_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "ROYAL LUDO SETTINGS",
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = "Gameplay audio, haptics & default color",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Theme Auto-Sync Card
        item {
            GlassPanel(accentBorderColor = colors.accentBorder) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Brightness6,
                        contentDescription = "Theme Sync",
                        tint = colors.accentCyan
                    )
                    Column {
                        Text(
                            text = if (colors.isDark) "Dark Luxury Mode Active" else "Clean Light Mode Active",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Royal Ludo automatically matches your KUSHWANTA Settings theme.",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }

        item {
            RoyalGameCard {
                SettingToggleRow(
                    title = "Board & Dice Sound Effects",
                    subtitle = "Play tactile audio cues for rolls, moves, and captures",
                    checked = settings.boardSoundEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(boardSoundEnabled = enabled) }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Dice Roll Haptics",
                    subtitle = "Subtle vibration feedback on dice rolls and captures",
                    checked = settings.diceHapticsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(diceHapticsEnabled = enabled) }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Show Turn Timer Indicator",
                    subtitle = "Highlight active player's turn window cleanly",
                    checked = settings.showTurnTimerIndicator,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(showTurnTimerIndicator = enabled) }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Quick Emoji Reactions in Chat",
                    subtitle = "Show fast emoji reaction row inside text chat",
                    checked = settings.quickEmojisEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(quickEmojisEnabled = enabled) }
                    }
                )
            }
        }

        item {
            RoyalGameCard {
                Text(
                    text = "Preferred Default Token Color",
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LudoTokenColor.entries.forEach { tokenColor ->
                        val selected = settings.preferredTokenColor == tokenColor
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onUpdateSettings { it.copy(preferredTokenColor = tokenColor) }
                                }
                                .padding(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(tokenColor.primaryHex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) colors.textPrimary else colors.subtleBorder,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "${tokenColor.displayName} selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tokenColor.displayName.split(" ").last(),
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = RoyalLudoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accentCyan
            )
        )
    }
}
