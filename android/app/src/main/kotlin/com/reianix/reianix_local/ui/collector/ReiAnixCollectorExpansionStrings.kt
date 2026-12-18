package com.reianix.reianix_local.ui.collector

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.localizedGenreLabel

/** All 30 supported locales provide the expansion resources.
 * PT-BR retains the original domain labels, preserving the approved names.
 */
@Composable
internal fun localizedCollectorExpansion(id: String, original: String, title: Boolean, description: Boolean): String {
    if (!id.startsWith("extra_") || LocalConfiguration.current.locales[0].language == "pt") return original
    if (!title && id.startsWith("extra_genre_")) {
        val rest = id.removePrefix("extra_genre_")
        val threshold = rest.substringAfterLast('_').toIntOrNull() ?: return original
        val genre = localizedCollectorGenre(rest.substringBeforeLast('_').replace('_', ' '))
        if (description) return stringResource(R.string.collector_ext_genre_desc, threshold, genre)
        return stringResource(when (threshold) {
            3 -> R.string.collector_ext_bronze
            10 -> R.string.collector_ext_specialist
            25 -> R.string.collector_ext_master
            else -> R.string.collector_ext_legend
        }, genre)
    }
    if (title && description && id.startsWith("extra_specialization_")) {
        val genre = localizedCollectorGenre(id.removePrefix("extra_specialization_").replace('_', ' '))
        return stringResource(R.string.collector_ext_genre_desc, 10, genre)
    }
    val resource = if (title) when (id) {
        "extra_episodes_25" -> if (description) R.string.collector_ext_t_episodes_25_desc else R.string.collector_ext_t_episodes_25_name
        "extra_episodes_50" -> if (description) R.string.collector_ext_t_episodes_50_desc else R.string.collector_ext_t_episodes_50_name
        "extra_episodes_500" -> if (description) R.string.collector_ext_t_episodes_500_desc else R.string.collector_ext_t_episodes_500_name
        "extra_episodes_1000" -> if (description) R.string.collector_ext_t_episodes_1000_desc else R.string.collector_ext_t_episodes_1000_name
        "extra_episodes_2500" -> if (description) R.string.collector_ext_t_episodes_2500_desc else R.string.collector_ext_t_episodes_2500_name
        "extra_episodes_5000" -> if (description) R.string.collector_ext_t_episodes_5000_desc else R.string.collector_ext_t_episodes_5000_name
        "extra_episodes_10000" -> if (description) R.string.collector_ext_t_episodes_10000_desc else R.string.collector_ext_t_episodes_10000_name
        "extra_episodes_25000" -> if (description) R.string.collector_ext_t_episodes_25000_desc else R.string.collector_ext_t_episodes_25000_name
        "extra_animes_1000" -> if (description) R.string.collector_ext_t_animes_1000_desc else R.string.collector_ext_t_animes_1000_name
        "extra_animes_5000" -> if (description) R.string.collector_ext_t_animes_5000_desc else R.string.collector_ext_t_animes_5000_name
        "extra_animes_10000" -> if (description) R.string.collector_ext_t_animes_10000_desc else R.string.collector_ext_t_animes_10000_name
        "extra_library_100" -> if (description) R.string.collector_ext_t_library_100_desc else R.string.collector_ext_t_library_100_name
        "extra_scenes_25" -> if (description) R.string.collector_ext_t_scenes_25_desc else R.string.collector_ext_t_scenes_25_name
        "extra_decades_5" -> if (description) R.string.collector_ext_t_decades_5_desc else R.string.collector_ext_t_decades_5_name
        "extra_decades_7" -> if (description) R.string.collector_ext_t_decades_7_desc else R.string.collector_ext_t_decades_7_name
        "extra_films_25" -> if (description) R.string.collector_ext_t_films_25_desc else R.string.collector_ext_t_films_25_name
        "extra_marathon_100" -> if (description) R.string.collector_ext_t_marathon_100_desc else R.string.collector_ext_t_marathon_100_name
        "extra_genres_15" -> if (description) R.string.collector_ext_t_genres_15_desc else R.string.collector_ext_t_genres_15_name
        "extra_studios_25" -> if (description) R.string.collector_ext_t_studios_25_desc else R.string.collector_ext_t_studios_25_name
        "extra_days_365" -> if (description) R.string.collector_ext_t_days_365_desc else R.string.collector_ext_t_days_365_name
        "extra_hours_1000" -> if (description) R.string.collector_ext_t_hours_1000_desc else R.string.collector_ext_t_hours_1000_name
        "extra_achievements_100" -> if (description) R.string.collector_ext_t_achievements_100_desc else R.string.collector_ext_t_achievements_100_name
        "extra_roulette_10" -> if (description) R.string.collector_ext_t_roulette_10_desc else R.string.collector_ext_t_roulette_10_name
        "extra_alphabet" -> if (description) R.string.collector_ext_t_alphabet_desc else R.string.collector_ext_t_alphabet_name
        "extra_relics" -> if (description) R.string.collector_ext_t_relics_desc else R.string.collector_ext_t_relics_name
        "extra_hidden_gems" -> if (description) R.string.collector_ext_t_hidden_gems_desc else R.string.collector_ext_t_hidden_gems_name
        "extra_rewatches_20" -> if (description) R.string.collector_ext_t_rewatches_20_desc else R.string.collector_ext_t_rewatches_20_name
        "extra_ghibli" -> if (description) R.string.collector_ext_t_ghibli_desc else R.string.collector_ext_t_ghibli_name
        "extra_franchises_10" -> if (description) R.string.collector_ext_t_franchises_10_desc else R.string.collector_ext_t_franchises_10_name
        "extra_all_fixed" -> if (description) R.string.collector_ext_t_all_fixed_desc else R.string.collector_ext_t_all_fixed_name
        "extra_specialization_action" -> if (description) R.string.collector_ext_t_specialization_action_desc else R.string.collector_ext_t_specialization_action_name
        "extra_specialization_adventure" -> if (description) R.string.collector_ext_t_specialization_adventure_desc else R.string.collector_ext_t_specialization_adventure_name
        "extra_specialization_fantasy" -> if (description) R.string.collector_ext_t_specialization_fantasy_desc else R.string.collector_ext_t_specialization_fantasy_name
        "extra_specialization_romance" -> if (description) R.string.collector_ext_t_specialization_romance_desc else R.string.collector_ext_t_specialization_romance_name
        "extra_specialization_comedy" -> if (description) R.string.collector_ext_t_specialization_comedy_desc else R.string.collector_ext_t_specialization_comedy_name
        "extra_specialization_drama" -> if (description) R.string.collector_ext_t_specialization_drama_desc else R.string.collector_ext_t_specialization_drama_name
        "extra_specialization_mystery" -> if (description) R.string.collector_ext_t_specialization_mystery_desc else R.string.collector_ext_t_specialization_mystery_name
        "extra_specialization_horror" -> if (description) R.string.collector_ext_t_specialization_horror_desc else R.string.collector_ext_t_specialization_horror_name
        "extra_specialization_psychological" -> if (description) R.string.collector_ext_t_specialization_psychological_desc else R.string.collector_ext_t_specialization_psychological_name
        "extra_specialization_sci_fi" -> if (description) R.string.collector_ext_t_specialization_sci_fi_desc else R.string.collector_ext_t_specialization_sci_fi_name
        "extra_specialization_mecha" -> if (description) R.string.collector_ext_t_specialization_mecha_desc else R.string.collector_ext_t_specialization_mecha_name
        "extra_specialization_sports" -> if (description) R.string.collector_ext_t_specialization_sports_desc else R.string.collector_ext_t_specialization_sports_name
        "extra_specialization_music" -> if (description) R.string.collector_ext_t_specialization_music_desc else R.string.collector_ext_t_specialization_music_name
        "extra_specialization_slice_of_life" -> if (description) R.string.collector_ext_t_specialization_slice_of_life_desc else R.string.collector_ext_t_specialization_slice_of_life_name
        "extra_specialization_historical" -> if (description) R.string.collector_ext_t_specialization_historical_desc else R.string.collector_ext_t_specialization_historical_name
        "extra_specialization_isekai" -> if (description) R.string.collector_ext_t_specialization_isekai_desc else R.string.collector_ext_t_specialization_isekai_name
        "extra_specialization_supernatural" -> if (description) R.string.collector_ext_t_specialization_supernatural_desc else R.string.collector_ext_t_specialization_supernatural_name
        "extra_specialization_thriller" -> if (description) R.string.collector_ext_t_specialization_thriller_desc else R.string.collector_ext_t_specialization_thriller_name
        "extra_specialization_shounen" -> if (description) R.string.collector_ext_t_specialization_shounen_desc else R.string.collector_ext_t_specialization_shounen_name
        "extra_specialization_seinen" -> if (description) R.string.collector_ext_t_specialization_seinen_desc else R.string.collector_ext_t_specialization_seinen_name
        "extra_specialization_shoujo" -> if (description) R.string.collector_ext_t_specialization_shoujo_desc else R.string.collector_ext_t_specialization_shoujo_name
        "extra_specialization_josei" -> if (description) R.string.collector_ext_t_specialization_josei_desc else R.string.collector_ext_t_specialization_josei_name
        "extra_specialization_magical_girls" -> if (description) R.string.collector_ext_t_specialization_magical_girls_desc else R.string.collector_ext_t_specialization_magical_girls_name
        else -> null
    } else when (id) {
        "extra_library_1" -> if (description) R.string.collector_ext_a_library_1_desc else R.string.collector_ext_a_library_1_name
        "extra_library_25" -> if (description) R.string.collector_ext_a_library_25_desc else R.string.collector_ext_a_library_25_name
        "extra_library_100" -> if (description) R.string.collector_ext_a_library_100_desc else R.string.collector_ext_a_library_100_name
        "extra_library_250" -> if (description) R.string.collector_ext_a_library_250_desc else R.string.collector_ext_a_library_250_name
        "extra_library_500" -> if (description) R.string.collector_ext_a_library_500_desc else R.string.collector_ext_a_library_500_name
        "extra_library_1000" -> if (description) R.string.collector_ext_a_library_1000_desc else R.string.collector_ext_a_library_1000_name
        "extra_content_1h" -> if (description) R.string.collector_ext_a_content_1h_desc else R.string.collector_ext_a_content_1h_name
        "extra_content_25h" -> if (description) R.string.collector_ext_a_content_25h_desc else R.string.collector_ext_a_content_25h_name
        "extra_content_250h" -> if (description) R.string.collector_ext_a_content_250h_desc else R.string.collector_ext_a_content_250h_name
        "extra_content_500h" -> if (description) R.string.collector_ext_a_content_500h_desc else R.string.collector_ext_a_content_500h_name
        "extra_content_1000h" -> if (description) R.string.collector_ext_a_content_1000h_desc else R.string.collector_ext_a_content_1000h_name
        "extra_content_2500h" -> if (description) R.string.collector_ext_a_content_2500h_desc else R.string.collector_ext_a_content_2500h_name
        "extra_content_5000h" -> if (description) R.string.collector_ext_a_content_5000h_desc else R.string.collector_ext_a_content_5000h_name
        "extra_content_10000h" -> if (description) R.string.collector_ext_a_content_10000h_desc else R.string.collector_ext_a_content_10000h_name
        "extra_active_1" -> if (description) R.string.collector_ext_a_active_1_desc else R.string.collector_ext_a_active_1_name
        "extra_active_60" -> if (description) R.string.collector_ext_a_active_60_desc else R.string.collector_ext_a_active_60_name
        "extra_active_100" -> if (description) R.string.collector_ext_a_active_100_desc else R.string.collector_ext_a_active_100_name
        "extra_active_180" -> if (description) R.string.collector_ext_a_active_180_desc else R.string.collector_ext_a_active_180_name
        "extra_active_365" -> if (description) R.string.collector_ext_a_active_365_desc else R.string.collector_ext_a_active_365_name
        "extra_active_730" -> if (description) R.string.collector_ext_a_active_730_desc else R.string.collector_ext_a_active_730_name
        "extra_streak_7" -> if (description) R.string.collector_ext_a_streak_7_desc else R.string.collector_ext_a_streak_7_name
        "extra_streak_14" -> if (description) R.string.collector_ext_a_streak_14_desc else R.string.collector_ext_a_streak_14_name
        "extra_streak_30" -> if (description) R.string.collector_ext_a_streak_30_desc else R.string.collector_ext_a_streak_30_name
        "extra_marathon_25" -> if (description) R.string.collector_ext_a_marathon_25_desc else R.string.collector_ext_a_marathon_25_name
        "extra_marathon_50" -> if (description) R.string.collector_ext_a_marathon_50_desc else R.string.collector_ext_a_marathon_50_name
        "extra_marathon_100" -> if (description) R.string.collector_ext_a_marathon_100_desc else R.string.collector_ext_a_marathon_100_name
        "extra_marathon_200" -> if (description) R.string.collector_ext_a_marathon_200_desc else R.string.collector_ext_a_marathon_200_name
        "extra_marathon_500" -> if (description) R.string.collector_ext_a_marathon_500_desc else R.string.collector_ext_a_marathon_500_name
        "extra_short" -> if (description) R.string.collector_ext_a_short_desc else R.string.collector_ext_a_short_name
        "extra_season" -> if (description) R.string.collector_ext_a_season_desc else R.string.collector_ext_a_season_name
        "extra_franchises_10" -> if (description) R.string.collector_ext_a_franchises_10_desc else R.string.collector_ext_a_franchises_10_name
        "extra_genres_10" -> if (description) R.string.collector_ext_a_genres_10_desc else R.string.collector_ext_a_genres_10_name
        "extra_genres_15" -> if (description) R.string.collector_ext_a_genres_15_desc else R.string.collector_ext_a_genres_15_name
        "extra_genres_20" -> if (description) R.string.collector_ext_a_genres_20_desc else R.string.collector_ext_a_genres_20_name
        "extra_pre1960" -> if (description) R.string.collector_ext_a_pre1960_desc else R.string.collector_ext_a_pre1960_name
        "extra_decade_1960" -> if (description) R.string.collector_ext_a_decade_1960_desc else R.string.collector_ext_a_decade_1960_name
        "extra_decade_1970" -> if (description) R.string.collector_ext_a_decade_1970_desc else R.string.collector_ext_a_decade_1970_name
        "extra_classics" -> if (description) R.string.collector_ext_a_classics_desc else R.string.collector_ext_a_classics_name
        "extra_relics" -> if (description) R.string.collector_ext_a_relics_desc else R.string.collector_ext_a_relics_name
        "extra_decades_5" -> if (description) R.string.collector_ext_a_decades_5_desc else R.string.collector_ext_a_decades_5_name
        "extra_decades_7" -> if (description) R.string.collector_ext_a_decades_7_desc else R.string.collector_ext_a_decades_7_name
        "extra_years_20" -> if (description) R.string.collector_ext_a_years_20_desc else R.string.collector_ext_a_years_20_name
        "extra_years_40" -> if (description) R.string.collector_ext_a_years_40_desc else R.string.collector_ext_a_years_40_name
        "extra_films_1" -> if (description) R.string.collector_ext_a_films_1_desc else R.string.collector_ext_a_films_1_name
        "extra_films_10" -> if (description) R.string.collector_ext_a_films_10_desc else R.string.collector_ext_a_films_10_name
        "extra_films_25" -> if (description) R.string.collector_ext_a_films_25_desc else R.string.collector_ext_a_films_25_name
        "extra_films_50" -> if (description) R.string.collector_ext_a_films_50_desc else R.string.collector_ext_a_films_50_name
        "extra_ova_1" -> if (description) R.string.collector_ext_a_ova_1_desc else R.string.collector_ext_a_ova_1_name
        "extra_ova_10" -> if (description) R.string.collector_ext_a_ova_10_desc else R.string.collector_ext_a_ova_10_name
        "extra_ona_10" -> if (description) R.string.collector_ext_a_ona_10_desc else R.string.collector_ext_a_ona_10_name
        "extra_specials_10" -> if (description) R.string.collector_ext_a_specials_10_desc else R.string.collector_ext_a_specials_10_name
        "extra_studios_5" -> if (description) R.string.collector_ext_a_studios_5_desc else R.string.collector_ext_a_studios_5_name
        "extra_alphabet" -> if (description) R.string.collector_ext_a_alphabet_desc else R.string.collector_ext_a_alphabet_name
        "extra_numeric" -> if (description) R.string.collector_ext_a_numeric_desc else R.string.collector_ext_a_numeric_name
        "extra_roulette_1" -> if (description) R.string.collector_ext_a_roulette_1_desc else R.string.collector_ext_a_roulette_1_name
        "extra_roulette_5" -> if (description) R.string.collector_ext_a_roulette_5_desc else R.string.collector_ext_a_roulette_5_name
        "extra_roulette_25" -> if (description) R.string.collector_ext_a_roulette_25_desc else R.string.collector_ext_a_roulette_25_name
        "extra_hidden_gems" -> if (description) R.string.collector_ext_a_hidden_gems_desc else R.string.collector_ext_a_hidden_gems_name
        "extra_high_score" -> if (description) R.string.collector_ext_a_high_score_desc else R.string.collector_ext_a_high_score_name
        "extra_no_drop" -> if (description) R.string.collector_ext_a_no_drop_desc else R.string.collector_ext_a_no_drop_name
        "extra_monthly" -> if (description) R.string.collector_ext_a_monthly_desc else R.string.collector_ext_a_monthly_name
        "extra_yearly" -> if (description) R.string.collector_ext_a_yearly_desc else R.string.collector_ext_a_yearly_name
        "extra_notes_1" -> if (description) R.string.collector_ext_a_notes_1_desc else R.string.collector_ext_a_notes_1_name
        "extra_notes_25" -> if (description) R.string.collector_ext_a_notes_25_desc else R.string.collector_ext_a_notes_25_name
        "extra_tags_25" -> if (description) R.string.collector_ext_a_tags_25_desc else R.string.collector_ext_a_tags_25_name
        "extra_ratings_1" -> if (description) R.string.collector_ext_a_ratings_1_desc else R.string.collector_ext_a_ratings_1_name
        "extra_ratings_50" -> if (description) R.string.collector_ext_a_ratings_50_desc else R.string.collector_ext_a_ratings_50_name
        "extra_scenes_1" -> if (description) R.string.collector_ext_a_scenes_1_desc else R.string.collector_ext_a_scenes_1_name
        "extra_scenes_25" -> if (description) R.string.collector_ext_a_scenes_25_desc else R.string.collector_ext_a_scenes_25_name
        "extra_folders_5" -> if (description) R.string.collector_ext_a_folders_5_desc else R.string.collector_ext_a_folders_5_name
        "extra_bingo" -> if (description) R.string.collector_missions_complete_all else R.string.collector_missions_weekly_complete
        "extra_curator" -> if (description) R.string.collector_ext_a_curator_desc else R.string.collector_ext_a_curator_name
        "extra_archivist" -> if (description) R.string.collector_ext_a_archivist_desc else R.string.collector_ext_a_archivist_name
        "extra_backlog" -> if (description) R.string.collector_ext_a_backlog_desc else R.string.collector_ext_a_backlog_name
        "extra_season" -> if (description) R.string.collector_ext_a_season_desc else R.string.collector_ext_a_season_name
        "extra_weekend" -> if (description) R.string.collector_ext_a_weekend_desc else R.string.collector_ext_a_weekend_name
        "extra_comfort_zone" -> if (description) R.string.collector_ext_a_comfort_zone_desc else R.string.collector_ext_a_comfort_zone_name
        "extra_classic_high_score" -> if (description) R.string.collector_ext_a_classic_high_score_desc else R.string.collector_ext_a_classic_high_score_name
        "extra_backup" -> if (description) R.string.collector_ext_a_backup_desc else R.string.collector_ext_a_backup_name
        else -> null
    }
    return if (resource != null) stringResource(resource) else original
}

@Composable
private fun localizedCollectorGenre(name: String): String = when (name.trim().lowercase(java.util.Locale.ROOT)) {
    "magical girls", "magical girl", "mahou shoujo", "garotas mágicas" -> stringResource(R.string.collector_ext_genre_magical_girls)
    else -> localizedGenreLabel(name)
}
