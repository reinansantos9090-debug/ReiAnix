sub init()
    m.menu = m.top.FindNode("menu")
    m.list = m.top.FindNode("list")
    m.video = m.top.FindNode("video")
    m.browser = m.top.FindNode("browser")
    m.heading = m.top.FindNode("heading")
    m.status = m.top.FindNode("status")
    m.poster = m.top.FindNode("poster")
    m.info = m.top.FindNode("info")
    m.rows = []
    m.groups = []
    m.visibleRows = []
    m.saved = { favorites: {}, progress: {}, history: {}, theme: "dark", base: "", source: "" }
    m.metadata = {}
    m.page = "home"
    m.selected = invalid
    m.playing = invalid
    m.busy = false
    m.saveDirty = false
    m.saveJob = invalid
    m.menu.content = labels(["Início", "Biblioteca", "Favoritos", "Continuar", "Histórico", "Configurações"])
    m.menu.ObserveField("itemSelected", "onMenu")
    m.list.ObserveField("itemSelected", "onSelect")
    m.list.ObserveField("itemFocused", "onFocus")
    m.video.ObserveField("state", "onVideoState")
    m.video.notificationInterval = 15
    m.video.ObserveField("position", "onPosition")
    showPage("home")
    m.menu.SetFocus(true)
    startJob("load", {})
end sub

function labels(titles as Object) as Object
    root = CreateObject("roSGNode", "ContentNode")
    for each title in titles
        child = root.CreateChild("ContentNode")
        child.title = title
    end for
    return root
end function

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
    m.job.UnobserveField("result")
    m.busy = false
    if result.ok <> true
        m.status.text = result.error
        if op = "wifi" then m.list.SetFocus(true)
        return
    end if
    if op = "load"
        for each key in result.saved
            m.saved[key] = result.saved[key]
        end for
        applyTheme()
        showPage("home")
        if m.saved.source = "usb"
            refreshUsb()
        else if m.saved.source = "wifi" and m.saved.base <> ""
            m.status.text = "Reconectando à biblioteca do celular..."
            startJob("wifi", { base: m.saved.base })
        end if
    else if op = "usb" or op = "wifi"
        m.rows = result.rows
        buildGroups()
        m.saved.source = op
        saveState()
        showPage("library")
        m.list.SetFocus(true)
        if m.rows.Count() = 0 then m.status.text = "Nenhum vídeo compatível encontrado."
    else if op = "metadata"
        if m.selected <> invalid and m.page = "detail"
            if m.selected.title = m.job.input.title
                m.metadata[m.selected.id] = result
                updatePreview(m.selected)
                m.status.text = "Metadados: " + result.provider
            end if
        end if
    end if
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
    if event.GetData().ok <> true then m.status.text = "Não foi possível salvar o histórico."
    if m.saveDirty then saveState()
end sub

sub buildGroups()
    m.groups = []
    byTitle = {}
    for each row in m.rows
        key = LCase(row.title)
        if not byTitle.DoesExist(key)
            group = { id: key, title: row.title, episodes: [] }
            byTitle[key] = group
            m.groups.Push(group)
        end if
        byTitle[key].episodes.Push(row)
    end for
end sub

sub applyTheme()
    bg = m.top.FindNode("background")
    side = m.top.FindNode("sidebar")
    if m.saved.theme = "light"
        bg.color = "0xF0F3F9FF"
        side.color = "0xD8E1F1FF"
        fg = "0x142033FF"
    else
        bg.color = "0x10131BFF"
        side.color = "0x191E2AFF"
        fg = "0xFFFFFFFF"
    end if
    m.heading.color = fg
    m.status.color = fg
    m.info.color = fg
    m.top.FindNode("hint").color = fg
    m.menu.color = fg
    m.list.color = fg
end sub

sub showPage(page as String)
    m.page = page
    m.poster.uri = ""
    m.info.text = ""
    m.visibleRows = []
    m.status.text = ""
    titles = []
    if page = "home" or page = "settings"
        if page = "home"
            m.heading.text = "Início"
            m.status.text = "Escolha de onde carregar seus animes."
            titles = ["Atualizar pendrive / HD", "Conectar celular pelo Wi-Fi", "Abrir biblioteca"]
        else
            m.heading.text = "Configurações"
            m.status.text = "ReiAnix TV 0.1 • Reprodução local"
            titles = ["Alternar tema claro / escuro", "Atualizar pendrive / HD", "Conectar celular pelo Wi-Fi", "Desconectar Wi-Fi"]
        end if
    else if page = "detail"
        m.heading.text = m.selected.title
        updatePreview(m.selected)
        if m.saved.favorites.DoesExist(m.selected.id)
            titles = ["Remover dos favoritos"]
        else
            titles = ["Adicionar aos favoritos"]
        end if
        titles.Push("Buscar metadados no Kitsu")
        titles.Push("Buscar metadados no AniList")
        for each episode in m.selected.episodes
            title = episode.episode
            if m.saved.progress.DoesExist(episode.id)
                seconds = m.saved.progress[episode.id]
                if seconds > 0 then title = "Continuar • " + title
            end if
            if m.saved.history.DoesExist(episode.id)
                if m.saved.history[episode.id] = "completed" then title = "Assistido • " + episode.episode
            end if
            titles.Push(title)
        end for
    else
        if page = "library" then m.heading.text = "Biblioteca"
        if page = "favorites" then m.heading.text = "Favoritos"
        if page = "continue" then m.heading.text = "Continuar assistindo"
        if page = "history" then m.heading.text = "Histórico"
        for each group in m.groups
            include = page = "library"
            if page = "favorites" then include = m.saved.favorites.DoesExist(group.id)
            if page = "continue"
                for each episode in group.episodes
                    if m.saved.progress.DoesExist(episode.id)
                        if m.saved.progress[episode.id] > 0 then include = true
                    end if
                end for
            end if
            if page = "history"
                for each episode in group.episodes
                    if m.saved.history.DoesExist(episode.id) then include = true
                end for
            end if
            if include
                m.visibleRows.Push(group)
                titles.Push(group.title + "  •  " + group.episodes.Count().ToStr() + " vídeo(s)")
            end if
        end for
        if titles.Count() = 0 then m.status.text = "Nenhum item. Carregue uma fonte em Início."
    end if
    m.list.content = labels(titles)
    if titles.Count() > 0 then m.list.jumpToItem = 0
end sub

sub onMenu()
    pages = ["home", "library", "favorites", "continue", "history", "settings"]
    index = m.menu.itemSelected
    if index < 0 or index >= pages.Count() then return
    showPage(pages[index])
    m.list.SetFocus(true)
end sub

sub onFocus()
    if m.page = "library" or m.page = "favorites" or m.page = "continue" or m.page = "history"
        index = m.list.itemFocused
        if index >= 0 and index < m.visibleRows.Count() then updatePreview(m.visibleRows[index])
    end if
end sub

sub updatePreview(group as Object)
    m.poster.uri = ""
    m.info.text = group.title + Chr(10) + group.episodes.Count().ToStr() + " vídeo(s)"
    if m.metadata.DoesExist(group.id)
        meta = m.metadata[group.id]
        if meta.poster <> invalid then m.poster.uri = meta.poster
        if meta.description <> invalid then m.info.text = meta.description
    end if
end sub

sub onSelect()
    if m.busy then return
    index = m.list.itemSelected
    if index < 0 then return
    if m.page = "home"
        if index = 0 then refreshUsb()
        if index = 1 then showWifiDialog()
        if index = 2 then showPage("library")
    else if m.page = "settings"
        if index = 0
            if m.saved.theme = "dark"
                m.saved.theme = "light"
            else
                m.saved.theme = "dark"
            end if
            applyTheme()
            saveState()
        else if index = 1
            refreshUsb()
        else if index = 2
            showWifiDialog()
        else if index = 3
            m.saved.base = ""
            m.saved.source = ""
            m.rows = []
            buildGroups()
            saveState()
            showPage("home")
        end if
    else if m.page = "detail"
        if index = 0
            if m.saved.favorites.DoesExist(m.selected.id)
                m.saved.favorites.Delete(m.selected.id)
            else
                m.saved.favorites[m.selected.id] = true
            end if
            saveState()
            showPage("detail")
        else if index = 1 or index = 2
            provider = "Kitsu"
            if index = 2 then provider = "AniList"
            m.status.text = "Buscando metadados..."
            startJob("metadata", { title: m.selected.title, provider: provider })
        else if index - 3 < m.selected.episodes.Count()
            playEpisode(m.selected.episodes[index - 3])
        end if
    else if index < m.visibleRows.Count()
        m.returnPage = m.page
        m.selected = m.visibleRows[index]
        showPage("detail")
    end if
end sub

sub refreshUsb()
    m.status.text = "Lendo dispositivos USB..."
    startJob("usb", {})
end sub

sub showWifiDialog()
    dialog = CreateObject("roSGNode", "KeyboardDialog")
    dialog.title = "Endereço do compartilhador Wi-Fi"
    dialog.text = m.saved.base
    dialog.buttons = ["Conectar", "Cancelar"]
    dialog.ObserveField("buttonSelected", "onWifiDialog")
    m.top.dialog = dialog
end sub

sub onWifiDialog(event as Object)
    dialog = m.top.dialog
    if dialog = invalid then return
    selected = event.GetData()
    base = dialog.text.Trim()
    dialog.close = true
    if selected = 0
        if Right(base, 1) = "/" then base = Left(base, Len(base) - 1)
        m.saved.base = base
        m.status.text = "Conectando..."
        startJob("wifi", { base: base })
    end if
end sub

sub playEpisode(episode as Object)
    m.playing = episode
    content = CreateObject("roSGNode", "ContentNode")
    content.title = episode.episode
    content.url = episode.url
    content.streamFormat = episode.format
    if m.saved.progress.DoesExist(episode.id)
        content.playStart = m.saved.progress[episode.id]
    end if
    m.video.content = content
    m.browser.visible = false
    m.video.visible = true
    m.video.SetFocus(true)
    m.video.control = "play"
end sub

sub onPosition()
    if m.playing = invalid then return
    if m.video.position >= 5
        m.saved.progress[m.playing.id] = Int(m.video.position)
        recordHistory("started")
        ' Limit registry usage; this is a local resume history, not a cloud database.
        if m.saved.progress.Count() > 150
            for each key in m.saved.progress
                if key <> m.playing.id
                    m.saved.progress.Delete(key)
                    exit for
                end if
            end for
        end if
        saveState()
    end if
end sub

sub recordHistory(status as String)
    if m.playing = invalid then return
    m.saved.history[m.playing.id] = status
    if m.saved.history.Count() > 100
        for each key in m.saved.history
            if key <> m.playing.id
                m.saved.history.Delete(key)
                exit for
            end if
        end for
    end if
end sub

sub onVideoState()
    if m.playing = invalid then return
    if m.video.state = "finished"
        recordHistory("completed")
        m.saved.progress.Delete(m.playing.id)
        saveState()
        closeVideo(false)
    else if m.video.state = "error"
        closeVideo(false)
        m.status.text = "Arquivo incompatível ou indisponível. Confira o codec e a fonte."
    end if
end sub

sub closeVideo(rememberPosition as Boolean)
    if rememberPosition then onPosition()
    m.playing = invalid
    m.video.control = "stop"
    m.video.visible = false
    m.browser.visible = true
    showPage("detail")
    m.list.SetFocus(true)
end sub

function onKeyEvent(key as String, press as Boolean) as Boolean
    if not press then return false
    if m.video.visible
        if key = "back"
            closeVideo(true)
            return true
        end if
        return false
    end if
    if key = "left" and m.list.HasFocus()
        m.menu.SetFocus(true)
        return true
    else if key = "right" and m.menu.HasFocus()
        m.list.SetFocus(true)
        return true
    else if key = "back"
        if m.busy then return true
        if m.page = "detail"
            showPage(m.returnPage)
            m.list.SetFocus(true)
            return true
        else if not m.menu.HasFocus()
            m.menu.SetFocus(true)
            return true
        else if m.page <> "home"
            showPage("home")
            m.menu.SetFocus(true)
            return true
        end if
    end if
    return false
end function
