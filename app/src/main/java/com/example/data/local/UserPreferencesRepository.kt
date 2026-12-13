package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.BoardBackgroundType
import com.example.domain.model.EditorTool
import com.example.domain.model.PenType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_whiteboard_prefs")

data class UserPreferences(
    val toolbarShortcutIds: List<String> = EditorTool.defaultShortcuts.map { it.id },
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val defaultPenType: PenType = PenType.PEN,
    val defaultPenColorHex: String = "#1E88E5",
    val defaultPenSize: Float = 6f,
    val defaultBoardType: BoardBackgroundType = BoardBackgroundType.WHITE,
    val defaultBoardColorHex: String = "#FFFFFF",
    val autosaveEnabled: Boolean = true,
    val autosaveIntervalSec: Int = 15,
    val exportQuality: String = "HIGH",
    val smartDrawEnabled: Boolean = true,
    val isProUnlocked: Boolean = false,
    val whiteboardPlanSku: String? = null,
    val isLiveHostUnlocked: Boolean = false,
    val liveHostPlanSku: String? = null,
    val freeWhiteboardsUsed: Int = 0
)

const val FREE_WHITEBOARD_LIMIT = 5

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val TOOLBAR_SHORTCUTS = stringPreferencesKey("toolbar_shortcuts")
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_PEN_TYPE = stringPreferencesKey("default_pen_type")
        val DEFAULT_PEN_COLOR = stringPreferencesKey("default_pen_color")
        val DEFAULT_PEN_SIZE = floatPreferencesKey("default_pen_size")
        val DEFAULT_BOARD_TYPE = stringPreferencesKey("default_board_type")
        val DEFAULT_BOARD_COLOR = stringPreferencesKey("default_board_color")
        val AUTOSAVE_ENABLED = booleanPreferencesKey("autosave_enabled")
        val AUTOSAVE_INTERVAL_SEC = intPreferencesKey("autosave_interval_sec")
        val EXPORT_QUALITY = stringPreferencesKey("export_quality")
        val SMART_DRAW_ENABLED = booleanPreferencesKey("smart_draw_enabled")
        val IS_PRO_UNLOCKED = booleanPreferencesKey("is_pro_unlocked")
        val WHITEBOARD_PLAN_SKU = stringPreferencesKey("whiteboard_plan_sku")
        val IS_LIVE_HOST_UNLOCKED = booleanPreferencesKey("is_live_host_unlocked")
        val LIVE_HOST_PLAN_SKU = stringPreferencesKey("live_host_plan_sku")
        val FREE_WHITEBOARDS_USED = intPreferencesKey("free_whiteboards_used")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val rawShortcuts = prefs[Keys.TOOLBAR_SHORTCUTS]
        val shortcuts = if (rawShortcuts.isNullOrBlank()) {
            EditorTool.defaultShortcuts.map { it.id }
        } else {
            rawShortcuts.split(",").filter { EditorTool.fromId(it) != null }.take(10)
        }
        UserPreferences(
            toolbarShortcutIds = shortcuts,
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: "en"),
            themeMode = AppThemeMode.fromId(prefs[Keys.THEME_MODE] ?: "dark"),
            defaultPenType = runCatching {
                PenType.valueOf(prefs[Keys.DEFAULT_PEN_TYPE] ?: PenType.PEN.name)
            }.getOrDefault(PenType.PEN),
            defaultPenColorHex = prefs[Keys.DEFAULT_PEN_COLOR] ?: "#1E88E5",
            defaultPenSize = prefs[Keys.DEFAULT_PEN_SIZE] ?: 6f,
            defaultBoardType = runCatching {
                BoardBackgroundType.valueOf(prefs[Keys.DEFAULT_BOARD_TYPE] ?: BoardBackgroundType.WHITE.name)
            }.getOrDefault(BoardBackgroundType.WHITE),
            defaultBoardColorHex = prefs[Keys.DEFAULT_BOARD_COLOR] ?: "#FFFFFF",
            autosaveEnabled = prefs[Keys.AUTOSAVE_ENABLED] ?: true,
            autosaveIntervalSec = prefs[Keys.AUTOSAVE_INTERVAL_SEC] ?: 15,
            exportQuality = prefs[Keys.EXPORT_QUALITY] ?: "HIGH",
            smartDrawEnabled = prefs[Keys.SMART_DRAW_ENABLED] ?: true,
            isProUnlocked = prefs[Keys.IS_PRO_UNLOCKED] ?: false,
            whiteboardPlanSku = prefs[Keys.WHITEBOARD_PLAN_SKU]?.takeIf { it.isNotBlank() },
            isLiveHostUnlocked = prefs[Keys.IS_LIVE_HOST_UNLOCKED] ?: false,
            liveHostPlanSku = prefs[Keys.LIVE_HOST_PLAN_SKU]?.takeIf { it.isNotBlank() },
            freeWhiteboardsUsed = (prefs[Keys.FREE_WHITEBOARDS_USED] ?: 0).coerceAtLeast(0)
        )
    }

    suspend fun saveToolbarShortcuts(toolIds: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOOLBAR_SHORTCUTS] = toolIds.distinct().take(10).joinToString(",")
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setDefaultPen(penType: PenType, colorHex: String, size: Float) {
        context.dataStore.edit {
            it[Keys.DEFAULT_PEN_TYPE] = penType.name
            it[Keys.DEFAULT_PEN_COLOR] = colorHex
            it[Keys.DEFAULT_PEN_SIZE] = size
        }
    }

    suspend fun setDefaultBoard(type: BoardBackgroundType, colorHex: String) {
        context.dataStore.edit {
            it[Keys.DEFAULT_BOARD_TYPE] = type.name
            it[Keys.DEFAULT_BOARD_COLOR] = colorHex
        }
    }

    suspend fun setAutosave(enabled: Boolean, intervalSec: Int) {
        context.dataStore.edit {
            it[Keys.AUTOSAVE_ENABLED] = enabled
            it[Keys.AUTOSAVE_INTERVAL_SEC] = intervalSec
        }
    }

    suspend fun setExportQuality(quality: String) {
        context.dataStore.edit { it[Keys.EXPORT_QUALITY] = quality }
    }

    suspend fun setSmartDrawEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMART_DRAW_ENABLED] = enabled }
    }

    suspend fun setProUnlocked(unlocked: Boolean) {
        context.dataStore.edit { it[Keys.IS_PRO_UNLOCKED] = unlocked }
    }

    suspend fun setSubscriptionEntitlements(
        whiteboardPro: Boolean,
        whiteboardSku: String?,
        liveHost: Boolean,
        liveHostSku: String?
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_PRO_UNLOCKED] = whiteboardPro || liveHost
            if (whiteboardSku != null) {
                prefs[Keys.WHITEBOARD_PLAN_SKU] = whiteboardSku
            } else {
                prefs.remove(Keys.WHITEBOARD_PLAN_SKU)
            }
            prefs[Keys.IS_LIVE_HOST_UNLOCKED] = liveHost
            if (liveHostSku != null) {
                prefs[Keys.LIVE_HOST_PLAN_SKU] = liveHostSku
            } else {
                prefs.remove(Keys.LIVE_HOST_PLAN_SKU)
            }
        }
    }

    suspend fun recordWhiteboardCreated(existingBoardCount: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FREE_WHITEBOARDS_USED] ?: 0
            prefs[Keys.FREE_WHITEBOARDS_USED] = maxOf(current, existingBoardCount) + 1
        }
    }
}
