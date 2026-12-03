package com.reianix.reianix_local.data.settings

/**
 * Typed compatibility contract for the preference keys currently defined by
 * core/settings.py. Persisted values remain strings in LibraryStore.preferences
 * for backward compatibility; this schema supplies type validation at the
 * Kotlin boundary without changing the database format.
 */
enum class ReiAnixSettingKind { BOOLEAN, INTEGER, DECIMAL, ENUM, LANGUAGE, SHORTCUTS }

data class ReiAnixSettingDefinition(
    val key: String,
    val kind: ReiAnixSettingKind,
    val defaultValue: String,
    val choices: Set<String> = emptySet(),
) {
    fun normalize(raw: String): String {
        val value = raw.trim()
        return when (kind) {
            ReiAnixSettingKind.BOOLEAN -> when (value.lowercase()) {
                "true", "1", "yes", "on" -> "true"
                "false", "0", "no", "off" -> "false"
                else -> throw IllegalArgumentException("Invalid boolean for $key")
            }
            ReiAnixSettingKind.INTEGER -> {
                require(value.isNotEmpty() && value.all { it.isDigit() }) {
                    "Invalid integer for $key"
                }
                val parsed = value.toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid integer for $key")
                require(parsed >= 0) { "Negative integer for $key" }
                if (choices.isNotEmpty()) require(parsed.toString() in choices) {
                    "Unsupported value for $key"
                }
                parsed.toString()
            }
            ReiAnixSettingKind.DECIMAL -> {
                val parsed = value.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid decimal for $key")
                require(parsed.isFinite() && parsed > 0.0) { "Invalid decimal for $key" }
                val allowedNumbers = choices.mapNotNull(String::toDoubleOrNull).toSet()
                if (allowedNumbers.isNotEmpty()) require(parsed in allowedNumbers) {
                    "Unsupported value for $key"
                }
                parsed.toString()
            }
            ReiAnixSettingKind.ENUM -> {
                require(value in choices) { "Unsupported option for $key" }
                value
            }
            ReiAnixSettingKind.SHORTCUTS ->
                com.reianix.reianix_local.player.PlayerShortcutPolicy.normalize(value)
            ReiAnixSettingKind.LANGUAGE -> {
                require(value.length <= 32 && (value.isEmpty() ||
                    Regex("[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})*").matches(value))) {
                    "Invalid language tag for $key"
                }
                value
            }
        }
    }
}

object ReiAnixSettingsContract {
    const val APPEARANCE_PALETTE_KEY = "appearance.palette"
    const val NAVIGATION_STYLE_KEY = "appearance.navigation_style"
    const val INTERFACE_SCALE_KEY = "appearance.interface_scale"

    fun interfaceScale(value: String?): String = when (value) {
        "reianix", "system", "hybrid" -> value
        else -> "reianix"
    }

    fun navigationStyle(value: String?): String = when (value) {
        "floating", "classic", "capsules" -> value
        else -> "classic"
    }
    const val APP_IMMERSIVE_KEY = "app.immersive"
    const val DEFAULT_PLAYER_KEY = "player.default_player"

    /** The former ask mode and invalid or missing values return to the internal player. */
    fun defaultPlayerMode(value: String?): String =
        if (value?.trim() == "external") "external" else "internal"

    fun appImmersiveEnabled(value: String?): Boolean =
        value?.let { runCatching { normalize(APP_IMMERSIVE_KEY, it) }.getOrNull() } != "false"

    private fun bool(key: String, default: Boolean) =
        ReiAnixSettingDefinition(key, ReiAnixSettingKind.BOOLEAN, default.toString())
    private fun int(key: String, default: Int, vararg choices: Int) =
        ReiAnixSettingDefinition(key, ReiAnixSettingKind.INTEGER, default.toString(), choices.map { it.toString() }.toSet())
    private fun decimal(key: String, default: String, vararg choices: String) =
        ReiAnixSettingDefinition(key, ReiAnixSettingKind.DECIMAL, default, choices.toSet())
    private fun enum(key: String, default: String, vararg choices: String) =
        ReiAnixSettingDefinition(key, ReiAnixSettingKind.ENUM, default, choices.toSet())

    val definitions: Map<String, ReiAnixSettingDefinition> = listOf(
        bool("app.confirm_destructive", true),
        bool(APP_IMMERSIVE_KEY, true),
        enum("appearance.theme", "dark", "system", "light", "dark"),
        enum(NAVIGATION_STYLE_KEY, "classic", "floating", "classic", "capsules"),
        enum(INTERFACE_SCALE_KEY, "reianix", "reianix", "hybrid", "system"),
        enum(
            APPEARANCE_PALETTE_KEY,
            ReiAnixPalette.DEFAULT.key,
            *ReiAnixPalette.entries.map { it.key }.toTypedArray(),
        ),
        enum("appearance.card_size", "medium", "small", "medium", "large"),
        int("appearance.poster_size", 3, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16),
        bool("appearance.show_thumbnails", true),
        enum("library.sort_default", "added_desc", "added_desc", "title_asc", "title_desc", "recently_watched"),
        int("library.page_size", 0, 0, 24, 36, 48, 72),
        bool("library.continue_watching", true),
        int("library.continue_watching_limit", 10, 5, 10, 15, 20),
        enum(DEFAULT_PLAYER_KEY, "internal", "internal", "external"),
        bool("player.autoplay_next", true),
        bool("player.aniskip_enabled", true),
        bool("player.anime_preferences_enabled", true),
        ReiAnixSettingDefinition(
            "player.shortcuts", ReiAnixSettingKind.SHORTCUTS,
            com.reianix.reianix_local.player.PlayerShortcutPolicy.defaultValue,
        ),
        bool("player.resume", true),
        bool("player.smart_resume", false),
        enum("player.engine", "auto", "auto", "media3", "mpv"),
        decimal("player.default_speed", "1.0", "0.5", "0.75", "1.0", "1.25", "1.5", "1.75", "2.0"),
        enum("player.aspect_ratio", "fit", "fit", "stretch", "fill"),
        bool("player.zoom_enabled", true),
        enum("player.immersive", "always", "always", "landscape", "never"),
        enum("player.rotation", "auto", "auto", "portrait", "landscape"),
        bool("player.pip", true),
        bool("player.lock_mode", false),
        int("player.auto_hide_seconds", 5, 5, 10, 15, 30, 0),
        int("player.double_tap_seek_seconds", 10, 5, 10, 15, 30),
        decimal("player.long_press_speed", "2.0", "1.5", "1.75", "2.0"),
        enum("player.max_video_resolution", "auto", "auto", "480p", "720p", "1080p", "1440p", "2160p"),
        int("player.max_video_frame_rate", 0, 0, 24, 30, 60),
        int("player.max_audio_channels", 0, 0, 2, 6, 8),
        bool("gestures.volume", false),
        bool("gestures.brightness", false),
        bool("gestures.horizontal_seek", false),
        bool("gestures.double_tap", true),
        bool("gestures.long_press", false),
        ReiAnixSettingDefinition("audio.preferred_language", ReiAnixSettingKind.LANGUAGE, ""),
        ReiAnixSettingDefinition("audio.preferred_subtitle_language", ReiAnixSettingKind.LANGUAGE, ""),
        enum("audio.subtitles", "auto", "auto", "always", "never"),
        decimal("audio.subtitle_scale", "1.0", "0.75", "1.0", "1.25", "1.5"),
        int("audio.subtitle_bottom_padding", 8, 4, 8, 12, 16),
        bool("audio.subtitle_embedded_style", true),
        enum("audio.subtitle_color", "system", "system", "white", "yellow", "cyan"),
        enum("audio.subtitle_font", "system", "system", "sans", "serif", "mono"),
        bool("metadata.anilist_enabled", true),
        bool("metadata.auto_match", true),
        bool("artwork.enabled", true),
        int("artwork.cache_limit_mb", 128, 64, 128, 256, 512),
    ).associateBy { it.key }

    /**
     * All Player submenus belong to the same reset domain, including gesture,
     * audio and subtitle preferences. The previous player.*-only filter left
     * eleven visible Player controls unchanged after a successful reset.
     */
    fun keysForReset(playerOnly: Boolean): List<String> = definitions.keys
        .filter { !playerOnly || it.startsWith("player.") || it.startsWith("gestures.") || it.startsWith("audio.") }
        .sorted()

    /** Unknown legacy keys are retained verbatim rather than silently discarded. */
    fun normalize(key: String, value: String): String {
        val normalizedKey = key.trim()
        require(normalizedKey.isNotEmpty()) { "Preference key must not be blank." }
        if (normalizedKey == DEFAULT_PLAYER_KEY && value.trim() == "ask") return "internal"
        return definitions[normalizedKey]?.normalize(value) ?: value
    }

    fun defaultFor(key: String): String? = definitions[key]?.defaultValue

    /**
     * Builds the effective settings view used by consumers before and after SQLite
     * loading. Persisted values always win; defaults fill only missing known keys.
     * Unknown legacy keys are retained, and this function never writes to storage.
     */
    fun withDefaults(values: Map<String, String>): Map<String, String> =
        buildMap(values.size + definitions.size) {
            definitions.forEach { (key, definition) -> put(key, definition.defaultValue) }
            putAll(values)
            put(DEFAULT_PLAYER_KEY, defaultPlayerMode(values[DEFAULT_PLAYER_KEY]))
        }

    /**
     * Uses the canonical SQLite values whenever that read succeeded. The legacy
     * projection is only a fallback when canonical preferences are unavailable.
     */
    fun effectivePreferences(
        canonicalPreferences: Map<String, String>?,
        projectedPreferences: Map<String, String>,
    ): Map<String, String> = withDefaults(canonicalPreferences ?: projectedPreferences)
}
