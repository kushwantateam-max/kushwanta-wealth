package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.domain.repository.RoyalLudoSettingsRepository

class LocalRoyalLudoSettingsRepository(
    context: Context
) : RoyalLudoSettingsRepository {
    private val prefs = context.applicationContext.getSharedPreferences(
        "royal_ludo_settings_prefs",
        Context.MODE_PRIVATE
    )

    override fun loadSettings(): LudoSettingsState {
        val colorName = prefs.getString(KEY_PREFERRED_COLOR, LudoTokenColor.BLUE.name)
        val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
        return LudoSettingsState(
            boardSoundEnabled = prefs.getBoolean(KEY_BOARD_SOUND, true),
            diceHapticsEnabled = prefs.getBoolean(KEY_DICE_HAPTICS, true),
            showTurnTimerIndicator = prefs.getBoolean(KEY_TURN_TIMER, true),
            quickEmojisEnabled = prefs.getBoolean(KEY_QUICK_EMOJIS, true),
            preferredTokenColor = color
        )
    }

    override fun saveSettings(settings: LudoSettingsState) {
        prefs.edit()
            .putBoolean(KEY_BOARD_SOUND, settings.boardSoundEnabled)
            .putBoolean(KEY_DICE_HAPTICS, settings.diceHapticsEnabled)
            .putBoolean(KEY_TURN_TIMER, settings.showTurnTimerIndicator)
            .putBoolean(KEY_QUICK_EMOJIS, settings.quickEmojisEnabled)
            .putString(KEY_PREFERRED_COLOR, settings.preferredTokenColor.name)
            .apply()
    }

    private companion object {
        const val KEY_BOARD_SOUND = "ludo_board_sound"
        const val KEY_DICE_HAPTICS = "ludo_dice_haptics"
        const val KEY_TURN_TIMER = "ludo_turn_timer"
        const val KEY_QUICK_EMOJIS = "ludo_quick_emojis"
        const val KEY_PREFERRED_COLOR = "ludo_preferred_color"
    }
}
