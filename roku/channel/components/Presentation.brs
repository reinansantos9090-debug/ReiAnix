function rxTextLocale(pt as String, en as String, es as String) as String
    if m.saved.language = "en" then return en
    if m.saved.language = "es" then return es
    if m.saved.language = "pt" then return pt
    translated = m.localStrings[pt.Trim()]
    if translated <> invalid
        suffix = ""
        if Right(pt, 1) = " " then suffix = " "
        return translated + suffix
    end if
    return en
end function

function rxLabels(titles as Object) as Object
    root = CreateObject("roSGNode", "ContentNode")
    for each title in titles
        child = root.CreateChild("ContentNode")
        child.title = title
    end for
    return root
end function

sub rxAction(title as String, action as String, value = invalid as Dynamic)
    m.actions.Push({title: title, action: action, value: value})
end sub

sub rxSetActions()
    titles = []
    for each action in m.actions
        titles.Push(action.title)
    end for
    m.list.content = rxLabels(titles)
    if titles.Count() > 0 then m.list.jumpToItem = 0
end sub

sub rxCard(parent as Object, group as Object)
    item = parent.CreateChild("ContentNode")
    title = group.title
    if m.saved.pinned.DoesExist(group.id) then title = "★ " + title
    item.title = title
    item.shortDescriptionLine1 = title
    if not m.saved.posterTitles then item.shortDescriptionLine1 = ""
    item.HDPosterUrl = rxCover(group)
    item.HDGridPosterUrl = item.HDPosterUrl
end sub

sub rxRefreshMenu()
    m.menu.content = rxLabels([
        rxTextLocale("Início", "Home", "Inicio"),
        rxTextLocale("Biblioteca", "Library", "Biblioteca"),
        rxTextLocale("Pesquisar", "Search", "Buscar"),
        rxTextLocale("Organizar", "Organize", "Organizar"),
        rxTextLocale("Minha lista", "My list", "Mi lista"),
        rxTextLocale("Favoritos", "Favorites", "Favoritos"),
        rxTextLocale("Continuar", "Continue", "Continuar"),
        rxTextLocale("Histórico", "History", "Historial"),
        rxTextLocale("Perfil", "Profile", "Perfil"),
        rxTextLocale("Configurações", "Settings", "Configuración")])
    m.top.FindNode("hint").text = rxTextLocale("OK: abrir  •  Voltar: retornar  •  *: opções", "OK: open  •  Back: return  •  *: options", "OK: abrir  •  Atrás: volver  •  *: opciones")
end sub

sub rxTheme()
    dark = m.saved.theme <> "light"
    if dark
        bg = "0x10131BFF"
        side = "0x191E2AFF"
        fg = "0xFFFFFFFF"
    else
        bg = "0xF0F3F9FF"
        side = "0xD8E1F1FF"
        fg = "0x142033FF"
    end if
    m.top.FindNode("background").color = bg
    m.top.FindNode("sidebar").color = side
    m.heading.color = fg
    m.status.color = fg
    m.info.color = fg
    m.meta.color = fg
    m.top.FindNode("hint").color = fg
    m.menu.color = fg
    m.list.color = fg
    m.grid.caption1Color = fg
    accent = "0x579CFFFF"
    if m.saved.accent = "purple" then accent = "0xA68BFFFF"
    if m.saved.accent = "green" then accent = "0x54C8A0FF"
    if m.saved.accent = "orange" then accent = "0xFFAA66FF"
    m.top.FindNode("brand").color = accent
    m.grid.focusBitmapBlendColor = accent
    ' Row cards have a dark well with a white title; keep contrast on light theme.
    if dark
        m.rails.rowLabelColor = "0xFFFFFFFF"
    else
        m.rails.rowLabelColor = "0x142033FF"
    end if
end sub

sub rxPreview(group as Object)
    m.poster.uri = rxCachedArtwork(rxCover(group))
    m.banner.uri = rxCachedArtwork(rxCover(group, true))
    details = rxStringNumber(group.episodes.Count()) + " " + rxTextLocale("episódios", "episodes", "episodios")
    details = details + Chr(10) + rxStringNumber(group.completed) + " " + rxTextLocale("assistidos", "watched", "vistos")
    if group.seasonCount > 1 then details = details + Chr(10) + rxStringNumber(group.seasonCount) + " " + rxTextLocale("temporadas", "seasons", "temporadas")
    meta = m.saved.metadata[group.id]
    m.info.text = group.title
    if meta <> invalid
        if rxNumber(meta.year) > 0 then details = details + Chr(10) + rxStringNumber(meta.year)
        if rxNumber(meta.score) > 0 then details = details + "  ★ " + rxStringNumber(meta.score) + "/100"
        if rxText(meta.genres) <> "" then details = details + Chr(10) + meta.genres
        description = rxDescription(meta)
        if description <> "" then m.info.text = description
    end if
    m.meta.text = details
end sub

sub rxShow(page as String)
    m.page = page
    m.gridOffset = 0
    m.actions = []
    m.visibleRows = []
    m.sections = []
    m.poster.uri = ""
    m.banner.uri = ""
    m.top.FindNode("profileBorder").visible = false
    m.meta.text = ""
    m.info.text = ""
    m.status.text = ""
    m.hero.visible = false
    m.grid.visible = false
    m.rails.visible = false
    m.catalogPanel.visible = false
    m.listPanel.visible = true
    if page = "home"
        m.heading.text = rxTextLocale("Início", "Home", "Inicio")
        m.sections = rxHomeSections()
        if m.sections.Count() = 0
            m.status.text = rxTextLocale("Adicione uma fonte de animes locais.", "Add a local anime source.", "Añade una fuente local.")
            rxAction(rxTextLocale("Atualizar pendrive / HD", "Scan USB / drive", "Escanear USB"), "usb")
            rxAction(rxTextLocale("Conectar celular pelo Wi-Fi", "Connect phone over Wi-Fi", "Conectar móvil por Wi-Fi"), "wifi")
        else
            m.listPanel.visible = false
            m.catalogPanel.visible = true
            m.rails.visible = true
            m.hero.visible = m.saved.heroEnabled
            if m.saved.heroEnabled
                m.rails.translation = [390, 540]
                m.rails.numRows = 1
                rxHero(m.sections[0].groups[0])
            else
                m.rails.translation = [390, 225]
                m.rails.numRows = 2
            end if
            root = CreateObject("roSGNode", "ContentNode")
            for each section in m.sections
                row = root.CreateChild("ContentNode")
                row.title = section.title
                for each group in section.groups
                    rxCard(row, group)
                end for
            end for
            m.rails.content = root
            m.status.text = rxStringNumber(m.groups.Count()) + " " + rxTextLocale("animes na biblioteca", "anime in library", "animes en biblioteca")
        end if
    else if page = "detail"
        group = m.selected
        if group = invalid then return
        m.heading.text = group.title
        rxPreview(group)
        nextEpisode = rxNext(group)
        if nextEpisode <> invalid then rxAction(rxTextLocale("▶ Assistir / continuar", "▶ Play / resume", "▶ Ver / continuar"), "play", nextEpisode.id)
        rxAction(rxTextLocale("Episódios e temporadas", "Episodes and seasons", "Episodios y temporadas"), "episodes")
        if m.saved.favorites.DoesExist(group.id)
            rxAction(rxTextLocale("Remover dos favoritos", "Remove favorite", "Quitar favorito"), "favorite")
        else
            rxAction(rxTextLocale("Adicionar aos favoritos", "Add favorite", "Añadir favorito"), "favorite")
        end if
        rxAction(rxTextLocale("Fixar / desafixar", "Pin / unpin", "Fijar / desfijar"), "pin")
        rxAction(rxTextLocale("Listas personalizadas", "Custom lists", "Listas personalizadas"), "assign")
        rxAction(rxTextLocale("Estado de acompanhamento", "Watch status", "Estado de seguimiento"), "tracking")
        rxAction(rxTextLocale("Notas e tags", "Notes and tags", "Notas y etiquetas"), "notes")
        rxAction(rxTextLocale("Buscar capas e metadados", "Find artwork and metadata", "Buscar carátulas y datos"), "metadataPage")
        rxAction(rxTextLocale("Ler sinopse", "Read synopsis", "Leer sinopsis"), "synopsis")
        if m.saved.language = "pt" or m.saved.language = "es" then rxAction(rxTextLocale("Traduzir sinopse", "Translate synopsis", "Traducir sinopsis"), "translate")
        rxAction(rxTextLocale("Personagens", "Characters", "Personajes"), "characters")
        rxAction(rxTextLocale("Recomendações locais", "Local recommendations", "Recomendaciones locales"), "recommendations")
        rxAction(rxTextLocale("Minha nota", "My rating", "Mi nota"), "ratingPage")
        rxAction(rxTextLocale("Marcar anime como assistido", "Mark anime watched", "Marcar anime visto"), "complete")
    else if page = "episodes"
        m.heading.text = m.selected.title
        rxPreview(m.selected)
        season = -999
        for each ep in m.selected.episodes
            current = Int(rxNumber(ep.season))
            if current <> season
                season = current
                if season = 0
                    rxAction("── " + rxTextLocale("Especiais", "Specials", "Especiales") + " ──", "noop")
                else
                    rxAction("── " + rxTextLocale("Temporada", "Season", "Temporada") + " " + rxStringNumber(season) + " ──", "noop")
                end if
            end if
            rxAction(rxEpisodeLabel(ep), "episode", ep.id)
        end for
    else if page = "episode"
        ep = m.episodesById[m.episodeId]
        m.heading.text = ep.episode
        rxPreview(m.selected)
        rxAction(rxTextLocale("▶ Assistir / continuar", "▶ Play / resume", "▶ Ver / continuar"), "play", ep.id)
        rxAction(rxTextLocale("Reproduzir do início", "Play from beginning", "Reproducir desde inicio"), "restart", ep.id)
        rxAction(rxTextLocale("Marcar como assistido", "Mark watched", "Marcar visto"), "episodeComplete", ep.id)
        rxAction(rxTextLocale("Marcar como não assistido", "Mark unwatched", "Marcar no visto"), "episodeReset", ep.id)
        rxAction(rxTextLocale("Corrigir título, temporada e episódio", "Edit title, season and episode", "Corregir título, temporada y episodio"), "editEpisode")
        rxAction(rxTextLocale("Cenas favoritas", "Favorite scenes", "Escenas favoritas"), "bookmarks")
        rxAction(rxTextLocale("Salvar posição atual como cena", "Save resume position as scene", "Guardar posición como escena"), "bookmarkAdd")
    else if page = "ratingPage"
        m.heading.text = rxTextLocale("Minha nota", "My rating", "Mi nota")
        for i = 1 to 10
            rxAction(rxFlag(m.saved.userRatings[m.selected.id] = i * 10) + rxStringNumber(i) + "/10", "setUserRating", i * 10)
        end for
        rxAction(rxTextLocale("Remover nota pessoal", "Remove personal rating", "Quitar nota personal"), "clearUserRating")
    else if page = "bookmarks"
        ep = m.episodesById[m.episodeId]
        m.heading.text = rxTextLocale("Cenas favoritas", "Favorite scenes", "Escenas favoritas")
        marks = rxArray(m.saved.bookmarks[ep.id])
        for i = 0 to marks.Count() - 1
            mark = marks[i]
            rxAction(rxStringNumber(mark.seconds) + "s  •  " + rxText(mark.title), "bookmarkPlay", mark.seconds)
        end for
        rxAction(rxTextLocale("Adicionar posição manualmente", "Add position manually", "Añadir posición manualmente"), "bookmarkManual")
        if marks.Count() > 0 then rxAction(rxTextLocale("Remover cenas deste episódio", "Remove scenes from this episode", "Eliminar escenas del episodio"), "bookmarkClear")
    else if page = "editEpisode"
        ep = m.episodesById[m.episodeId]
        m.heading.text = ep.episode
        rxAction(rxTextLocale("Título", "Title", "Título") + ": " + ep.episode, "editTitle")
        rxAction(rxTextLocale("Temporada", "Season", "Temporada") + ": " + rxStringNumber(ep.season), "editSeason")
        rxAction(rxTextLocale("Episódio", "Episode", "Episodio") + ": " + rxStringNumber(ep.number), "editNumber")
        rxAction(rxTextLocale("Restaurar identificação automática", "Restore automatic identification", "Restaurar identificación automática"), "resetEpisodeEdit")
    else if page = "characters"
        m.heading.text = rxTextLocale("Personagens", "Characters", "Personajes")
        rxPreview(m.selected)
        meta = m.saved.metadata[m.selected.id]
        if meta <> invalid
            if meta.provider = "AniList" then rxAction(rxTextLocale("Carregar personagens", "Load characters", "Cargar personajes"), "loadCharacters")
        end if
        if m.charactersGroup = m.selected.id
            for each character in m.characters
                rxAction(character.name + " • " + character.role, "characterInfo", character)
            end for
        end if
        if m.actions.Count() = 0 then m.status.text = rxTextLocale("Associe o anime no AniList primeiro.", "Associate the anime with AniList first.", "Asocia el anime con AniList primero.")
    else if page = "collectionOptions"
        m.heading.text = m.collectionName
        rxAction(rxTextLocale("Renomear lista", "Rename list", "Renombrar lista"), "renameCollection")
        rxAction(rxTextLocale("Organizar ordem", "Reorder list", "Ordenar lista"), "reorderCollection")
        rxAction(rxTextLocale("Excluir lista", "Delete list", "Eliminar lista"), "deleteCollection")
    else if page = "reorderCollection"
        m.heading.text = rxTextLocale("Mover anime para o início", "Move anime to top", "Mover anime al inicio")
        for each group in rxSorted("collection")
            rxAction(group.title, "moveCollection", group.id)
        end for
    else if page = "metadataResults"
        m.heading.text = rxTextLocale("Escolher associação", "Choose match", "Elegir coincidencia")
        m.status.text = rxTextLocale("Confirme o anime correto antes de salvar.", "Confirm the correct anime before saving.", "Confirma el anime correcto.")
        for i = 0 to m.metadataCandidates.Count() - 1
            candidate = m.metadataCandidates[i]
            label = candidate.title
            if rxNumber(candidate.year) > 0 then label = label + " (" + rxStringNumber(candidate.year) + ")"
            rxAction(label, "acceptMetadata", i)
        end for
        rxAction(rxTextLocale("Cancelar", "Cancel", "Cancelar"), "metadataPage")
    else if page = "organize"
        m.heading.text = rxTextLocale("Organizar", "Organize", "Organizar")
        rxAction(rxTextLocale("Ordenação", "Sort", "Orden"), "sort")
        rxAction(rxTextLocale("Filtrar biblioteca", "Filter library", "Filtrar biblioteca"), "filter")
        rxAction(rxTextLocale("Filtros avançados", "Advanced filters", "Filtros avanzados"), "advancedFilters")
        rxAction(rxTextLocale("Gêneros", "Genres", "Géneros"), "genres")
        rxAction(rxTextLocale("Listas personalizadas", "Custom lists", "Listas personalizadas"), "collections")
        rxAction(rxTextLocale("Pastas e fontes", "Folders and sources", "Carpetas y fuentes"), "sources")
    else if page = "collections"
        m.heading.text = rxTextLocale("Minha lista", "My list", "Mi lista")
        rxAction(rxTextLocale("+ Criar lista", "+ Create list", "+ Crear lista"), "newCollection")
        for each name in rxCollectionNames()
            rxAction(name + " (" + rxStringNumber(m.saved.collections[name].Count()) + ")", "openCollection", name)
        end for
    else if page = "profile"
        m.heading.text = m.saved.profileName
        rxProfileArtwork()
        rxAction(rxTextLocale("Editar perfil", "Edit profile", "Editar perfil"), "editProfile")
        rxAction(rxTextLocale("Jornada do colecionador", "Collector journey", "Viaje del coleccionista"), "journey")
        complete = 0
        for each group in m.groups
            complete = complete + group.completed
        end for
        m.status.text = rxTextLocale("Estatísticas deste dispositivo", "Statistics on this device", "Estadísticas de este dispositivo")
        rxAction(rxTextLocale("Animes", "Anime", "Anime") + ": " + rxStringNumber(m.groups.Count()), "library")
        rxAction(rxTextLocale("Vídeos", "Videos", "Vídeos") + ": " + rxStringNumber(m.rows.Count()), "library")
        rxAction(rxTextLocale("Episódios assistidos", "Watched episodes", "Episodios vistos") + ": " + rxStringNumber(complete), "history")
        rxAction(rxTextLocale("Favoritos", "Favorites", "Favoritos") + ": " + rxStringNumber(m.saved.favorites.Count()), "favorites")
        rxAction(rxTextLocale("Minhas listas", "My lists", "Mis listas"), "collections")
    else if page = "editProfile"
        m.heading.text = rxTextLocale("Personalizar perfil", "Customize profile", "Personalizar perfil")
        rxProfileArtwork()
        rxAction(rxTextLocale("Nome", "Name", "Nombre") + ": " + m.saved.profileName, "profileName")
        rxAction(rxTextLocale("Avatar", "Avatar", "Avatar"), "profileAvatar")
        rxAction(rxTextLocale("Papel de parede", "Wallpaper", "Fondo de pantalla"), "profileWallpaper")
        rxAction(rxTextLocale("Moldura do perfil", "Profile frame", "Marco de perfil"), "profileFrames")
        rxAction(rxTextLocale("Cor de destaque", "Accent color", "Color de acento"), "accent")
    else if page = "profileFrames"
        m.heading.text = rxTextLocale("Moldura do perfil", "Profile frame", "Marco de perfil")
        rxProfileArtwork()
        rxAction(rxFlag(m.saved.profileFrame = "classic") + rxTextLocale("Clássica", "Classic", "Clásico"), "profileFrame", "classic")
        rxAction(rxFlag(m.saved.profileFrame = "gold") + rxTextLocale("Dourada", "Gold", "Dorado"), "profileFrame", "gold")
        rxAction(rxFlag(m.saved.profileFrame = "purple") + rxTextLocale("Roxa", "Purple", "Morado"), "profileFrame", "purple")
        rxAction(rxFlag(m.saved.profileFrame = "none") + rxTextLocale("Sem moldura", "No frame", "Sin marco"), "profileFrame", "none")
    else if page = "profileArtwork"
        m.heading.text = rxTextLocale("Selecionar arte da biblioteca", "Choose library artwork", "Seleccionar arte de biblioteca")
        rxAction(rxTextLocale("Padrão ReiAnix", "ReiAnix default", "Predeterminado ReiAnix"), "profileArtworkSet", "")
        choices = rxSorted("all")
        for each group in choices
            if m.actions.Count() >= 201 then exit for
            rxAction(group.title, "profileArtworkSet", group.id)
        end for
    else if page = "journey"
        m.heading.text = rxTextLocale("Jornada do colecionador", "Collector journey", "Viaje del coleccionista")
        watched = 0
        completed = 0
        for each group in m.groups
            watched = watched + group.completed
            if group.unwatched = 0 then completed = completed + 1
        end for
        rxAction(rxTextLocale("Primeiro anime", "First anime", "Primer anime") + " • " + rxStringNumber(m.groups.Count()) + "/1", "library")
        rxAction(rxTextLocale("10 episódios", "10 episodes", "10 episodios") + " • " + rxStringNumber(watched) + "/10", "history")
        rxAction(rxTextLocale("100 episódios", "100 episodes", "100 episodios") + " • " + rxStringNumber(watched) + "/100", "history")
        rxAction(rxTextLocale("10 animes completos", "10 completed anime", "10 animes completos") + " • " + rxStringNumber(completed) + "/10", "library")
    else if rxSettingsPage(page)
        rxBuildSettings(page)
    else
        m.heading.text = rxPageTitle(page)
        if page = "recommendations"
            m.visibleRows = rxRecommendations(m.selected)
        else
            m.visibleRows = rxSorted(page)
        end if
        m.status.text = rxStringNumber(m.visibleRows.Count()) + " " + rxTextLocale("resultados", "results", "resultados")
        if page = "search" then m.status.text = m.status.text + "  •  " + m.query
        if m.visibleRows.Count() = 0
            rxAction(rxTextLocale("Abrir fontes de mídia", "Open media sources", "Abrir fuentes"), "sources")
            if page = "search" then rxAction(rxTextLocale("Nova pesquisa", "New search", "Nueva búsqueda"), "search")
        else
            m.listPanel.visible = false
            m.catalogPanel.visible = true
            m.grid.visible = true
            if m.saved.density = "large"
                m.grid.numColumns = 4
                m.grid.basePosterSize = [290, 435]
                m.grid.numRows = 1
            else
                m.grid.numColumns = 5
                m.grid.basePosterSize = [228, 342]
                m.grid.numRows = 2
            end if
            rxBuildGrid()
        end if
    end if
    if m.listPanel.visible then rxSetActions()
end sub

function rxPageTitle(page as String) as String
    if page = "library" then return rxTextLocale("Biblioteca", "Library", "Biblioteca")
    if page = "search" then return rxTextLocale("Pesquisar", "Search", "Buscar")
    if page = "favorites" then return rxTextLocale("Favoritos", "Favorites", "Favoritos")
    if page = "continue" then return rxTextLocale("Continuar assistindo", "Continue watching", "Seguir viendo")
    if page = "history" then return rxTextLocale("Histórico", "History", "Historial")
    if page = "collection" then return m.collectionName
    if page = "genre" then return m.genre
    if page = "recommendations" then return rxTextLocale("Recomendações locais", "Local recommendations", "Recomendaciones locales")
    return page
end function

sub rxFocusContent()
    if m.rails.visible
        m.rails.SetFocus(true)
    else if m.grid.visible
        m.grid.SetFocus(true)
    else
        m.list.SetFocus(true)
    end if
end sub

sub rxOpenGroup(group as Object)
    m.returnPage = m.page
    m.selected = group
    rxShow("detail")
    rxFocusContent()
    rxPrepareArtwork(group)
end sub

sub rxBuildGrid()
    root = CreateObject("roSGNode", "ContentNode")
    last = m.gridOffset + 119
    if last >= m.visibleRows.Count() then last = m.visibleRows.Count() - 1
    if last < m.gridOffset then return
    for i = m.gridOffset to last
        rxCard(root, m.visibleRows[i])
    end for
    m.grid.content = root
    m.grid.jumpToItem = 0
    m.status.text = rxStringNumber(m.gridOffset + 1) + "–" + rxStringNumber(last + 1) + " / " + rxStringNumber(m.visibleRows.Count())
    if m.visibleRows.Count() > 120 then m.status.text = m.status.text + "  •  << / >>"
end sub

sub rxHero(group as Object)
    m.heroPoster.uri = rxCover(group, true)
    if m.heroPoster.uri = "" then m.heroPoster.uri = rxCover(group)
    m.heroTitle.text = group.title
    text = rxStringNumber(group.episodes.Count()) + " " + rxTextLocale("episódios", "episodes", "episodios")
    if group.rating > 0 then text = text + "  •  ★ " + rxStringNumber(group.rating) + "/100"
    meta = m.saved.metadata[group.id]
    if meta <> invalid
        description = rxDescription(meta)
        if description <> "" then text = text + Chr(10) + description
    end if
    m.heroText.text = text
end sub

sub onHeroFocus()
    if m.page <> "home" or not m.hero.visible then return
    pair = m.rails.rowItemFocused
    if pair.Count() < 2 then return
    if pair[0] < 0 or pair[0] >= m.sections.Count() then return
    groups = m.sections[pair[0]].groups
    if pair[1] >= 0 and pair[1] < groups.Count() then rxHero(groups[pair[1]])
end sub

sub rxProfileArtwork()
    m.poster.uri = "pkg:/images/icon-hd.png"
    avatar = m.byId[m.saved.profileAvatar]
    if avatar <> invalid then m.poster.uri = rxCover(avatar)
    wallpaper = m.byId[m.saved.profileWallpaper]
    if wallpaper <> invalid
        m.banner.uri = rxCover(wallpaper, true)
        if m.banner.uri = "" then m.banner.uri = rxCover(wallpaper)
    else
        m.banner.uri = "pkg:/images/splash-hd.png"
    end if
    border = m.top.FindNode("profileBorder")
    border.visible = m.saved.profileFrame <> "none"
    color = "0x579CFFFF"
    if m.saved.profileFrame = "gold" then color = "0xFFCD77FF"
    if m.saved.profileFrame = "purple" then color = "0xA68BFFFF"
    border.color = color
end sub
