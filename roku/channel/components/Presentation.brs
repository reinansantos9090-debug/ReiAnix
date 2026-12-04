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
        "Início",
        "Biblioteca",
        "Pesquisar",
        "Organizar",
        "Minha lista",
        "Favoritos",
        "Continuar",
        "Histórico",
        "Perfil",
        "Configurações"])
    m.top.FindNode("hint").text = "OK: abrir  •  Voltar: retornar  •  *: opções"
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
    details = rxStringNumber(group.episodes.Count()) + " " + "episódios"
    details = details + Chr(10) + rxStringNumber(group.completed) + " " + "assistidos"
    if group.seasonCount > 1 then details = details + Chr(10) + rxStringNumber(group.seasonCount) + " " + "temporadas"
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
        m.heading.text = "Início"
        m.sections = rxHomeSections()
        if m.sections.Count() = 0
            m.status.text = "Adicione uma fonte de animes locais."
            rxAction("Atualizar pendrive / HD", "usb")
            rxAction("Conectar celular", "phoneDiscover")
            rxAction("Servidor local manual", "wifi")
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
            m.status.text = rxStringNumber(m.groups.Count()) + " animes na biblioteca"
            if m.phoneConnected then m.status.text = m.status.text + " • Biblioteca do celular conectada"
        end if
    else if page = "phoneDevices"
        m.heading.text = "Conectar celular"
        m.status.text = "No celular: Configurações > Compartilhamento com TV. Ative e aperte Conectar na sua Roku."
        for each device in m.phoneDevices
            rxAction(device.name + " • " + device.origin.Split("/")[2], "phoneSelect", device.origin)
        end for
        if m.phoneDevices.Count() = 0 then m.info.text = "Nenhum celular encontrado. Confira se ambos estão na mesma rede Wi-Fi."
        rxAction("Procurar novamente", "phoneDiscover")
        rxAction("Servidor local manual", "wifi")
    else if page = "detail"
        group = m.selected
        if group = invalid then return
        m.heading.text = group.title
        rxPreview(group)
        nextEpisode = rxNext(group)
        if nextEpisode <> invalid then rxAction("▶ Assistir / continuar", "play", nextEpisode.id)
        rxAction("Episódios e temporadas", "episodes")
        if m.saved.favorites.DoesExist(group.id)
            rxAction("Remover dos favoritos", "favorite")
        else
            rxAction("Adicionar aos favoritos", "favorite")
        end if
        rxAction("Fixar / desafixar", "pin")
        rxAction("Listas personalizadas", "assign")
        rxAction("Estado de acompanhamento", "tracking")
        rxAction("Notas e tags", "notes")
        rxAction("Buscar capas e metadados", "metadataPage")
        rxAction("Ler sinopse", "synopsis")
        rxAction("Traduzir sinopse", "translate")
        rxAction("Personagens", "characters")
        rxAction("Recomendações locais", "recommendations")
        rxAction("Minha nota", "ratingPage")
        rxAction("Marcar anime como assistido", "complete")
    else if page = "episodes"
        m.heading.text = m.selected.title
        rxPreview(m.selected)
        season = -999
        for each ep in m.selected.episodes
            current = Int(rxNumber(ep.season))
            if current <> season
                season = current
                if season = 0
                    rxAction("── " + "Especiais" + " ──", "noop")
                else
                    rxAction("── " + "Temporada" + " " + rxStringNumber(season) + " ──", "noop")
                end if
            end if
            rxAction(rxEpisodeLabel(ep), "episode", ep.id)
        end for
    else if page = "episode"
        ep = m.episodesById[m.episodeId]
        m.heading.text = ep.episode
        rxPreview(m.selected)
        rxAction("▶ Assistir / continuar", "play", ep.id)
        rxAction("Reproduzir do início", "restart", ep.id)
        rxAction("Marcar como assistido", "episodeComplete", ep.id)
        rxAction("Marcar como não assistido", "episodeReset", ep.id)
        rxAction("Corrigir título, temporada e episódio", "editEpisode")
        rxAction("Cenas favoritas", "bookmarks")
        rxAction("Salvar posição atual como cena", "bookmarkAdd")
    else if page = "ratingPage"
        m.heading.text = "Minha nota"
        for i = 1 to 10
            rxAction(rxFlag(m.saved.userRatings[m.selected.id] = i * 10) + rxStringNumber(i) + "/10", "setUserRating", i * 10)
        end for
        rxAction("Remover nota pessoal", "clearUserRating")
    else if page = "bookmarks"
        ep = m.episodesById[m.episodeId]
        m.heading.text = "Cenas favoritas"
        marks = rxArray(m.saved.bookmarks[ep.id])
        for i = 0 to marks.Count() - 1
            mark = marks[i]
            rxAction(rxStringNumber(mark.seconds) + "s  •  " + rxText(mark.title), "bookmarkPlay", mark.seconds)
        end for
        rxAction("Adicionar posição manualmente", "bookmarkManual")
        if marks.Count() > 0 then rxAction("Remover cenas deste episódio", "bookmarkClear")
    else if page = "editEpisode"
        ep = m.episodesById[m.episodeId]
        m.heading.text = ep.episode
        rxAction("Título" + ": " + ep.episode, "editTitle")
        rxAction("Temporada" + ": " + rxStringNumber(ep.season), "editSeason")
        rxAction("Episódio" + ": " + rxStringNumber(ep.number), "editNumber")
        rxAction("Restaurar identificação automática", "resetEpisodeEdit")
    else if page = "characters"
        m.heading.text = "Personagens"
        rxPreview(m.selected)
        meta = m.saved.metadata[m.selected.id]
        if meta <> invalid
            if meta.provider = "AniList" then rxAction("Carregar personagens", "loadCharacters")
        end if
        if m.charactersGroup = m.selected.id
            for each character in m.characters
                rxAction(character.name + " • " + character.role, "characterInfo", character)
            end for
        end if
        if m.actions.Count() = 0 then m.status.text = "Associe o anime no AniList primeiro."
    else if page = "collectionOptions"
        m.heading.text = m.collectionName
        rxAction("Renomear lista", "renameCollection")
        rxAction("Organizar ordem", "reorderCollection")
        rxAction("Excluir lista", "deleteCollection")
    else if page = "reorderCollection"
        m.heading.text = "Mover anime para o início"
        for each group in rxSorted("collection")
            rxAction(group.title, "moveCollection", group.id)
        end for
    else if page = "metadataResults"
        m.heading.text = "Escolher associação"
        m.status.text = "Confirme o anime correto antes de salvar."
        for i = 0 to m.metadataCandidates.Count() - 1
            candidate = m.metadataCandidates[i]
            label = candidate.title
            if rxNumber(candidate.year) > 0 then label = label + " (" + rxStringNumber(candidate.year) + ")"
            rxAction(label, "acceptMetadata", i)
        end for
        rxAction("Cancelar", "metadataPage")
    else if page = "organize"
        m.heading.text = "Organizar"
        rxAction("Ordenação", "sort")
        rxAction("Filtrar biblioteca", "filter")
        rxAction("Filtros avançados", "advancedFilters")
        rxAction("Gêneros", "genres")
        rxAction("Listas personalizadas", "collections")
        rxAction("Pastas e fontes", "sources")
    else if page = "collections"
        m.heading.text = "Minha lista"
        rxAction("+ Criar lista", "newCollection")
        for each name in rxCollectionNames()
            rxAction(name + " (" + rxStringNumber(m.saved.collections[name].Count()) + ")", "openCollection", name)
        end for
    else if page = "profile"
        m.heading.text = m.saved.profileName
        rxProfileArtwork()
        rxAction("Editar perfil", "editProfile")
        rxAction("Jornada do colecionador", "journey")
        complete = 0
        for each group in m.groups
            complete = complete + group.completed
        end for
        m.status.text = "Estatísticas deste dispositivo"
        rxAction("Animes" + ": " + rxStringNumber(m.groups.Count()), "library")
        rxAction("Vídeos" + ": " + rxStringNumber(m.rows.Count()), "library")
        rxAction("Episódios assistidos" + ": " + rxStringNumber(complete), "history")
        rxAction("Favoritos" + ": " + rxStringNumber(m.saved.favorites.Count()), "favorites")
        rxAction("Minhas listas", "collections")
    else if page = "editProfile"
        m.heading.text = "Personalizar perfil"
        rxProfileArtwork()
        rxAction("Nome" + ": " + m.saved.profileName, "profileName")
        rxAction("Avatar", "profileAvatar")
        rxAction("Papel de parede", "profileWallpaper")
        rxAction("Moldura do perfil", "profileFrames")
        rxAction("Cor de destaque", "accent")
    else if page = "profileFrames"
        m.heading.text = "Moldura do perfil"
        rxProfileArtwork()
        rxAction(rxFlag(m.saved.profileFrame = "classic") + "Clássica", "profileFrame", "classic")
        rxAction(rxFlag(m.saved.profileFrame = "gold") + "Dourada", "profileFrame", "gold")
        rxAction(rxFlag(m.saved.profileFrame = "purple") + "Roxa", "profileFrame", "purple")
        rxAction(rxFlag(m.saved.profileFrame = "none") + "Sem moldura", "profileFrame", "none")
    else if page = "profileArtwork"
        m.heading.text = "Selecionar arte da biblioteca"
        rxAction("Padrão ReiAnix", "profileArtworkSet", "")
        choices = rxSorted("all")
        for each group in choices
            if m.actions.Count() >= 201 then exit for
            rxAction(group.title, "profileArtworkSet", group.id)
        end for
    else if page = "journey"
        m.heading.text = "Jornada do colecionador"
        watched = 0
        completed = 0
        for each group in m.groups
            watched = watched + group.completed
            if group.unwatched = 0 then completed = completed + 1
        end for
        rxAction("Primeiro anime" + " • " + rxStringNumber(m.groups.Count()) + "/1", "library")
        rxAction("10 episódios" + " • " + rxStringNumber(watched) + "/10", "history")
        rxAction("100 episódios" + " • " + rxStringNumber(watched) + "/100", "history")
        rxAction("10 animes completos" + " • " + rxStringNumber(completed) + "/10", "library")
    else if rxSettingsPage(page)
        rxBuildSettings(page)
    else
        m.heading.text = rxPageTitle(page)
        if page = "recommendations"
            m.visibleRows = rxRecommendations(m.selected)
        else
            m.visibleRows = rxSorted(page)
        end if
        m.status.text = rxStringNumber(m.visibleRows.Count()) + " " + "resultados"
        if page = "search" then m.status.text = m.status.text + "  •  " + m.query
        if m.visibleRows.Count() = 0
            rxAction("Abrir fontes de mídia", "sources")
            if page = "search" then rxAction("Nova pesquisa", "search")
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
    if page = "library" then return "Biblioteca"
    if page = "search" then return "Pesquisar"
    if page = "favorites" then return "Favoritos"
    if page = "continue" then return "Continuar assistindo"
    if page = "history" then return "Histórico"
    if page = "collection" then return m.collectionName
    if page = "genre" then return m.genre
    if page = "recommendations" then return "Recomendações locais"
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
    text = rxStringNumber(group.episodes.Count()) + " " + "episódios"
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
