function tr(pt as String, en as String, es as String) as String
    if m.saved.language = "en" then return en
    if m.saved.language = "es" then return es
    return pt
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
    item.HDPosterUrl = rxCover(group)
    item.HDGridPosterUrl = item.HDPosterUrl
end sub

sub rxRefreshMenu()
    m.menu.content = rxLabels([
        tr("Início", "Home", "Inicio"),
        tr("Biblioteca", "Library", "Biblioteca"),
        tr("Pesquisar", "Search", "Buscar"),
        tr("Organizar", "Organize", "Organizar"),
        tr("Minha lista", "My list", "Mi lista"),
        tr("Favoritos", "Favorites", "Favoritos"),
        tr("Continuar", "Continue", "Continuar"),
        tr("Histórico", "History", "Historial"),
        tr("Perfil", "Profile", "Perfil"),
        tr("Configurações", "Settings", "Configuración")])
    m.top.FindNode("hint").text = tr("OK: abrir  •  Voltar: retornar  •  *: opções", "OK: open  •  Back: return  •  *: options", "OK: abrir  •  Atrás: volver  •  *: opciones")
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
    ' Row cards have a dark well with a white title; keep contrast on light theme.
    if dark
        m.rails.rowLabelColor = "0xFFFFFFFF"
    else
        m.rails.rowLabelColor = "0x142033FF"
    end if
end sub

sub rxPreview(group as Object)
    m.poster.uri = rxCover(group)
    m.banner.uri = rxCover(group, true)
    details = rxStringNumber(group.episodes.Count()) + " " + tr("episódios", "episodes", "episodios")
    details = details + Chr(10) + rxStringNumber(group.completed) + " " + tr("assistidos", "watched", "vistos")
    if group.seasonCount > 1 then details = details + Chr(10) + rxStringNumber(group.seasonCount) + " " + tr("temporadas", "seasons", "temporadas")
    meta = m.saved.metadata[group.id]
    m.info.text = group.title
    if meta <> invalid
        if rxNumber(meta.year) > 0 then details = details + Chr(10) + rxStringNumber(meta.year)
        if rxNumber(meta.score) > 0 then details = details + "  ★ " + rxStringNumber(meta.score) + "/100"
        if rxText(meta.genres) <> "" then details = details + Chr(10) + meta.genres
        if rxText(meta.description) <> "" then m.info.text = meta.description
    end if
    m.meta.text = details
end sub

sub rxShow(page as String)
    m.page = page
    m.actions = []
    m.visibleRows = []
    m.sections = []
    m.poster.uri = ""
    m.banner.uri = ""
    m.meta.text = ""
    m.info.text = ""
    m.status.text = ""
    m.grid.visible = false
    m.rails.visible = false
    m.catalogPanel.visible = false
    m.listPanel.visible = true
    if page = "home"
        m.heading.text = tr("Início", "Home", "Inicio")
        m.sections = rxHomeSections()
        if m.sections.Count() = 0
            m.status.text = tr("Adicione uma fonte de animes locais.", "Add a local anime source.", "Añade una fuente local.")
            rxAction(tr("Atualizar pendrive / HD", "Scan USB / drive", "Escanear USB"), "usb")
            rxAction(tr("Conectar celular pelo Wi-Fi", "Connect phone over Wi-Fi", "Conectar móvil por Wi-Fi"), "wifi")
        else
            m.listPanel.visible = false
            m.catalogPanel.visible = true
            m.rails.visible = true
            root = CreateObject("roSGNode", "ContentNode")
            for each section in m.sections
                row = root.CreateChild("ContentNode")
                row.title = section.title
                for each group in section.groups
                    rxCard(row, group)
                end for
            end for
            m.rails.content = root
            m.status.text = rxStringNumber(m.groups.Count()) + " " + tr("animes na biblioteca", "anime in library", "animes en biblioteca")
        end if
    else if page = "detail"
        group = m.selected
        if group = invalid then return
        m.heading.text = group.title
        rxPreview(group)
        nextEpisode = rxNext(group)
        if nextEpisode <> invalid then rxAction(tr("▶ Assistir / continuar", "▶ Play / resume", "▶ Ver / continuar"), "play", nextEpisode.id)
        rxAction(tr("Episódios e temporadas", "Episodes and seasons", "Episodios y temporadas"), "episodes")
        if m.saved.favorites.DoesExist(group.id)
            rxAction(tr("Remover dos favoritos", "Remove favorite", "Quitar favorito"), "favorite")
        else
            rxAction(tr("Adicionar aos favoritos", "Add favorite", "Añadir favorito"), "favorite")
        end if
        rxAction(tr("Fixar / desafixar", "Pin / unpin", "Fijar / desfijar"), "pin")
        rxAction(tr("Listas personalizadas", "Custom lists", "Listas personalizadas"), "assign")
        rxAction(tr("Estado de acompanhamento", "Watch status", "Estado de seguimiento"), "tracking")
        rxAction(tr("Notas e tags", "Notes and tags", "Notas y etiquetas"), "notes")
        rxAction(tr("Buscar capas e metadados", "Find artwork and metadata", "Buscar carátulas y datos"), "metadataPage")
        rxAction(tr("Ler sinopse", "Read synopsis", "Leer sinopsis"), "synopsis")
        rxAction(tr("Marcar anime como assistido", "Mark anime watched", "Marcar anime visto"), "complete")
    else if page = "episodes"
        m.heading.text = m.selected.title
        rxPreview(m.selected)
        season = -999
        for each ep in m.selected.episodes
            current = Int(rxNumber(ep.season))
            if current <> season
                season = current
                rxAction("── " + tr("Temporada", "Season", "Temporada") + " " + rxStringNumber(season) + " ──", "noop")
            end if
            rxAction(rxEpisodeLabel(ep), "episode", ep.id)
        end for
    else if page = "episode"
        ep = m.episodesById[m.episodeId]
        m.heading.text = ep.episode
        rxPreview(m.selected)
        rxAction(tr("▶ Assistir / continuar", "▶ Play / resume", "▶ Ver / continuar"), "play", ep.id)
        rxAction(tr("Reproduzir do início", "Play from beginning", "Reproducir desde inicio"), "restart", ep.id)
        rxAction(tr("Marcar como assistido", "Mark watched", "Marcar visto"), "episodeComplete", ep.id)
        rxAction(tr("Marcar como não assistido", "Mark unwatched", "Marcar no visto"), "episodeReset", ep.id)
    else if page = "metadataResults"
        m.heading.text = tr("Escolher associação", "Choose match", "Elegir coincidencia")
        m.status.text = tr("Confirme o anime correto antes de salvar.", "Confirm the correct anime before saving.", "Confirma el anime correcto.")
        for i = 0 to m.metadataCandidates.Count() - 1
            candidate = m.metadataCandidates[i]
            label = candidate.title
            if rxNumber(candidate.year) > 0 then label = label + " (" + rxStringNumber(candidate.year) + ")"
            rxAction(label, "acceptMetadata", i)
        end for
        rxAction(tr("Cancelar", "Cancel", "Cancelar"), "metadataPage")
    else if page = "organize"
        m.heading.text = tr("Organizar", "Organize", "Organizar")
        rxAction(tr("Ordenação", "Sort", "Orden"), "sort")
        rxAction(tr("Filtrar biblioteca", "Filter library", "Filtrar biblioteca"), "filter")
        rxAction(tr("Gêneros", "Genres", "Géneros"), "genres")
        rxAction(tr("Listas personalizadas", "Custom lists", "Listas personalizadas"), "collections")
        rxAction(tr("Pastas e fontes", "Folders and sources", "Carpetas y fuentes"), "sources")
    else if page = "collections"
        m.heading.text = tr("Minha lista", "My list", "Mi lista")
        rxAction(tr("+ Criar lista", "+ Create list", "+ Crear lista"), "newCollection")
        for each name in m.saved.collections
            rxAction(name + " (" + rxStringNumber(m.saved.collections[name].Count()) + ")", "openCollection", name)
        end for
    else if page = "profile"
        m.heading.text = tr("Perfil", "Profile", "Perfil")
        complete = 0
        for each group in m.groups
            complete = complete + group.completed
        end for
        m.status.text = tr("Estatísticas deste dispositivo", "Statistics on this device", "Estadísticas de este dispositivo")
        rxAction(tr("Animes", "Anime", "Anime") + ": " + rxStringNumber(m.groups.Count()), "library")
        rxAction(tr("Vídeos", "Videos", "Vídeos") + ": " + rxStringNumber(m.rows.Count()), "library")
        rxAction(tr("Episódios assistidos", "Watched episodes", "Episodios vistos") + ": " + rxStringNumber(complete), "history")
        rxAction(tr("Favoritos", "Favorites", "Favoritos") + ": " + rxStringNumber(m.saved.favorites.Count()), "favorites")
        rxAction(tr("Minhas listas", "My lists", "Mis listas"), "collections")
    else if rxSettingsPage(page)
        rxBuildSettings(page)
    else
        m.heading.text = rxPageTitle(page)
        m.visibleRows = rxSorted(page)
        m.status.text = rxStringNumber(m.visibleRows.Count()) + " " + tr("resultados", "results", "resultados")
        if page = "search" then m.status.text = m.status.text + "  •  " + m.query
        if m.visibleRows.Count() = 0
            rxAction(tr("Abrir fontes de mídia", "Open media sources", "Abrir fuentes"), "sources")
            if page = "search" then rxAction(tr("Nova pesquisa", "New search", "Nueva búsqueda"), "search")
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
            root = CreateObject("roSGNode", "ContentNode")
            for each group in m.visibleRows
                rxCard(root, group)
            end for
            m.grid.content = root
        end if
    end if
    if m.listPanel.visible then rxSetActions()
end sub

function rxPageTitle(page as String) as String
    if page = "library" then return tr("Biblioteca", "Library", "Biblioteca")
    if page = "search" then return tr("Pesquisar", "Search", "Buscar")
    if page = "favorites" then return tr("Favoritos", "Favorites", "Favoritos")
    if page = "continue" then return tr("Continuar assistindo", "Continue watching", "Seguir viendo")
    if page = "history" then return tr("Histórico", "History", "Historial")
    if page = "collection" then return m.collectionName
    if page = "genre" then return m.genre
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
end sub
