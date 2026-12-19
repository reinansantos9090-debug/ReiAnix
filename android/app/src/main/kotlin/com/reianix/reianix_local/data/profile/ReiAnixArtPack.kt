package com.reianix.reianix_local.data.profile

import android.content.Context
import java.io.InputStream

internal data class PersonalArt(val folder: String, val id: String, val title: String, val extension: String = "webp") {
    val path get() = "personalization/$folder/$id.$extension"
}

internal object ReiAnixArtPack {
    // The remaining user-selected reference images come first.
    val banners = listOf(
        "samurai_rubro_cinematico" to "Samurai rubro",
        "oceano_azul" to "Oceano azul",
    ).map { PersonalArt("banners", it.first, it.second) } + listOf(
        "chuva_neon" to "Chuva neon", 
        "ruinas_submersas" to "Ruínas submersas",
    ).map { PersonalArt("banners", it.first, it.second) } + listOf(
        "costa_estelar_turquesa" to "Costa estelar turquesa",
    ).map { PersonalArt("banners", it.first, it.second, "png") } + listOf(
        "praia_entardecer" to "Praia ao entardecer",
        "castelo_celeste" to "Castelo celeste",
        "campo_de_flores" to "Campo de flores",
        "lago_estrelado" to "Lago estrelado",
        "lua_azul" to "Lua azul",
        "castelo_dourado" to "Castelo dourado",
        "deusa_celestial" to "Deusa celestial",
        "livraria_chuvosa" to "Livraria chuvosa",
        "casal_terraco" to "Casal no terraço",
        "castelo_lunar" to "Castelo lunar",
        "cidade_holografica" to "Cidade holográfica",
        "templo_sakura" to "Templo sakura",
        "samurai_lua_rubra" to "Samurai da lua rubra",
        "princesa_lago" to "Princesa do lago",
    ).map { PersonalArt("banners", it.first, it.second) }
    // Keep the remaining reference image first; low-resolution presets are excluded.
    val wallpapers = listOf(
        "cidade_chuvosa_violeta" to "Cidade chuvosa violeta",
    ).map { PersonalArt("wallpapers", it.first, it.second) } + listOf(
        "crepusculo_urbano" to "Crepúsculo urbano",
        "magia_violeta" to "Magia violeta", 
        "viajante_lunar" to "Viajante lunar",
    ).map { PersonalArt("wallpapers", it.first, it.second) } + listOf(
        "chuva_neon_papel" to "Chuva neon",
        "beco_neon" to "Beco neon",
    ).map { PersonalArt("wallpapers", it.first, it.second) } + listOf(
        "chuva_neon_rosa" to "Chuva neon rosa",
        "torii_outono" to "Torii de outono",
        "cachoeira_verde" to "Cachoeira verde",
        "floresta_violeta" to "Floresta violeta",
        "planeta_distante" to "Planeta distante",
    ).map { PersonalArt("wallpapers", it.first, it.second) } + listOf(
        "vale_estrelado" to "Vale estrelado",
        "castelo_carmesim" to "Castelo carmesim",
        "castelo_lua_rubra" to "Castelo da lua rubra",
        "castelo_violeta" to "Castelo violeta",
    ).map { PersonalArt("wallpapers", it.first, it.second) }
    private val allowed = (banners + wallpapers).associateBy { it.path }

    fun available(banner: Boolean): List<PersonalArt> = if (banner) banners else wallpapers

    /** All options ship in the APK; there is no external import or network path. */
    fun open(context: Context, art: PersonalArt): InputStream {
        require(allowed[art.path] == art)
        return context.assets.open(art.path)
    }

    fun model(art: PersonalArt): String {
        require(allowed[art.path] == art)
        return "file:///android_asset/" + art.path
    }
}
