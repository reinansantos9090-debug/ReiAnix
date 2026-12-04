function rxSettingsPage(page as String) as Boolean
    return page = "settings" or page = "general" or page = "playerSettings" or page = "dataSettings" or page = "sources" or page = "about" or page = "language" or page = "sort" or page = "filter" or page = "genres" or page = "tracking" or page = "assign" or page = "notes" or page = "metadataPage"
end function

function rxFlag(value as Boolean) as String
    if value then return "✓ "
    return "○ "
end function

sub rxBuildSettings(page as String)
    if page = "settings"
        m.heading.text = tr("Configurações", "Settings", "Configuración")
        rxAction(tr("Geral e aparência", "General and appearance", "General y apariencia"), "general")
        rxAction(tr("Player", "Player", "Reproductor"), "playerSettings")
        rxAction(tr("Metadados e dados locais", "Metadata and local data", "Datos y metadatos"), "dataSettings")
        rxAction(tr("Pastas e fontes", "Folders and sources", "Carpetas y fuentes"), "sources")
        rxAction(tr("Sobre", "About", "Acerca de"), "about")
    else if page = "general"
        m.heading.text = tr("Geral", "General", "General")
        rxAction(tr("Tema: ", "Theme: ", "Tema: ") + m.saved.theme, "toggleTheme")
        rxAction(tr("Idioma: ", "Language: ", "Idioma: ") + m.saved.language, "language")
        rxAction(tr("Tamanho dos pôsteres: ", "Poster size: ", "Tamaño de carátula: ") + m.saved.density, "densityToggle")
        rxAction(tr("Ordenação padrão", "Default sort", "Orden predeterminado"), "sort")
    else if page = "language"
        m.heading.text = tr("Idioma", "Language", "Idioma")
        rxAction(rxFlag(m.saved.language = "pt") + "Português (Brasil)", "languageSet", "pt")
        rxAction(rxFlag(m.saved.language = "en") + "English", "languageSet", "en")
        rxAction(rxFlag(m.saved.language = "es") + "Español", "languageSet", "es")
    else if page = "playerSettings"
        m.heading.text = tr("Player", "Player", "Reproductor")
        rxAction(rxFlag(m.saved.autoplay) + tr("Maratona: próximo episódio automático", "Autoplay next episode", "Reproducir siguiente automáticamente"), "autoToggle")
        rxAction(rxFlag(m.saved.resume) + tr("Retomar posição", "Resume position", "Reanudar posición"), "resumeToggle")
        m.status.text = tr("Áudio e legendas: use * durante o vídeo, conforme suporte da TV.", "Audio and subtitles: press * during playback, when supported.", "Audio y subtítulos: pulsa * durante el vídeo.")
    else if page = "dataSettings"
        m.heading.text = tr("Dados locais", "Local data", "Datos locales")
        rxAction(tr("Limpar cache de metadados", "Clear metadata cache", "Borrar metadatos"), "clearCache")
        rxAction(tr("Limpar histórico e progresso", "Clear history and progress", "Borrar historial y progreso"), "clearHistory")
        m.status.text = tr("Os arquivos de vídeo nunca são excluídos.", "Video files are never deleted.", "Los vídeos nunca se eliminan.")
        m.info.text = tr("Favoritos, listas, notas e configurações são armazenados localmente. A Roku possui limite de espaço de registro.", "Favorites, lists, notes and settings are saved locally within Roku registry limits.", "Favoritos, listas, notas y ajustes se guardan localmente.")
    else if page = "sources"
        m.heading.text = tr("Pastas e fontes", "Folders and sources", "Carpetas y fuentes")
        usb = rxArray(m.sources.usb)
        wifi = rxArray(m.sources.wifi)
        rxAction(tr("Atualizar USB / HD", "Refresh USB / drive", "Actualizar USB") + " (" + rxStringNumber(usb.Count()) + ")", "usb")
        rxAction(tr("Conectar celular / servidor local", "Connect phone / local server", "Conectar móvil / servidor local"), "wifi")
        if m.saved.base <> "" then rxAction(tr("Desconectar Wi-Fi", "Disconnect Wi-Fi", "Desconectar Wi-Fi") + " (" + rxStringNumber(wifi.Count()) + ")", "disconnectWifi")
        if m.saved.usb then rxAction(tr("Remover biblioteca USB", "Remove USB library", "Quitar biblioteca USB"), "removeUsb")
        m.info.text = tr("As fontes são somadas. Remover uma fonte não apaga arquivos nem o progresso.", "Sources are combined. Removing a source does not delete files or history.", "Las fuentes se combinan. No se eliminan archivos ni historial.")
    else if page = "about"
        m.heading.text = "ReiAnix TV"
        m.status.text = "0.2 • Roku OS"
        rxAction(tr("Informações do dispositivo", "Device information", "Información del dispositivo"), "device")
        m.info.text = tr("Organizador e reprodutor de mídia local. Sem catálogo de streaming. Player nativo Roku. Metadados opcionais AniList e Kitsu.", "Local media organizer and player. No streaming catalog. Roku native player. Optional AniList and Kitsu metadata.", "Organizador y reproductor local. Sin catálogo de streaming.")
    else if page = "sort"
        m.heading.text = tr("Ordenação", "Sort", "Orden")
        rxAction(rxFlag(m.saved.sort = "title") + "A–Z", "setSort", "title")
        rxAction(rxFlag(m.saved.sort = "titleDesc") + "Z–A", "setSort", "titleDesc")
        rxAction(rxFlag(m.saved.sort = "added") + tr("Adicionados recentemente", "Recently added", "Añadidos recientemente"), "setSort", "added")
        rxAction(rxFlag(m.saved.sort = "recent") + tr("Assistidos recentemente", "Recently watched", "Vistos recientemente"), "setSort", "recent")
        rxAction(rxFlag(m.saved.sort = "rating") + tr("Nota", "Rating", "Nota"), "setSort", "rating")
        rxAction(rxFlag(m.saved.sort = "episodes") + tr("Episódios restantes", "Remaining episodes", "Episodios restantes"), "setSort", "episodes")
    else if page = "filter" or page = "tracking"
        m.heading.text = tr("Acompanhamento", "Watch status", "Seguimiento")
        states = ["planned", "watching", "completed", "paused", "dropped"]
        titles = [tr("Planejado", "Planned", "Planeado"), tr("Assistindo", "Watching", "Viendo"), tr("Completo", "Completed", "Completo"), tr("Pausado", "Paused", "Pausado"), tr("Abandonado", "Dropped", "Abandonado")]
        action = "setTracking"
        if page = "filter"
            action = "setFilter"
            rxAction(rxFlag(m.saved.filter = "all") + tr("Tudo", "All", "Todo"), action, "all")
            rxAction(rxFlag(m.saved.filter = "unwatched") + tr("Não assistidos", "Unwatched", "No vistos"), action, "unwatched")
            rxAction(rxFlag(m.saved.filter = "pinned") + tr("Fixados", "Pinned", "Fijados"), action, "pinned")
        end if
        for i = 0 to states.Count() - 1
            if page = "filter"
                selected = m.saved.filter = states[i]
            else
                selected = rxTracking(m.selected) = states[i]
            end if
            rxAction(rxFlag(selected) + titles[i], action, states[i])
        end for
    else if page = "genres"
        m.heading.text = tr("Gêneros", "Genres", "Géneros")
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
        if genres.Count() = 0 then m.status.text = tr("Busque metadados nos Detalhes.", "Fetch metadata in Details.", "Busca metadatos en Detalles.")
    else if page = "assign"
        m.heading.text = tr("Adicionar a listas", "Add to lists", "Añadir a listas")
        for each name in m.saved.collections
            rxAction(rxFlag(m.saved.collections[name].DoesExist(m.selected.id)) + name, "assignCollection", name)
        end for
        if m.saved.collections.Count() = 0 then rxAction(tr("Criar lista", "Create list", "Crear lista"), "newCollection")
    else if page = "notes"
        m.heading.text = tr("Notas e tags", "Notes and tags", "Notas y etiquetas")
        rxAction(tr("Editar nota", "Edit note", "Editar nota"), "note")
        rxAction(tr("Editar tags", "Edit tags", "Editar etiquetas"), "tag")
        m.info.text = rxText(m.saved.notes[m.selected.id])
        m.meta.text = rxText(m.saved.tags[m.selected.id])
    else if page = "metadataPage"
        m.heading.text = tr("Capas e metadados", "Artwork and metadata", "Carátulas y datos")
        rxPreview(m.selected)
        rxAction(tr("Buscar no Kitsu", "Search Kitsu", "Buscar en Kitsu"), "lookup", "Kitsu")
        rxAction(tr("Buscar no AniList", "Search AniList", "Buscar en AniList"), "lookup", "AniList")
        rxAction(tr("Remover associação local", "Remove local association", "Quitar asociación local"), "clearMetadata")
        m.status.text = tr("Busca manual; os resultados podem precisar de correção.", "Manual lookup; results may require correction.", "Búsqueda manual; puede requerir corrección.")
    end if
end sub
