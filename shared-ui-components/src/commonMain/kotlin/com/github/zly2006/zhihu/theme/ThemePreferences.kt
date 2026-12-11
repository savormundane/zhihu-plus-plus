/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.platform.SettingsStore

private const val THEME_MODE_PREFERENCE_KEY = "themeMode"
private const val USE_DYNAMIC_COLOR_PREFERENCE_KEY = "useDynamicColor"
private const val CUSTOM_THEME_COLOR_PREFERENCE_KEY = "customThemeColor"
private const val BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY = "backgroundColorLight"
private const val BACKGROUND_COLOR_DARK_PREFERENCE_KEY = "backgroundColorDark"

/** 0.32.1 及更早版本以此键保存界面皮肤，值为 `material` 或 `miuix`。 */
private const val LEGACY_UI_STYLE_PREFERENCE_KEY = "ui_style"
private val themePreferenceKeys = setOf(
    THEME_MODE_PREFERENCE_KEY,
    USE_DYNAMIC_COLOR_PREFERENCE_KEY,
    CUSTOM_THEME_COLOR_PREFERENCE_KEY,
    BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY,
    BACKGROUND_COLOR_DARK_PREFERENCE_KEY,
    THEME_STYLE_PREFERENCE_KEY,
    THEME_PALETTE_STYLE_PREFERENCE_KEY,
    THEME_COLOR_SPEC_PREFERENCE_KEY,
    AMOLED_THEME_PREFERENCE_KEY,
    MIUIX_STYLE_PREFERENCE_KEY,
)

fun readThemeSnapshot(settings: SettingsStore): ThemeSnapshot = ThemeSnapshot(
    useDynamicColor = settings.getBoolean(USE_DYNAMIC_COLOR_PREFERENCE_KEY, true),
    customColor = settings.getInt(CUSTOM_THEME_COLOR_PREFERENCE_KEY, 0xFF2196F3.toInt()),
    backgroundColorLight = settings.getInt(BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY, DEFAULT_BACKGROUND_COLOR_LIGHT),
    backgroundColorDark = settings.getInt(BACKGROUND_COLOR_DARK_PREFERENCE_KEY, DEFAULT_BACKGROUND_COLOR_DARK),
    themeMode = ThemeMode.entries.firstOrNull { it.name == settings.getStringOrNull(THEME_MODE_PREFERENCE_KEY) } ?: ThemeMode.SYSTEM,
    themeStyle = readThemeStyle(settings),
    paletteStyle = ThemePaletteStyle.fromName(settings.getStringOrNull(THEME_PALETTE_STYLE_PREFERENCE_KEY)),
    colorSpec = ThemeColorSpec.fromName(settings.getStringOrNull(THEME_COLOR_SPEC_PREFERENCE_KEY)),
    amoledTheme = settings.getBoolean(AMOLED_THEME_PREFERENCE_KEY, false),
    miuixStyle = MiuixStyle.fromName(settings.getStringOrNull(MIUIX_STYLE_PREFERENCE_KEY)),
)

/** 新键缺失时沿用旧版 `ui_style` 的选择，避免从 0.32.1 升级后皮肤回到默认；用户重新选择皮肤后只写新键。 */
private fun readThemeStyle(settings: SettingsStore): ThemeStyle {
    settings.getStringOrNull(THEME_STYLE_PREFERENCE_KEY)?.let { return ThemeStyle.fromName(it) }
    val legacyStyle = settings.getStringOrNull(LEGACY_UI_STYLE_PREFERENCE_KEY)
    return if (legacyStyle.equals("miuix", ignoreCase = true)) ThemeStyle.MIUIX else ThemeStyle.Default
}

/** 每个主题根观察自己的设置；注册后立即重读，覆盖首次组合期间的变动。 */
@Composable
fun rememberThemeSnapshot(settings: SettingsStore): State<ThemeSnapshot> {
    val snapshot = remember(settings) { mutableStateOf(readThemeSnapshot(settings)) }
    DisposableEffect(settings) {
        val subscription = settings.observeKeyChanges { key ->
            if (key in themePreferenceKeys) snapshot.value = readThemeSnapshot(settings)
        }
        snapshot.value = readThemeSnapshot(settings)
        onDispose(subscription::close)
    }
    return snapshot
}

fun resetPaletteAndBackground(settings: SettingsStore) {
    settings.remove(THEME_PALETTE_STYLE_PREFERENCE_KEY)
    settings.remove(THEME_COLOR_SPEC_PREFERENCE_KEY)
    settings.remove(BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY)
    settings.remove(BACKGROUND_COLOR_DARK_PREFERENCE_KEY)
}

const val THEME_STYLE_PREFERENCE_KEY: String = "uiThemeStyle"
const val MIUIX_STYLE_PREFERENCE_KEY: String = "miuixStyle"
const val THEME_PALETTE_STYLE_PREFERENCE_KEY: String = "themePaletteStyle"
const val THEME_COLOR_SPEC_PREFERENCE_KEY: String = "themeColorSpec"
const val AMOLED_THEME_PREFERENCE_KEY: String = "amoledTheme"
const val NEW_UI_NOTICE_PREFERENCE_KEY: String = "newUiNoticeShown"
