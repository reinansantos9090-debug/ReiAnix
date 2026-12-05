function rxSettingsPage(page as String) as Boolean
    return page = "diagnostics" or page = "advancedFilters" or page = "genreFilterPage" or page = "accent" or page = "settings" or page = "general" or page = "playerSettings" or page = "dataSettings" or page = "sources" or page = "about" or page = "sort" or page = "filter" or page = "genres" or page = "tracking" or page = "assign" or page = "notes" or page = "metadataPage"
end function

function rxFlag(value as Boolean) as String
    if value then return "✓ "
    return "○ "
end function

sub rxBuildSettings(page as String)
    if page = "settings"
        m.heading.text = "Configurações"
        rxAction("Geral e aparência", "general")
        rxAction("Player", "playerSettings")
        rxAction("Metadados e dados locais", "dataSettings")
        rxAction("Pastas e fontes", "sources")
        rxAction("Sobre", "about")
    else if page = "general"
        m.heading.text = "Geral"
        themeLabel = "Escuro"
        if m.saved.theme = "light" then themeLabel = "Claro"
        rxAction("Tema: " + themeLabel, "toggleTheme")
        rxAction("Cor de destaque", "accent")
        densityLabel = "Normal"
        if m.saved.density = "large" then densityLabel = "Grande"
        rxAction("Tamanho dos pôsteres: " + densityLabel, "densityToggle")
        rxAction("Ordenação padrão", "sort")
        rxAction(rxFlag(m.saved.heroEnabled) + "Destaque na Home", "heroToggle")
    else if page = "accent"
        m.heading.text = "Cor de destaque"
        rxAction(rxFlag(m.saved.accent = "blue") + "Azul", "setAccent", "blue")
        rxAction(rxFlag(m.saved.accent = "purple") + "Roxo", "setAccent", "purple")
        rxAction(rxFlag(m.saved.accent = "green") + "Verde", "setAccent", "green")
        rxAction(rxFlag(m.saved.accent = "orange") + "Laranja", "setAccent", "orange")
    else if page = "playerSettings"
        m.heading.text = "Player"
        rxAction(rxFlag(m.saved.autoplay) + "Maratona: próximo episódio automático", "autoToggle")
        rxAction(rxFlag(m.saved.resume) + "Retomar posição", "resumeToggle")
        m.status.text = "Áudio e legendas: use * durante o vídeo, conforme suporte da TV."
    else if page = "dataSettings"
        m.heading.text = "Dados locais"
        rxAction("Exportar backup Wi-Fi", "backupExport")
        rxAction("Restaurar backup Wi-Fi", "backupImport")
        rxAction(rxFlag(m.saved.artworkCache) + "Cache de imagens locais", "cacheToggle")
        rxAction("Limpar cache de imagens", "clearArtwork")
        rxAction("Limpar cache de metadados", "clearCache")
        rxAction("Limpar histórico e progresso", "clearHistory")
        m.status.text = "Os arquivos de vídeo nunca são excluídos."
        m.info.text = "Favoritos, listas, notas e configurações são armazenados localmente. A Roku possui limite de espaço de registro."
    else if page = "sources"
        m.heading.text = "Pastas e fontes"
        usb = rxArray(m.sources.usb)
        wifi = rxArray(m.sources.wifi)
        rxAction("Atualizar USB / HD" + " (" + rxStringNumber(usb.Count()) + ")", "usb")
        rxAction("Conectar celular (Wi-Fi ou roteador)", "phoneDiscover")
        if m.phonePair<>invalid and not m.phoneConnected then rxAction("Reconectar celular vinculado","phoneReconnect")
        if m.phoneConnected then rxAction("Atualizar biblioteca do celular", "phoneRefresh")
        rxAction("Servidor local manual", "wifi")
        if m.phonePair<>invalid
            rxAction("Desvincular celular", "disconnectWifi")
        else if m.saved.base <> "" then rxAction("Desconectar Wi-Fi" + " (" + rxStringNumber(wifi.Count()) + ")", "disconnectWifi")
        if m.saved.usb then rxAction("Remover biblioteca USB", "removeUsb")
        m.info.text = "Wi-Fi ou roteador do celular. Os vídeos locais não usam dados móveis. Remover uma fonte não apaga arquivos nem progresso."
    else if page = "about"
        m.heading.text = "ReiAnix TV"
        m.status.text = "0.7 • Roku OS"
        rxAction("Informações do dispositivo", "device")
        rxAction("Diagnóstico da biblioteca", "diagnostics")
        m.info.text = "Organizador e reprodutor de mídia local. Sem catálogo de streaming. Player nativo Roku. Metadados opcionais AniList e Kitsu."
    else if page = "diagnostics"
        m.heading.text = "Diagnóstico"
        rxAction("USB: " + rxStringNumber(rxArray(m.sources.usb).Count()), "sources")
        rxAction("Wi-Fi: " + rxStringNumber(rxArray(m.sources.wifi).Count()), "sources")
        rxAction("Animes" + ": " + rxStringNumber(m.groups.Count()), "library")
        rxAction("Registros de metadados" + ": " + rxStringNumber(m.saved.metadata.Count()), "dataSettings")
        rxAction("Tamanho do estado JSON" + ": " + rxStringNumber(Len(FormatJson(m.saved))) + " B", "dataSettings")
        rxAction("Informações do dispositivo", "device")
    else if page = "sort"
        m.heading.text = "Ordenação"
        rxAction(rxFlag(m.saved.sort = "title") + "A–Z", "setSort", "title")
        rxAction(rxFlag(m.saved.sort = "titleDesc") + "Z–A", "setSort", "titleDesc")
        rxAction(rxFlag(m.saved.sort = "added") + "Adicionados recentemente", "setSort", "added")
        rxAction(rxFlag(m.saved.sort = "recent") + "Assistidos recentemente", "setSort", "recent")
        rxAction(rxFlag(m.saved.sort = "rating") + "Nota", "setSort", "rating")
        rxAction(rxFlag(m.saved.sort = "episodes") + "Episódios restantes", "setSort", "episodes")
    else if page = "filter" or page = "tracking"
        m.heading.text = "Acompanhamento"
        states = ["planned", "watching", "completed", "paused", "dropped"]
        titles = ["Planejado", "Assistindo", "Completo", "Pausado", "Abandonado"]
        action = "setTracking"
        if page = "filter"
            action = "setFilter"
            rxAction(rxFlag(m.saved.filter = "all") + "Tudo", action, "all")
            rxAction(rxFlag(m.saved.filter = "unwatched") + "Não assistidos", action, "unwatched")
            rxAction(rxFlag(m.saved.filter = "pinned") + "Fixados", action, "pinned")
        end if
        for i = 0 to states.Count() - 1
            if page = "filter"
                selected = m.saved.filter = states[i]
            else
                selected = rxTracking(m.selected) = states[i]
            end if
            rxAction(rxFlag(selected) + titles[i], action, states[i])
        end for
    else if page = "advancedFilters"
        m.heading.text = "Filtros avançados"
        rxAction("Estado de acompanhamento", "filter")
        rxAction(rxFlag(m.saved.sourceFilter = "all") + "Todas as fontes", "sourceFilter", "all")
        rxAction(rxFlag(m.saved.sourceFilter = "usb") + "USB", "sourceFilter", "usb")
        rxAction(rxFlag(m.saved.sourceFilter = "wifi") + "Wi-Fi", "sourceFilter", "wifi")
        rxAction(rxFlag(m.saved.minRating = 0) + "Qualquer nota", "ratingFilter", 0)
        rxAction(rxFlag(m.saved.minRating = 70) + "★ 70+", "ratingFilter", 70)
        rxAction(rxFlag(m.saved.minRating = 80) + "★ 80+", "ratingFilter", 80)
        rxAction("Gênero" + ": " + m.saved.genreFilter, "genreFilterPage")
        rxAction("Limpar filtros", "clearFilters")
        rxAction("Abrir biblioteca", "library")
    else if page = "genreFilterPage"
        m.heading.text = "Gêneros"
        rxAction(rxFlag(m.saved.genreFilter = "") + "Todos os gêneros", "genreFilter", "")
        for each genre in rxGenreNames()
            rxAction(rxFlag(m.saved.genreFilter = genre) + genre, "genreFilter", genre)
        end for
    else if page = "genres"
        m.heading.text = "Gêneros"
        genres = {}
        for each group in m.groups
            meta = m.saved.metadata[group.id]
            if meta <> invalid
                for each name in rxText(meta.genres).Split(",")
                    clean = name.Trim()
                    if clean <> "" then genres[clean] = true
                end for
            end if
        end for
        for each name in genres
            rxAction(name, "openGenre", name)
        end for
        if genres.Count() = 0 then m.status.text = "Busque metadados nos Detalhes."
    else if page = "assign"
        m.heading.text = "Adicionar a listas"
        for each name in m.saved.collections
            rxAction(rxFlag(m.saved.collections[name].DoesExist(m.selected.id)) + name, "assignCollection", name)
        end for
        if m.saved.collections.Count() = 0 then rxAction("Criar lista", "newCollection")
    else if page = "notes"
        m.heading.text = "Notas e tags"
        rxAction("Editar nota", "note")
        rxAction("Editar tags", "tag")
        m.info.text = rxText(m.saved.notes[m.selected.id])
        m.meta.text = rxText(m.saved.tags[m.selected.id])
    else if page = "metadataPage"
        m.heading.text = "Capas e metadados"
        rxPreview(m.selected)
        rxAction("Buscar no Kitsu", "lookup", "Kitsu")
        rxAction("Buscar no AniList", "lookup", "AniList")
        rxAction("Remover associação local", "clearMetadata")
        m.status.text = "Busca manual; selecione a associação correta."
    end if
end sub
