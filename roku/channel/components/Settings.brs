function rxSettingsPage(page as String) as Boolean
    return page = "diagnostics" or page = "advancedFilters" or page = "genreFilterPage" or page = "accent" or page = "settings" or page = "general" or page = "playerSettings" or page = "dataSettings" or page = "sources" or page = "about" or page = "language" or page = "sort" or page = "filter" or page = "genres" or page = "tracking" or page = "assign" or page = "notes" or page = "metadataPage"
end function

function rxFlag(value as Boolean) as String
    if value then return "✓ "
    return "○ "
end function

sub rxBuildSettings(page as String)
    if page = "settings"
        m.heading.text = rxTextLocale("Configurações", "Settings", "Configuración")
        rxAction(rxTextLocale("Geral e aparência", "General and appearance", "General y apariencia"), "general")
        rxAction(rxTextLocale("Player", "Player", "Reproductor"), "playerSettings")
        rxAction(rxTextLocale("Metadados e dados locais", "Metadata and local data", "Datos y metadatos"), "dataSettings")
        rxAction(rxTextLocale("Pastas e fontes", "Folders and sources", "Carpetas y fuentes"), "sources")
        rxAction(rxTextLocale("Sobre", "About", "Acerca de"), "about")
    else if page = "general"
        m.heading.text = rxTextLocale("Geral", "General", "General")
        rxAction(rxTextLocale("Tema: ", "Theme: ", "Tema: ") + m.saved.theme, "toggleTheme")
        rxAction(rxTextLocale("Idioma: ", "Language: ", "Idioma: ") + m.saved.language, "language")
        rxAction(rxTextLocale("Cor de destaque", "Accent color", "Color de acento"), "accent")
        rxAction(rxTextLocale("Tamanho dos pôsteres: ", "Poster size: ", "Tamaño de carátula: ") + m.saved.density, "densityToggle")
        rxAction(rxTextLocale("Ordenação padrão", "Default sort", "Orden predeterminado"), "sort")
        rxAction(rxFlag(m.saved.heroEnabled) + rxTextLocale("Destaque na Home", "Featured home banner", "Destacado en inicio"), "heroToggle")
    else if page = "accent"
        m.heading.text = rxTextLocale("Cor de destaque", "Accent color", "Color de acento")
        rxAction(rxFlag(m.saved.accent = "blue") + rxTextLocale("Azul", "Blue", "Azul"), "setAccent", "blue")
        rxAction(rxFlag(m.saved.accent = "purple") + rxTextLocale("Roxo", "Purple", "Morado"), "setAccent", "purple")
        rxAction(rxFlag(m.saved.accent = "green") + rxTextLocale("Verde", "Green", "Verde"), "setAccent", "green")
        rxAction(rxFlag(m.saved.accent = "orange") + rxTextLocale("Laranja", "Orange", "Naranja"), "setAccent", "orange")
    else if page = "language"
        m.heading.text = rxTextLocale("Idioma", "Language", "Idioma")
        for each language in rxLanguages()
            rxAction(rxFlag(m.saved.language = language[0]) + language[1], "languageSet", language[0])
        end for
        m.info.text = rxTextLocale("Traduções Android reaproveitadas quando disponíveis; demais textos em inglês.", "Android translations reused where available; unmatched text falls back to English.", "Traducciones Android reutilizadas; el resto aparece en inglés.")
    else if page = "playerSettings"
        m.heading.text = rxTextLocale("Player", "Player", "Reproductor")
        rxAction(rxFlag(m.saved.autoplay) + rxTextLocale("Maratona: próximo episódio automático", "Autoplay next episode", "Reproducir siguiente automáticamente"), "autoToggle")
        rxAction(rxFlag(m.saved.resume) + rxTextLocale("Retomar posição", "Resume position", "Reanudar posición"), "resumeToggle")
        m.status.text = rxTextLocale("Áudio e legendas: use * durante o vídeo, conforme suporte da TV.", "Audio and subtitles: press * during playback, when supported.", "Audio y subtítulos: pulsa * durante el vídeo.")
    else if page = "dataSettings"
        m.heading.text = rxTextLocale("Dados locais", "Local data", "Datos locales")
        rxAction(rxTextLocale("Exportar backup Wi-Fi", "Export Wi-Fi backup", "Exportar copia Wi-Fi"), "backupExport")
        rxAction(rxTextLocale("Restaurar backup Wi-Fi", "Restore Wi-Fi backup", "Restaurar copia Wi-Fi"), "backupImport")
        rxAction(rxFlag(m.saved.artworkCache) + rxTextLocale("Cache de imagens locais", "Local image cache", "Caché de imágenes locales"), "cacheToggle")
        rxAction(rxTextLocale("Limpar cache de imagens", "Clear image cache", "Borrar caché de imágenes"), "clearArtwork")
        rxAction(rxTextLocale("Limpar cache de metadados", "Clear metadata cache", "Borrar metadatos"), "clearCache")
        rxAction(rxTextLocale("Limpar histórico e progresso", "Clear history and progress", "Borrar historial y progreso"), "clearHistory")
        m.status.text = rxTextLocale("Os arquivos de vídeo nunca são excluídos.", "Video files are never deleted.", "Los vídeos nunca se eliminan.")
        m.info.text = rxTextLocale("Favoritos, listas, notas e configurações são armazenados localmente. A Roku possui limite de espaço de registro.", "Favorites, lists, notes and settings are saved locally within Roku registry limits.", "Favoritos, listas, notas y ajustes se guardan localmente.")
    else if page = "sources"
        m.heading.text = rxTextLocale("Pastas e fontes", "Folders and sources", "Carpetas y fuentes")
        usb = rxArray(m.sources.usb)
        wifi = rxArray(m.sources.wifi)
        rxAction(rxTextLocale("Atualizar USB / HD", "Refresh USB / drive", "Actualizar USB") + " (" + rxStringNumber(usb.Count()) + ")", "usb")
        rxAction(rxTextLocale("Conectar celular / servidor local", "Connect phone / local server", "Conectar móvil / servidor local"), "wifi")
        if m.saved.base <> "" then rxAction(rxTextLocale("Desconectar Wi-Fi", "Disconnect Wi-Fi", "Desconectar Wi-Fi") + " (" + rxStringNumber(wifi.Count()) + ")", "disconnectWifi")
        if m.saved.usb then rxAction(rxTextLocale("Remover biblioteca USB", "Remove USB library", "Quitar biblioteca USB"), "removeUsb")
        m.info.text = rxTextLocale("As fontes são somadas. Remover uma fonte não apaga arquivos nem o progresso.", "Sources are combined. Removing a source does not delete files or history.", "Las fuentes se combinan. No se eliminan archivos ni historial.")
    else if page = "about"
        m.heading.text = "ReiAnix TV"
        m.status.text = "0.5 • Roku OS"
        rxAction(rxTextLocale("Informações do dispositivo", "Device information", "Información del dispositivo"), "device")
        rxAction(rxTextLocale("Diagnóstico da biblioteca", "Library diagnostics", "Diagnóstico de biblioteca"), "diagnostics")
        m.info.text = rxTextLocale("Organizador e reprodutor de mídia local. Sem catálogo de streaming. Player nativo Roku. Metadados opcionais AniList e Kitsu.", "Local media organizer and player. No streaming catalog. Roku native player. Optional AniList and Kitsu metadata.", "Organizador y reproductor local. Sin catálogo de streaming.")
    else if page = "diagnostics"
        m.heading.text = rxTextLocale("Diagnóstico", "Diagnostics", "Diagnóstico")
        rxAction("USB: " + rxStringNumber(rxArray(m.sources.usb).Count()), "sources")
        rxAction("Wi-Fi: " + rxStringNumber(rxArray(m.sources.wifi).Count()), "sources")
        rxAction(rxTextLocale("Animes", "Anime", "Anime") + ": " + rxStringNumber(m.groups.Count()), "library")
        rxAction(rxTextLocale("Registros de metadados", "Metadata records", "Registros de metadatos") + ": " + rxStringNumber(m.saved.metadata.Count()), "dataSettings")
        rxAction(rxTextLocale("Tamanho do estado JSON", "JSON state size", "Tamaño de estado JSON") + ": " + rxStringNumber(Len(FormatJson(m.saved))) + " B", "dataSettings")
        rxAction(rxTextLocale("Informações do dispositivo", "Device information", "Información del dispositivo"), "device")
    else if page = "sort"
        m.heading.text = rxTextLocale("Ordenação", "Sort", "Orden")
        rxAction(rxFlag(m.saved.sort = "title") + "A–Z", "setSort", "title")
        rxAction(rxFlag(m.saved.sort = "titleDesc") + "Z–A", "setSort", "titleDesc")
        rxAction(rxFlag(m.saved.sort = "added") + rxTextLocale("Adicionados recentemente", "Recently added", "Añadidos recientemente"), "setSort", "added")
        rxAction(rxFlag(m.saved.sort = "recent") + rxTextLocale("Assistidos recentemente", "Recently watched", "Vistos recientemente"), "setSort", "recent")
        rxAction(rxFlag(m.saved.sort = "rating") + rxTextLocale("Nota", "Rating", "Nota"), "setSort", "rating")
        rxAction(rxFlag(m.saved.sort = "episodes") + rxTextLocale("Episódios restantes", "Remaining episodes", "Episodios restantes"), "setSort", "episodes")
    else if page = "filter" or page = "tracking"
        m.heading.text = rxTextLocale("Acompanhamento", "Watch status", "Seguimiento")
        states = ["planned", "watching", "completed", "paused", "dropped"]
        titles = [rxTextLocale("Planejado", "Planned", "Planeado"), rxTextLocale("Assistindo", "Watching", "Viendo"), rxTextLocale("Completo", "Completed", "Completo"), rxTextLocale("Pausado", "Paused", "Pausado"), rxTextLocale("Abandonado", "Dropped", "Abandonado")]
        action = "setTracking"
        if page = "filter"
            action = "setFilter"
            rxAction(rxFlag(m.saved.filter = "all") + rxTextLocale("Tudo", "All", "Todo"), action, "all")
            rxAction(rxFlag(m.saved.filter = "unwatched") + rxTextLocale("Não assistidos", "Unwatched", "No vistos"), action, "unwatched")
            rxAction(rxFlag(m.saved.filter = "pinned") + rxTextLocale("Fixados", "Pinned", "Fijados"), action, "pinned")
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
        m.heading.text = rxTextLocale("Filtros avançados", "Advanced filters", "Filtros avanzados")
        rxAction(rxTextLocale("Estado de acompanhamento", "Watch status", "Estado de seguimiento"), "filter")
        rxAction(rxFlag(m.saved.sourceFilter = "all") + rxTextLocale("Todas as fontes", "All sources", "Todas las fuentes"), "sourceFilter", "all")
        rxAction(rxFlag(m.saved.sourceFilter = "usb") + "USB", "sourceFilter", "usb")
        rxAction(rxFlag(m.saved.sourceFilter = "wifi") + "Wi-Fi", "sourceFilter", "wifi")
        rxAction(rxFlag(m.saved.minRating = 0) + rxTextLocale("Qualquer nota", "Any rating", "Cualquier nota"), "ratingFilter", 0)
        rxAction(rxFlag(m.saved.minRating = 70) + "★ 70+", "ratingFilter", 70)
        rxAction(rxFlag(m.saved.minRating = 80) + "★ 80+", "ratingFilter", 80)
        rxAction(rxTextLocale("Gênero", "Genre", "Género") + ": " + m.saved.genreFilter, "genreFilterPage")
        rxAction(rxTextLocale("Limpar filtros", "Clear filters", "Borrar filtros"), "clearFilters")
        rxAction(rxTextLocale("Abrir biblioteca", "Open library", "Abrir biblioteca"), "library")
    else if page = "genreFilterPage"
        m.heading.text = rxTextLocale("Gêneros", "Genres", "Géneros")
        rxAction(rxFlag(m.saved.genreFilter = "") + rxTextLocale("Todos os gêneros", "All genres", "Todos los géneros"), "genreFilter", "")
        for each genre in rxGenreNames()
            rxAction(rxFlag(m.saved.genreFilter = genre) + genre, "genreFilter", genre)
        end for
    else if page = "genres"
        m.heading.text = rxTextLocale("Gêneros", "Genres", "Géneros")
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
        if genres.Count() = 0 then m.status.text = rxTextLocale("Busque metadados nos Detalhes.", "Fetch metadata in Details.", "Busca metadatos en Detalles.")
    else if page = "assign"
        m.heading.text = rxTextLocale("Adicionar a listas", "Add to lists", "Añadir a listas")
        for each name in m.saved.collections
            rxAction(rxFlag(m.saved.collections[name].DoesExist(m.selected.id)) + name, "assignCollection", name)
        end for
        if m.saved.collections.Count() = 0 then rxAction(rxTextLocale("Criar lista", "Create list", "Crear lista"), "newCollection")
    else if page = "notes"
        m.heading.text = rxTextLocale("Notas e tags", "Notes and tags", "Notas y etiquetas")
        rxAction(rxTextLocale("Editar nota", "Edit note", "Editar nota"), "note")
        rxAction(rxTextLocale("Editar tags", "Edit tags", "Editar etiquetas"), "tag")
        m.info.text = rxText(m.saved.notes[m.selected.id])
        m.meta.text = rxText(m.saved.tags[m.selected.id])
    else if page = "metadataPage"
        m.heading.text = rxTextLocale("Capas e metadados", "Artwork and metadata", "Carátulas y datos")
        rxPreview(m.selected)
        rxAction(rxTextLocale("Buscar no Kitsu", "Search Kitsu", "Buscar en Kitsu"), "lookup", "Kitsu")
        rxAction(rxTextLocale("Buscar no AniList", "Search AniList", "Buscar en AniList"), "lookup", "AniList")
        rxAction(rxTextLocale("Remover associação local", "Remove local association", "Quitar asociación local"), "clearMetadata")
        m.status.text = rxTextLocale("Busca manual; selecione a associação correta.", "Manual lookup; results may require correction.", "Búsqueda manual; puede requerir corrección.")
    end if
end sub
