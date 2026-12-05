sub init()
    m.menu = m.top.FindNode("menu")
    m.list = m.top.FindNode("list")
    m.grid = m.top.FindNode("grid")
    m.rails = m.top.FindNode("rails")
    m.catalogPanel = m.top.FindNode("catalogPanel")
    m.hero = m.top.FindNode("hero")
    m.heroPoster = m.top.FindNode("heroPoster")
    m.heroTitle = m.top.FindNode("heroTitle")
    m.heroText = m.top.FindNode("heroText")
    m.phoneDevices = []
    m.phoneOrigin = ""
    m.phoneConnected = false
    m.phonePair = invalid
    m.phoneFailures = 0
    m.phoneQueue = []
    m.phoneSyncJob = invalid
    m.phonePullJob = invalid
    m.phoneTimer = m.top.FindNode("phoneTimer")
    m.phoneTimer.ObserveField("fire", "onPhoneTimer")
    m.phoneTimer.control = "start"
    m.cachedArtwork = {}
    m.artworkJob = invalid
    m.gridOffset = 0
    m.returnGridOffset = 0
    m.listPanel = m.top.FindNode("listPanel")
    m.video = m.top.FindNode("video")
    m.browser = m.top.FindNode("browser")
    m.heading = m.top.FindNode("heading")
    m.status = m.top.FindNode("status")
    m.poster = m.top.FindNode("poster")
    m.banner = m.top.FindNode("banner")
    m.poster.ObserveField("loadStatus", "onDetailImageStatus")
    m.banner.ObserveField("loadStatus", "onDetailImageStatus")
    m.info = m.top.FindNode("info")
    m.meta = m.top.FindNode("meta")
    m.sources = {}
    m.rows = []
    m.groups = []
    m.byId = {}
    m.episodesById = {}
    m.saved = rxDefaults()
    m.page = "home"
    m.query = ""
    m.genre = ""
    m.collectionName = ""
    m.returnPage = "home"
    m.selected = invalid
    m.playing = invalid
    m.busy = false
    m.saveDirty = false
    m.restoreWifi = false
    m.saveJob = invalid
    m.metadataCandidates = []
    m.characters = []
    m.charactersGroup = ""
    m.returnGridIndex = -1
    m.returnRailIndex = invalid
    m.menu.ObserveField("itemSelected", "onMenu")
    m.list.ObserveField("itemSelected", "onSelect")
    m.grid.ObserveField("itemSelected", "onGridSelect")
    m.rails.ObserveField("rowItemSelected", "onRailSelect")
    m.rails.ObserveField("rowItemFocused", "onHeroFocus")
    m.video.ObserveField("state", "onVideoState")
    m.video.notificationInterval = 15
    m.video.ObserveField("position", "onPosition")
    rxRefreshMenu()
    rxTheme()
    rxShow("home")
    m.menu.SetFocus(true)
    startJob("load", {})
end sub

sub startJob(op as String, data as Object)
    if m.busy then return
    m.busy = true
    m.job = CreateObject("roSGNode", "LibraryTask")
    m.job.operation = op
    m.job.input = data
    m.job.ObserveField("result", "onJob")
    m.job.control = "RUN"
end sub

sub onJob(event as Object)
    result = event.GetData()
    op = m.job.operation
    input = m.job.input
    m.job.UnobserveField("result")
    m.busy = false
    if result.ok <> true
        m.status.text = rxText(result.error, "Operação indisponível")
        if op = "usb" and m.restoreWifi then rxRestoreWifi()
        if op="resumePhone" then m.phoneConnected=false
        return
    end if
    if op = "load"
        rxRestore(result.saved)
        m.phonePair=result.pair
        rxRefreshMenu()
        rxTheme()
        rxShow("home")
        m.restoreWifi = m.saved.base <> "" or m.phonePair<>invalid
        if m.saved.usb
            refreshUsb()
        else if m.restoreWifi
            rxRestoreWifi()
        end if
    else if op = "clearArtwork"
        m.cachedArtwork = {}
        rxShow("dataSettings")
        rxFocusContent()
    else if op = "discoverPhone"
        m.phoneDevices = rxArray(result.devices)
        rxShow("phoneDevices")
        rxFocusContent()
    else if op="unlinkPhone"
        m.phonePair=invalid
        m.phoneConnected=false
        m.phoneQueue=[]
        m.saved.base=""
        m.sources.Delete("wifi")
        rxMergeSource("wifi",[])
        saveState()
        rxShow("sources")
        if result.remoteRemoved<>true then m.status.text="Vínculo removido nesta TV. Se necessário, desvincule também no celular."
    else if op = "usb" or op = "wifi" or op = "pairPhone" or op="resumePhone"
        if op = "pairPhone" or op = "wifi" or op="resumePhone"
            if op = "pairPhone" then m.phoneQueue = []
            m.phoneConnected = result.native = true
            m.phoneFailures=0
            if result.pair<>invalid then m.phonePair=result.pair
            if m.phoneConnected and m.phoneQueue.Count()=0 then rxImportPhone(result)
            rxMergeSource("wifi", rxArray(result.rows))
            if op = "pairPhone" or op="resumePhone"
                m.saved.base = result.base
            else
                m.saved.base = input.base
            end if
        else
            rxMergeSource("usb", rxArray(result.rows))
            m.saved.usb = true
        end if
        saveState()
        rxShow("home")
        rxFocusContent()
        if m.rows.Count() = 0 then m.status.text = "Nenhum vídeo compatível encontrado."
        if op = "usb" and m.restoreWifi then rxRestoreWifi()
        if op="resumePhone" then rxFlushPhone()
    else if op = "metadata"
        key = input.groupId
        if m.byId.DoesExist(key)
            m.metadataCandidates = rxArray(result.candidates)
            m.metadataGroupId = key
            rxShow("metadataResults")
            rxFocusContent()
        end if
    else if op = "backupExport"
        rxShow("dataSettings")
        m.status.text = "Backup salvo no celular."
        rxFocusContent()
    else if op = "backupImport"
        address = m.saved.base
        usb = m.saved.usb
        rxRestore(result.saved)
        m.saved.base = address
        m.saved.usb = usb
        rxMergeSource("restoreRefresh", [])
        rxTheme()
        rxRefreshMenu()
        saveState()
        rxShow("dataSettings")
        m.status.text = "Backup restaurado."
        rxFocusContent()
    else if op = "translate"
        meta = m.saved.metadata[input.groupId]
        if meta <> invalid
            meta.translation = result.text
            meta.translationLanguage = "pt"
            saveState()
            rxShow("detail")
            rxFocusContent()
        end if
    else if op = "characters"
        m.characters = rxArray(result.characters)
        m.charactersGroup = input.groupId
        rxShow("characters")
        rxFocusContent()
    else if op = "device"
        m.status.text = result.text
    end if
end sub

sub rxRestoreWifi()
    m.restoreWifi = false
    if m.phonePair<>invalid
        m.status.text="Reconectando ao celular vinculado..."
        startJob("resumePhone",{pair:m.phonePair})
        return
    end if
    if m.saved.base = "" then return
    m.status.text = "Reconectando ao celular..."
    startJob("wifi", {base: m.saved.base})
end sub

sub refreshUsb()
    m.status.text = "Lendo dispositivos USB..."
    startJob("usb", {})
end sub

sub saveState()
    m.saveDirty = true
    if m.saveJob <> invalid then return
    m.saveDirty = false
    m.saveJob = CreateObject("roSGNode", "LibraryTask")
    m.saveJob.operation = "save"
    m.saveJob.input = m.saved
    m.saveJob.ObserveField("result", "onSaved")
    m.saveJob.control = "RUN"
end sub

sub onSaved(event as Object)
    m.saveJob.UnobserveField("result")
    m.saveJob = invalid
    if event.GetData().ok <> true then m.status.text = "Armazenamento local cheio ou indisponível."
    if m.saveDirty then saveState()
end sub

sub onMenu()
    if m.busy then return
    pages = ["home", "library", "search", "organize", "collections", "favorites", "continue", "history", "profile", "settings"]
    index = m.menu.itemSelected
    if index < 0 or index >= pages.Count() then return
    page = pages[index]
    rxShow(page)
    rxFocusContent()
    if page = "search" then rxKeyboard("search", "Pesquisar animes", m.query)
end sub

sub onGridSelect()
    if m.busy or not m.grid.visible then return
    index = m.grid.itemSelected
    if index >= 0 and index < m.visibleRows.Count()
        m.returnGridIndex = index
        m.returnGridOffset = m.gridOffset
        actual = m.gridOffset + index
        if actual < m.visibleRows.Count() then rxOpenGroup(m.visibleRows[actual])
    end if
end sub

sub onRailSelect()
    if m.busy or not m.rails.visible then return
    index = m.rails.rowItemSelected
    if index.Count() < 2 then return
    if index[0] < 0 or index[0] >= m.sections.Count() then return
    groups = m.sections[index[0]].groups
    if index[1] >= 0 and index[1] < groups.Count()
        m.returnRailIndex = index
        rxOpenGroup(groups[index[1]])
    end if
end sub

sub onSelect()
    if m.busy or not m.listPanel.visible then return
    index = m.list.itemSelected
    if index < 0 or index >= m.actions.Count() then return
    action = m.actions[index]
    rxDispatch(action.action, action.value)
end sub

sub rxToggleMap(values as Object, key as String)
    if values.DoesExist(key)
        values.Delete(key)
    else
        values[key] = true
    end if
end sub

sub rxDispatch(action as String, value as Dynamic)
    if action = "noop" then return
    if action = "usb"
        refreshUsb()
        return
    else if action = "phoneDiscover"
        m.status.text = "Procurando celulares na rede..."
        startJob("discoverPhone", {})
        return
    else if action = "phoneSelect"
        m.phoneOrigin = value
        rxKeyboard("phoneCode", "Digite o código exibido no ReiAnix Android", "")
        return
    else if action = "phoneReconnect"
        if m.phonePair<>invalid then startJob("resumePhone",{pair:m.phonePair})
        return
    else if action = "phoneRefresh"
        if not m.phoneConnected and m.phonePair<>invalid
            startJob("resumePhone",{pair:m.phonePair})
        else if m.saved.base <> "" then startJob("wifi", {base: m.saved.base})
        return
    else if action = "wifi"
        rxKeyboard("wifi", "Endereço do servidor local", m.saved.base)
        return
    else if action = "search"
        rxKeyboard("search", "Pesquisar animes", m.query)
        return
    else if action = "play" or action = "restart"
        ep = m.episodesById[value]
        if ep <> invalid then rxPlay(ep, action = "restart")
        return
    else if action = "episode"
        m.episodeId = value
        rxShow("episode")
    else if action = "editTitle" or action = "editSeason" or action = "editNumber"
        ep = m.episodesById[m.episodeId]
        initial = ep.episode
        if action = "editSeason" then initial = rxStringNumber(ep.season)
        if action = "editNumber" then initial = rxStringNumber(ep.number)
        rxKeyboard(action, "Corrigir episódio", initial)
        return
    else if action = "resetEpisodeEdit"
        m.saved.episodeEdits.Delete(m.episodeId)
        rxRebuildEdited()
        rxShow("episode")
    else if action = "setUserRating" or action = "clearUserRating"
        if action = "setUserRating"
            m.saved.userRatings[m.selected.id] = value
        else
            m.saved.userRatings.Delete(m.selected.id)
        end if
        rxRefreshSummaries()
        saveState()
        rxShow("detail")
    else if action = "bookmarkAdd"
        seconds = rxNumber(m.saved.progress[m.episodeId])
        if seconds > 0 then rxAddBookmark(seconds)
        rxShow("bookmarks")
    else if action = "bookmarkManual"
        rxKeyboard("bookmarkManual", "Posição em segundos", "")
        return
    else if action = "bookmarkPlay"
        ep = m.episodesById[m.episodeId]
        if ep <> invalid then rxPlayAt(ep, value)
        return
    else if action = "bookmarkClear"
        rxConfirm("bookmarkClear", "Remover as cenas salvas deste episódio?")
        return
    else if action = "episodeComplete" or action = "episodeReset"
        if action = "episodeComplete"
            m.saved.history[value] = "completed"
            m.saved.recent[value] = rxNow()
        else
            m.saved.history.Delete(value)
            m.saved.recent.Delete(value)
        end if
        m.saved.progress.Delete(value)
        ep = m.episodesById[value]
        if ep <> invalid then rxQueuePhone(ep, "watched", action = "episodeComplete", 0, 0)
        rxRefreshSummaries()
        saveState()
        rxShow("episode")
    else if action = "favorite" or action = "pin"
        if action = "favorite"
            rxToggleMap(m.saved.favorites, m.selected.id)
            if rxText(m.selected.phoneAnime) <> "" and m.phoneConnected
                rxQueueChange({kind: "favorite", id: m.selected.phoneAnime, value: m.saved.favorites.DoesExist(m.selected.id)})
            end if
        else
            rxToggleMap(m.saved.pinned, m.selected.id)
        end if
        saveState()
        rxShow("detail")
    else if action = "complete"
        for each ep in m.selected.episodes
            m.saved.history[ep.id] = "completed"
            m.saved.recent[ep.id] = rxNow()
            m.saved.progress.Delete(ep.id)
            rxQueuePhone(ep, "watched", true, 0, 0)
        end for
        m.saved.tracking[m.selected.id] = "completed"
        rxRefreshSummaries()
        saveState()
        rxShow("detail")
    else if action = "setTracking"
        m.saved.tracking[m.selected.id] = value
        saveState()
        rxShow("detail")
    else if action = "newCollection"
        rxKeyboard("newCollection", "Nome da lista", "")
        return
    else if action = "openCollection"
        m.collectionName = value
        rxShow("collection")
    else if action = "assignCollection"
        rxToggleMap(m.saved.collections[value], m.selected.id)
        saveState()
        rxShow("assign")
    else if action = "renameCollection"
        rxKeyboard("renameCollection", "Novo nome da lista", m.collectionName)
        return
    else if action = "moveCollection"
        order = [value]
        for each group in rxSorted("collection")
            if group.id <> value then order.Push(group.id)
        end for
        m.saved.collectionOrder[m.collectionName] = order
        saveState()
        rxShow("reorderCollection")
    else if action = "deleteCollection"
        rxConfirm("deleteCollection", "Excluir a lista selecionada?")
        return
    else if action = "note" or action = "tag"
        initial = rxText(m.saved.notes[m.selected.id])
        if action = "tag" then initial = rxText(m.saved.tags[m.selected.id])
        rxKeyboard(action, "Editar texto", initial)
        return
    else if action = "lookup"
        m.status.text = "Buscando metadados..."
        startJob("metadata", {title: m.selected.title, provider: value, groupId: m.selected.id})
        return
    else if action = "acceptMetadata"
        if value >= 0 and value < m.metadataCandidates.Count()
            candidate = m.metadataCandidates[value]
            if m.byId.DoesExist(m.metadataGroupId)
                m.saved.metadata[m.metadataGroupId] = candidate
                rxRefreshSummaries()
                saveState()
            end if
        end if
        rxShow("detail")
    else if action = "loadCharacters"
        meta = m.saved.metadata[m.selected.id]
        if meta <> invalid
            startJob("characters", {id: meta.externalId, groupId: m.selected.id})
        end if
        return
    else if action = "characterInfo"
        rxMessage(value.name, value.role + Chr(10) + rxText(value.description))
        return
    else if action = "profileAvatar" or action = "profileWallpaper"
        m.profilePick = action
        rxShow("profileArtwork")
    else if action = "profileArtworkSet"
        m.saved[m.profilePick] = value
        saveState()
        rxShow("editProfile")
    else if action = "profileFrame"
        m.saved.profileFrame = value
        saveState()
        rxShow("editProfile")
    else if action = "cacheToggle"
        m.saved.artworkCache = not m.saved.artworkCache
        m.cachedArtwork = {}
        saveState()
        rxShow("dataSettings")
    else if action = "clearArtwork"
        rxConfirm("clearArtwork", "Limpar cache de imagens locais?")
        return
    else if action = "profileName"
        rxKeyboard("profileName", "Nome do perfil", m.saved.profileName)
        return
    else if action = "setAccent"
        m.saved.accent = value
        rxTheme()
        saveState()
        rxShow("accent")
    else if action = "clearMetadata"
        m.saved.metadata.Delete(m.selected.id)
        rxRefreshSummaries()
        saveState()
        rxShow("detail")
    else if action = "synopsis"
        meta = m.saved.metadata[m.selected.id]
        description = "Sinopse indisponível."
        if meta <> invalid
            value = rxDescription(meta)
            if value <> "" then description = value
        end if
        rxMessage(m.selected.title, description)
        return
    else if action = "translate"
        meta = m.saved.metadata[m.selected.id]
        if meta = invalid then return
        if rxText(meta.description) = "" then return
        rxConfirm("translate", "Enviar somente a sinopse pública em inglês ao serviço de tradução?")
        return
    else if action = "backupExport" or action = "backupImport"
        if m.saved.base = ""
            m.status.text = "Conecte o celular primeiro."
            return
        end if
        message = "Salvar backup no compartilhador conectado? Não inclui arquivos nem código de conexão."
        if action = "backupImport" then message = "Restaurar backup substitui favoritos, listas, notas e histórico atuais."
        rxConfirm(action, message)
        return
    else if action = "openGenre"
        m.genre = value
        rxShow("genre")
    else if action = "setSort"
        m.saved.sort = value
        saveState()
        rxShow("sort")
    else if action = "setFilter"
        m.saved.filter = value
        saveState()
        rxShow("library")
    else if action = "toggleTheme"
        if m.saved.theme = "dark"
            m.saved.theme = "light"
        else
            m.saved.theme = "dark"
        end if
        rxTheme()
        saveState()
        rxShow("general")
    else if action = "heroToggle"
        m.saved.heroEnabled = not m.saved.heroEnabled
        saveState()
        rxShow("general")
    else if action = "sourceFilter"
        m.saved.sourceFilter = value
        saveState()
        rxShow("advancedFilters")
    else if action = "ratingFilter"
        m.saved.minRating = value
        saveState()
        rxShow("advancedFilters")
    else if action = "genreFilter"
        m.saved.genreFilter = value
        saveState()
        rxShow("advancedFilters")
    else if action = "clearFilters"
        m.saved.sourceFilter = "all"
        m.saved.genreFilter = ""
        m.saved.minRating = 0
        m.saved.filter = "all"
        saveState()
        rxShow("library")
    else if action = "densityToggle"
        if m.saved.density = "normal"
            m.saved.density = "large"
        else
            m.saved.density = "normal"
        end if
        saveState()
        rxShow("general")
    else if action = "autoToggle"
        m.saved.autoplay = not m.saved.autoplay
        saveState()
        rxShow("playerSettings")
    else if action = "resumeToggle"
        m.saved.resume = not m.saved.resume
        saveState()
        rxShow("playerSettings")
    else if action = "disconnectWifi"
        if m.phonePair<>invalid
            startJob("unlinkPhone",{base:m.saved.base})
            return
        end if
        m.phoneConnected = false
        m.phoneQueue = []
        m.sources.Delete("wifi")
        m.saved.base = ""
        rxMergeSource("wifi", [])
        saveState()
        rxShow("sources")
    else if action = "removeUsb"
        m.saved.usb = false
        rxMergeSource("usb", [])
        saveState()
        rxShow("sources")
    else if action = "clearHistory" or action = "clearCache"
        rxConfirm(action, "Confirma limpar os dados selecionados?")
        return
    else if action = "device"
        startJob("device", {})
        return
    else
        rxShow(action)
    end if
    rxFocusContent()
end sub

sub rxKeyboard(kind as String, title as String, initial as String)
    m.dialogKind = kind
    dialog = CreateObject("roSGNode", "KeyboardDialog")
    dialog.title = title
    dialog.text = initial
    dialog.buttons = ["Confirmar", "Cancelar"]
    dialog.ObserveField("buttonSelected", "onKeyboard")
    m.top.dialog = dialog
end sub

sub onKeyboard(event as Object)
    dialog = m.top.dialog
    if dialog = invalid then return
    selected = event.GetData()
    entered = dialog.text.Trim()
    dialog.close = true
    if selected <> 0 then return
    kind = m.dialogKind
    if kind = "phoneCode"
        m.status.text = "Conectando ao celular..."
        startJob("pairPhone", {origin: m.phoneOrigin, code: entered})
        return
    else if kind = "wifi"
        if Right(entered, 1) = "/" then entered = Left(entered, Len(entered) - 1)
        m.status.text = "Conectando..."
        startJob("wifi", {base: entered})
        return
    else if kind = "search"
        m.query = entered
        rxShow("search")
    else if kind = "newCollection"
        entered = Left(entered, 60)
        if entered <> "" and m.saved.collections.Count() < 20
            if not m.saved.collections.DoesExist(entered) then m.saved.collections[entered] = {}
            saveState()
        end if
        rxShow("collections")
    else if kind = "renameCollection"
        entered = Left(entered, 60)
        oldName = m.collectionName
        if entered <> "" and not m.saved.collections.DoesExist(entered)
            m.saved.collections[entered] = m.saved.collections[oldName]
            if m.saved.collectionOrder.DoesExist(oldName) then m.saved.collectionOrder[entered] = m.saved.collectionOrder[oldName]
            m.saved.collections.Delete(oldName)
            m.saved.collectionOrder.Delete(oldName)
            m.collectionName = entered
            saveState()
        end if
        rxShow("collectionOptions")
    else if kind = "profileName"
        if entered <> "" then m.saved.profileName = Left(entered, 50)
        saveState()
        rxShow("editProfile")
    else if kind = "bookmarkManual"
        rx = CreateObject("roRegex", "^[0-9]{1,6}$", "")
        if rx.IsMatch(entered) then rxAddBookmark(Int(Val(entered)))
        rxShow("bookmarks")
    else if kind = "editTitle" or kind = "editSeason" or kind = "editNumber"
        ep = m.episodesById[m.episodeId]
        edit = {title: ep.episode, season: rxNumber(ep.season), number: rxNumber(ep.number)}
        if kind = "editTitle"
            if entered <> "" then edit.title = Left(entered, 180)
        else
            rx = CreateObject("roRegex", "^[0-9]{1,4}$", "")
            if rx.IsMatch(entered)
                if kind = "editSeason" then edit.season = Int(Val(entered))
                if kind = "editNumber" then edit.number = Int(Val(entered))
            end if
        end if
        m.saved.episodeEdits[ep.id] = edit
        rxRebuildEdited()
        rxShow("editEpisode")
    else if kind = "note" or kind = "tag"
        if m.selected = invalid then return
        if kind = "note"
            m.saved.notes[m.selected.id] = Left(entered, 300)
        else
            m.saved.tags[m.selected.id] = Left(entered, 120)
        end if
        saveState()
        rxShow("notes")
    end if
    rxFocusContent()
end sub

sub rxMessage(title as String, message as String)
    dialog = CreateObject("roSGNode", "Dialog")
    dialog.title = title
    dialog.message = message
    dialog.buttons = ["OK"]
    dialog.ObserveField("buttonSelected", "onMessage")
    m.top.dialog = dialog
end sub

sub onMessage()
    if m.top.dialog <> invalid then m.top.dialog.close = true
end sub

sub rxConfirm(kind as String, message as String)
    m.confirmKind = kind
    dialog = CreateObject("roSGNode", "Dialog")
    dialog.title = "ReiAnix TV"
    dialog.message = message
    dialog.buttons = ["Confirmar", "Cancelar"]
    dialog.ObserveField("buttonSelected", "onConfirm")
    m.top.dialog = dialog
end sub

sub onConfirm(event as Object)
    if m.top.dialog <> invalid then m.top.dialog.close = true
    if event.GetData() <> 0 then return
    if m.confirmKind = "backupExport"
        startJob("backupExport", {base: m.saved.base, state: m.saved})
        return
    else if m.confirmKind = "backupImport"
        startJob("backupImport", {base: m.saved.base})
        return
    else if m.confirmKind = "translate"
        meta = m.saved.metadata[m.selected.id]
        startJob("translate", {description: meta.description, groupId: m.selected.id})
        return
    else if m.confirmKind = "clearArtwork"
        if m.artworkJob <> invalid
            m.status.text = "O cache está sendo atualizado."
            return
        end if
        startJob("clearArtwork", {})
        return
    else if m.confirmKind = "bookmarkClear"
        m.saved.bookmarks.Delete(m.episodeId)
        saveState()
        rxShow("bookmarks")
        rxFocusContent()
        return
    else if m.confirmKind = "clearHistory"
        m.saved.progress = {}
        m.saved.history = {}
        m.saved.recent = {}
    else if m.confirmKind = "clearCache"
        m.saved.metadata = {}
    else if m.confirmKind = "deleteCollection"
        m.saved.collections.Delete(m.collectionName)
        m.saved.collectionOrder.Delete(m.collectionName)
        rxShow("collections")
    end if
    rxRefreshSummaries()
    saveState()
    if m.confirmKind <> "deleteCollection" then rxShow("dataSettings")
    rxFocusContent()
end sub

function onKeyEvent(key as String, press as Boolean) as Boolean
    if not press then return false
    if m.video.visible
        if key = "back"
            rxCloseVideo(true)
            return true
        end if
        return false
    end if
    if m.top.dialog <> invalid
        if m.top.dialog.IsInFocusChain() then return false
    end if
    if key = "options" and not m.busy
        if m.page = "search"
            rxDispatch("search", invalid)
        else if m.page = "collection"
            rxShow("collectionOptions")
            rxFocusContent()
        else if m.page = "library"
            rxShow("organize")
            rxFocusContent()
        else
            rxShow("settings")
            rxFocusContent()
        end if
        return true
    end if
    if m.grid.visible and m.grid.HasFocus()
        if key = "fastforward" or key = "rewind"
            offset = m.gridOffset
            if key = "fastforward" then offset = offset + 120
            if key = "rewind" then offset = offset - 120
            if offset >= 0 and offset < m.visibleRows.Count()
                m.gridOffset = offset
                rxBuildGrid()
            end if
            return true
        end if
    end if
    if key = "right" and m.menu.HasFocus()
        rxFocusContent()
        return true
    end if
    if key = "left"
        if m.list.HasFocus()
            m.menu.SetFocus(true)
            return true
        end if
        if m.grid.HasFocus()
            if m.grid.itemFocused mod m.grid.numColumns = 0
                m.menu.SetFocus(true)
                return true
            end if
        end if
        if m.rails.HasFocus()
            focused = m.rails.rowItemFocused
            if focused.Count() > 1
                if focused[1] = 0
                    m.menu.SetFocus(true)
                    return true
                end if
            end if
        end if
    end if
    if key = "back"
        if m.busy then return true
        if m.page = "detail"
            rxShow(m.returnPage)
            if m.grid.visible and m.returnGridIndex >= 0
                if m.returnGridOffset < m.visibleRows.Count()
                    m.gridOffset = m.returnGridOffset
                    rxBuildGrid()
                    if m.returnGridOffset + m.returnGridIndex < m.visibleRows.Count() then m.grid.jumpToItem = m.returnGridIndex
                end if
            end if
            if m.rails.visible and m.returnRailIndex <> invalid
                pair = m.returnRailIndex
                if pair[0] < m.sections.Count()
                    if pair[1] < m.sections[pair[0]].groups.Count() then m.rails.jumpToRowItem = pair
                end if
            end if
            rxFocusContent()
        else if m.page = "ratingPage"
            rxShow("detail")
            rxFocusContent()
        else if m.page = "bookmarks"
            rxShow("episode")
            rxFocusContent()
        else if m.page = "editEpisode"
            rxShow("episode")
            rxFocusContent()
        else if m.page = "characters" or m.page = "recommendations"
            rxShow("detail")
            rxFocusContent()
        else if m.page = "collectionOptions"
            rxShow("collection")
            rxFocusContent()
        else if m.page = "reorderCollection"
            rxShow("collectionOptions")
            rxFocusContent()
        else if m.page = "profileArtwork" or m.page = "profileFrames"
            rxShow("editProfile")
            rxFocusContent()
        else if m.page = "editProfile" or m.page = "journey"
            rxShow("profile")
            rxFocusContent()
        else if m.page = "metadataResults"
            rxShow("metadataPage")
            rxFocusContent()
        else if m.page = "episode"
            rxShow("episodes")
            rxFocusContent()
        else if m.page = "episodes" or m.page = "assign" or m.page = "tracking" or m.page = "notes" or m.page = "metadataPage"
            rxShow("detail")
            rxFocusContent()
        else if m.page = "collection"
            rxShow("collections")
            rxFocusContent()
        else if m.page = "phoneDevices"
            rxShow("sources")
            rxFocusContent()
        else if m.page = "genreFilterPage"
            rxShow("advancedFilters")
            rxFocusContent()
        else if m.page = "genre" or m.page = "genres" or m.page = "sort" or m.page = "filter" or m.page = "advancedFilters"
            rxShow("organize")
            rxFocusContent()
        else if rxSettingsPage(m.page) and m.page <> "settings"
            rxShow("settings")
            rxFocusContent()
        else if not m.menu.HasFocus()
            m.menu.SetFocus(true)
        else if m.page <> "home"
            rxShow("home")
            m.menu.SetFocus(true)
        else
            return false
        end if
        return true
    end if
    return false
end function

sub rxRebuildEdited()
    key = m.selected.id
    ' Rebuild from source copies, preserving original file identity and paths.
    rxMergeSource("editRefresh", [])
    m.selected = m.byId[key]
    saveState()
end sub

sub rxAddBookmark(seconds as Integer)
    if seconds < 0 then return
    marks = rxArray(m.saved.bookmarks[m.episodeId])
    if marks.Count() >= 20 then return
    for each mark in marks
        if mark.seconds = seconds then return
    end for
    marks.Push({seconds: seconds, title: "Cena"})
    marks.SortBy("seconds")
    m.saved.bookmarks[m.episodeId] = marks
    saveState()
end sub

sub rxPrepareArtwork(group as Object)
    if not m.saved.artworkCache or m.artworkJob <> invalid then return
    urls = []
    if Left(group.poster, 7) = "http://" then urls.Push(group.poster)
    if Left(group.banner, 7) = "http://" then urls.Push(group.banner)
    if urls.Count() = 0 then return
    m.artworkJob = CreateObject("roSGNode", "LibraryTask")
    m.artworkJob.operation = "artwork"
    m.artworkJob.input = {urls: urls, groupId: group.id}
    m.artworkJob.ObserveField("result", "onArtwork")
    m.artworkJob.control = "RUN"
end sub

sub onArtwork(event as Object)
    result = event.GetData()
    groupId = m.artworkJob.input.groupId
    m.artworkJob.UnobserveField("result")
    m.artworkJob = invalid
    if result.ok <> true then return
    if result.cleared = true then m.cachedArtwork = {}
    m.cachedArtwork.Append(rxMap(result.cached))
    if m.page = "detail" and m.selected <> invalid
        if m.selected.id = groupId and m.saved.artworkCache then rxPreview(m.selected)
    end if
end sub

sub onDetailImageStatus(event as Object)
    if event.GetData() <> "failed" then return
    node = event.GetRoSGNode()
    uri = node.uri
    if Left(uri, 8) <> "cachefs:" then return
    original = ""
    for each url in m.cachedArtwork
        if m.cachedArtwork[url] = uri
            original = url
            exit for
        end if
    end for
    if original <> ""
        m.cachedArtwork.Delete(original)
        node.uri = original
    end if
end sub

sub rxImportPhone(result as Object)
    for each anime in rxArray(result.animes)
        key = "phone:" + rxText(anime.id)
        if key <> "phone:"
            if anime.favorite = true
                m.saved.favorites[key] = true
            else
                m.saved.favorites.Delete(key)
            end if
            if anime.title <> invalid
                old = m.saved.metadata[key]
                meta = {title: rxText(anime.title), description: rxText(anime.description), genres: rxText(anime.genres), score: rxNumber(anime.score), year: rxNumber(anime.year), status: rxText(anime.status), format: rxText(anime.format), provider: "Celular", savedAt: rxNow()}
                if old <> invalid
                    if old.description = meta.description
                        meta.translation = old.translation
                        meta.translationLanguage = old.translationLanguage
                    end if
                end if
                m.saved.metadata[key] = meta
            end if
        end if
    end for
    for each ep in rxArray(result.rows)
        if rxText(ep.phoneId) <> ""
            stamp = rxNumber(ep.recent)
            if stamp >= rxNumber(m.saved.recent[ep.id])
                if stamp > 0 then m.saved.recent[ep.id] = stamp
                if ep.watched = true
                    m.saved.history[ep.id] = "completed"
                    m.saved.progress.Delete(ep.id)
                else if rxNumber(ep.progress) > 0
                    m.saved.history[ep.id] = "started"
                    m.saved.progress[ep.id] = rxNumber(ep.progress)
                else
                    m.saved.history.Delete(ep.id)
                    m.saved.progress.Delete(ep.id)
                    m.saved.recent.Delete(ep.id)
                end if
            end if
        end if
    end for
end sub

sub rxQueuePhone(ep as Object, kind as String, value as Boolean, position as Double, duration as Double)
    if (not m.phoneConnected and m.phonePair=invalid) or rxText(ep.phoneId) = "" then return
    rxQueueChange({kind: kind, id: ep.phoneId, value: value, position: position, duration: duration, time: rxNow()})
end sub

sub rxQueueChange(change as Object)
    if not m.phoneConnected and m.phonePair=invalid then return
    pending = []
    for each item in m.phoneQueue
        if item.id <> change.id or item.kind <> change.kind then pending.Push(item)
    end for
    pending.Push(change)
    m.phoneQueue = pending
    rxFlushPhone()
end sub

sub rxFlushPhone()
    if not m.phoneConnected or m.phoneSyncJob <> invalid or m.phoneQueue.Count() = 0 then return
    batch = []
    for i = 0 to 19
        if m.phoneQueue.Count() = 0 then exit for
        batch.Push(m.phoneQueue.Shift())
    end for
    m.phoneSyncJob = CreateObject("roSGNode", "LibraryTask")
    m.phoneSyncJob.operation = "syncPhone"
    m.phoneSyncJob.input = {base: m.saved.base, changes: batch}
    m.phoneSyncJob.ObserveField("result", "onPhoneSync")
    m.phoneSyncJob.control = "RUN"
end sub

sub onPhoneSync(event as Object)
    result = event.GetData()
    input = m.phoneSyncJob.input
    m.phoneSyncJob.UnobserveField("result")
    m.phoneSyncJob = invalid
    if input.base <> m.saved.base or not m.phoneConnected then return
    if result.ok <> true
        pending = []
        for i = Int(rxNumber(result.sent)) to input.changes.Count() - 1
            pending.Push(input.changes[i])
        end for
        pending.Append(m.phoneQueue)
        m.phoneQueue = pending
        m.phoneFailures=m.phoneFailures+1
        if m.phonePair<>invalid and m.phoneFailures>=2 then m.phoneConnected=false
        m.status.text = "Sincronização indisponível. Aguardando reconexão."
        return
    end if
    m.phoneFailures=0
    rxFlushPhone()
end sub

sub onPhoneTimer()
    if not m.phoneConnected
        if m.phonePair<>invalid and not m.busy and not m.video.visible and m.phoneSyncJob=invalid and m.phonePullJob=invalid then startJob("resumePhone",{pair:m.phonePair})
        return
    end if
    rxFlushPhone()
    if m.busy or m.phoneSyncJob <> invalid or m.phoneQueue.Count() > 0 or m.phonePullJob <> invalid or m.video.visible then return
    m.phonePullJob = CreateObject("roSGNode", "LibraryTask")
    m.phonePullJob.operation = "pullPhone"
    m.phonePullJob.input = {base: m.saved.base}
    m.phonePullJob.ObserveField("result", "onPhonePull")
    m.phonePullJob.control = "RUN"
end sub

sub onPhonePull(event as Object)
    result = event.GetData()
    input = m.phonePullJob.input
    m.phonePullJob.UnobserveField("result")
    m.phonePullJob = invalid
    if input.base <> m.saved.base or not m.phoneConnected then return
    if result.ok<>true or result.native<>true
        m.phoneFailures=m.phoneFailures+1
        if m.phonePair<>invalid and m.phoneFailures>=2 then m.phoneConnected=false
        return
    end if
    m.phoneFailures=0
    if m.phoneSyncJob <> invalid or m.phoneQueue.Count() > 0 or m.video.visible or m.busy then return
    before = FormatJson({favorites: m.saved.favorites, progress: m.saved.progress, history: m.saved.history, recent: m.saved.recent})
    rxImportPhone(result)
    after = FormatJson({favorites: m.saved.favorites, progress: m.saved.progress, history: m.saved.history, recent: m.saved.recent})
    if before <> after
        rxRefreshSummaries()
        saveState()
        if m.page = "detail" and m.selected <> invalid then rxPreview(m.selected)
    end if
end sub
