package com.reianix.reianix_local.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract

internal data class SettingsEntry(val key: String, val title: String, val keywords: String = "")
internal data class SettingsDestination(
    val id: String,
    val title: String,
    val parent: String,
    val entries: List<SettingsEntry>,
)
internal data class SettingsSearchResult(val destination: SettingsDestination, val entry: SettingsEntry)

internal val SettingsRootCategories = listOf(
    ReiAnixSettingsCategoryUiModel("Geral", "Preferências, aparência e biblioteca", Icons.Filled.Settings),
    ReiAnixSettingsCategoryUiModel("Player", "Reprodução, controles, áudio e tela", Icons.Filled.PlayArrow),
    ReiAnixSettingsCategoryUiModel("Metadados e Capas", "Identificação, capas e miniaturas", Icons.Filled.Image),
    ReiAnixSettingsCategoryUiModel("Dados e Backup", "Configurações locais, backup e cache", Icons.Filled.Backup),
    ReiAnixSettingsCategoryUiModel("Rede", "Compartilhar biblioteca pela rede Wi-Fi", Icons.Filled.Tv),
    ReiAnixSettingsCategoryUiModel("Contas e Avançado", "AniList", Icons.Filled.Settings),
    ReiAnixSettingsCategoryUiModel("Pastas", "Pastas locais da biblioteca", Icons.Filled.LibraryBooks),
    ReiAnixSettingsCategoryUiModel("Sobre", "Versão, informações e licenças", Icons.Filled.Info),
)

/** Existing destinations remain addressable for saved navigation and search consumers. */
internal fun settingsPageSections(page: String): List<String> = when (page) {
    "Geral" -> listOf("Geral", "appearance_theme", "appearance_library", "Biblioteca")
    "Player" -> listOf("player_playback", "player_video", "player_controls", "player_audio", "player_display", "Player")
    "Dados e Backup" -> listOf("data_settings", "data_backup", "Dados e Backup")
    "Sobre" -> listOf("Sobre")
    else -> listOf(page)
}

internal fun settingsSectionTitle(section: String): String = when (section) {
    "Geral" -> "Comportamento"
    "Biblioteca" -> "Organização da biblioteca"
    "Dados e Backup" -> "Cache"
    "Sobre" -> "Informações do ReiAnix"
    "Player" -> "Restaurar preferências"
    else -> settingsDestination(section)?.title ?: section
}

internal fun settingsPageForDestination(destination: String?): String? = when (destination) {
    null -> null
    "Aparência", "Biblioteca", "appearance_theme", "appearance_library", "general_behavior", "general_privacy", "library_organization" -> "Geral"
    "library_storage", "library_scan" -> "Pastas"
    "Dados e Backup", "data_cache", "data_settings", "data_backup", "about_diagnostics", "about_reports", "Diagnóstico e Backup" -> "Dados e Backup"
    "Sobre e Diagnóstico", "about_app", "about:app", "about:licenses", "about:privacy", "about:terms" -> "Sobre"
    "player_advanced", "player_playback", "player_video", "player_controls", "player_audio", "player_display" -> "Player"
    "metadata_identification", "metadata_artwork" -> "Metadados e Capas"
    "Conta", "Contas" -> "Contas e Avançado"
    "Compartilhamento com TV" -> "Rede"
    else -> destination
}

internal val SettingsDestinations = listOf(
    SettingsDestination("Geral", "Geral", "", listOf(
        SettingsEntry("setting:app.immersive", "Modo imersivo", "tela cheia edge-to-edge barra de status notificações relógio bateria"),
        SettingsEntry("setting:app.confirm_destructive", "Confirmar ações destrutivas"),
    )),
    SettingsDestination("Player", "Player", "", listOf(
        SettingsEntry("setting:player.reset", "Restaurar configurações do player", "Restaurar configurações do player Restaura somente as preferências do Player aos padrões existentes. Restaurar"),
    )),
    SettingsDestination("Metadados e Capas", "Metadados e Capas", "", listOf(
        SettingsEntry("setting:metadata.anilist_enabled", "Usar AniList"),
        SettingsEntry("setting:metadata.auto_match", "Identificar automaticamente pelo AniList"),
        SettingsEntry("privacy:trace_moe", "Identificação por imagem", "Trace.moe autorização miniaturas privacidade"),
        SettingsEntry("privacy:rei_online", "Rei online", "Rei assistente privacidade provedores modelos Kilo BlockRun OVHcloud consentimento corrida"),
        SettingsEntry("setting:artwork.enabled", "Baixar capas pela internet"),
        SettingsEntry("setting:releases.notifications", "Notificar novos episódios", "lançamento avisos anime biblioteca episódios"),
        SettingsEntry("setting:artwork.cache_limit_mb", "Limite do cache de capas"),
    )),
    SettingsDestination("Dados e Backup", "Dados e Backup", "", listOf(
        SettingsEntry("data-cache:artwork-cache", "Limpar cache de capas", "miniaturas imagens cache artwork"),
    )),
    SettingsDestination("Sobre", "Sobre", "", listOf(
        SettingsEntry("about:app", "Versão e informações do aplicativo", "ReiAnix versão"),
        SettingsEntry("about:licenses", "Licenças", "Bibliotecas código aberto Apache licença créditos terceiros"),
        SettingsEntry("about:privacy", "Política de privacidade", "LGPD dados pessoais proteção exclusão"),
        SettingsEntry("about:terms", "Termos de uso", "Condições direitos autorais utilização"),
    )),
    SettingsDestination("Biblioteca", "Biblioteca", "", listOf(
        SettingsEntry("setting:library.sort_default", "Ordenação padrão"),
        SettingsEntry("setting:library.page_size", "Animes por lote"),
        SettingsEntry("folders", "Pasta da biblioteca", "selecionar pasta pastas cadastradas armazenamento fontes remover pasta adicionar ou alterar pasta"),
    )),
    SettingsDestination("appearance_theme", "Tema", "Aparência", listOf(
        SettingsEntry("setting:${ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY}", "Cor de destaque", "tema cor principal cores paleta azul violeta appearance colors accent color"),
        SettingsEntry("setting:${ReiAnixSettingsContract.INTERFACE_SCALE_KEY}", "Dimensionamento da interface", "híbrido padrão adaptável acessibilidade escala interface sizing"),
        SettingsEntry("setting:appearance.theme", "Modo de exibição", "claro escuro sistema"),
        SettingsEntry("setting:${ReiAnixSettingsContract.NAVIGATION_STYLE_KEY}", "Estilo da barra de navegação", "flutuante clássica cápsulas independentes navigation bar floating classic capsules"),
    )),
    SettingsDestination("appearance_library", "Home e Biblioteca", "Aparência", listOf(
        SettingsEntry("setting:appearance.card_size", "Cards da Busca e Minha Lista"),
        SettingsEntry("setting:appearance.poster_size", "Tamanho dos pôsteres (0–16)", ""),
        SettingsEntry("setting:appearance.show_thumbnails", "Miniaturas de episódios na Home"),
        SettingsEntry("setting:library.continue_watching", "Continuar assistindo"),
        SettingsEntry("setting:library.continue_watching_limit", "Limite de continuar assistindo"),
    )),
    SettingsDestination("player_playback", "Reprodução", "Player", listOf(
        SettingsEntry("setting:player.aniskip_enabled", "Detectar abertura e encerramento", "AniSkip pular intro abertura ending encerramento"),
        SettingsEntry("setting:player.anime_preferences_enabled", "Configurações individuais por anime", "Salvar automaticamente áudio legendas velocidade cada anime"),
        SettingsEntry("setting:player.autoplay_next", "Reprodução automática do próximo episódio"),
        SettingsEntry("setting:player.resume", "Continuar reprodução"),
        SettingsEntry("setting:player.smart_resume", "Retomada inteligente"),
        SettingsEntry("setting:player.default_speed", "Velocidade padrão"),
        SettingsEntry("setting:player.default_player", "Reprodutor padrão", "player interno externo abrir com"),
    )),
    SettingsDestination("player_video", "Vídeo e qualidade", "Player", listOf(
        SettingsEntry("setting:player.aspect_ratio", "Modo de vídeo"),
        SettingsEntry("setting:player.max_video_resolution", "Resolução máxima"),
        SettingsEntry("setting:player.max_video_frame_rate", "FPS máximo"),
    )),
    SettingsDestination("player_controls", "Controles e gestos", "Player", listOf(
        SettingsEntry("setting:player.double_tap_seek_seconds", "Salto com toque duplo"),
        SettingsEntry("setting:player.long_press_speed", "Velocidade da pressão longa"),
        SettingsEntry("setting:gestures.horizontal_seek", "Deslize para avançar ou retroceder", "Gestos horizontais"),
        SettingsEntry("setting:gestures.volume", "Deslize para ajustar brilho e volume", "Gestos verticais"),
        SettingsEntry("setting:gestures.double_tap", "Toque duplo para controlar o vídeo", "Pausar continuar avançar retroceder"),
        SettingsEntry("setting:gestures.long_press", "Pressione para acelerar o vídeo", "Pressão longa"),
        SettingsEntry("setting:player.zoom_enabled", "Ajuste automático do vídeo", "Pinça ajustar preencher"),
    )),
    SettingsDestination("player_audio", "Áudio e legendas", "Player", listOf(
        SettingsEntry("setting:player.max_audio_channels", "Canais de áudio máximos"),
        SettingsEntry("setting:audio.preferred_language", "Idioma de áudio"),
        SettingsEntry("setting:audio.preferred_subtitle_language", "Idioma da legenda"),
        SettingsEntry("setting:audio.subtitle_scale", "Escala da legenda"),
        SettingsEntry("setting:audio.subtitle_bottom_padding", "Margem inferior da legenda"),
        SettingsEntry("setting:audio.subtitle_color", "Cor das legendas"),
        SettingsEntry("setting:audio.subtitle_font", "Fonte das legendas"),
        SettingsEntry("setting:audio.subtitle_embedded_style", "Estilo embutido da legenda"),
        SettingsEntry("setting:audio.subtitles", "Legendas"),
    )),
    SettingsDestination("player_display", "Tela e Picture-in-Picture", "Player", listOf(
        SettingsEntry("setting:player.immersive", "Modo imersivo"),
        SettingsEntry("setting:player.rotation", "Rotação"),
        SettingsEntry("setting:player.pip", "Picture-in-Picture", "Picture-in-Picture PIP janela flutuante"),
        SettingsEntry("setting:player.auto_hide_seconds", "Ocultar controles automaticamente"),
    )),
    SettingsDestination("data_settings", "Configurações locais", "Dados e Backup", listOf(
        SettingsEntry("data-cache:actions", "Exportar configurações", "Exportar configurações Importar configurações Restaurar configurações"),
    )),
    SettingsDestination("data_backup", "Backup e restauração", "Dados e Backup", listOf(
        SettingsEntry("backup:actions", "Fazer backup", "Fazer backup Restaurar backup Verificar integridade Reconciliar arquivos"),
    )),
)

internal fun settingsDestination(id: String?): SettingsDestination? = SettingsDestinations.firstOrNull { it.id == id }

private fun normalizeSettingsSearch(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase(java.util.Locale.ROOT)

internal fun searchSettings(query: String): List<SettingsSearchResult> {
    val words = normalizeSettingsSearch(query).trim().split("\\s+".toRegex()).filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return SettingsDestinations.flatMap { destination ->
        destination.entries.mapNotNull { entry ->
            val text = normalizeSettingsSearch("${destination.parent} ${destination.title} ${entry.title} ${entry.keywords}")
            if (words.all { it in text }) SettingsSearchResult(destination, entry) else null
        }
    }
}
