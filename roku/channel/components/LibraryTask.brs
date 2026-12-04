sub init()
    m.top.functionName = "runJob"
end sub

sub runJob()
    op = m.top.operation
    data = m.top.input
    result = {ok: false, error: "Operação desconhecida"}
    if op = "usb"
        result = scanUsb()
    else if op = "wifi"
        result = loadWifi(data.base)
    else if op = "metadata"
        result = lookupMetadata(data.title, data.provider)
    else if op = "load"
        reg = CreateObject("roRegistrySection", "ReiAnixTV")
        saved = ParseJson(reg.Read("state"))
        if type(saved) <> "roAssociativeArray" then saved = {}
        result = {ok: true, saved: saved}
    else if op = "save"
        result = persistState(data)
    else if op = "characters"
        result = lookupCharacters(data.id)
    else if op = "device"
        info = CreateObject("roDeviceInfo")
        result = {ok: true, text: info.GetModelDisplayName() + " • " + info.GetVersion()}
    end if
    m.top.result = result
end sub

' Registry is limited to 32 KB compressed. Preserve user-created lists and notes,
' evict expendable cached metadata and old playback records before saving.
function persistState(data as Object) as Object
    reg = CreateObject("roRegistrySection", "ReiAnixTV")
    payload = FormatJson(data)
    ' Task input is a copy; never modify the active scene's state from this thread.
    while Len(payload) > 26000
        if data.metadata.Count() > 0
            oldest = ""
            stamp = 2147483647
            for each key in data.metadata
                item = data.metadata[key]
                if item.savedAt = invalid then item.savedAt = 0
                if item.savedAt <= stamp
                    oldest = key
                    stamp = item.savedAt
                end if
            end for
            data.metadata.Delete(oldest)
        else if data.recent.Count() > 0
            oldest = ""
            stamp = 2147483647
            for each key in data.recent
                if data.recent[key] <= stamp
                    stamp = data.recent[key]
                    oldest = key
                end if
            end for
            data.recent.Delete(oldest)
            data.progress.Delete(oldest)
            data.history.Delete(oldest)
        else
            return {ok: false}
        end if
        payload = FormatJson(data)
    end while
    ok = reg.Write("state", payload)
    if ok then ok = reg.Flush()
    return {ok: ok}
end function

function mediaFormat(name as String) as String
    ext = LCase(name)
    if Right(ext, 4) = ".mkv" then return "mkv"
    if Right(ext, 4) = ".mp4" or Right(ext, 4) = ".m4v" or Right(ext, 4) = ".mov" then return "mp4"
    return ""
end function

function episodeIdentity(name as String, folderSeason as Integer) as Object
    season = folderSeason
    number = 0
    rx = CreateObject("roRegex", "[sS]([0-9]{1,3})[ ._-]*[eE]([0-9]{1,4})", "")
    match = rx.Match(name)
    if match.Count() >= 3
        season = Val(match[1])
        number = Val(match[2])
    else
        rx = CreateObject("roRegex", "(?:[Ee][Pp]|[Ee]|[ ._-])([0-9]{1,4})(?:[ ._-]|$)", "")
        match = rx.Match(Left(name, Len(name) - 4))
        if match.Count() >= 2 then number = Val(match[1])
        if number = 0
            rx = CreateObject("roRegex", "^([0-9]{1,4})(?:[ ._-]|$)", "")
            match = rx.Match(Left(name, Len(name) - 4))
            if match.Count() >= 2 then number = Val(match[1])
        end if
        ' Avoid treating release years and common resolutions as episode numbers.
        if number >= 1900 or number = 720 or number = 1080 or number = 480 then number = 0
    end if
    return {season: season, number: number, sortKey: Right("000" + StrI(season).Trim(), 3) + ":" + Right("00000" + StrI(number).Trim(), 5) + ":" + LCase(name)}
end function

function seasonFolder(name as String, defaultSeason as Integer) as Integer
    rx = CreateObject("roRegex", "^(?:season|temporada|s)[ _.-]*([0-9]{1,3})$", "i")
    match = rx.Match(name)
    if match.Count() >= 2 then return Val(match[1])
    return defaultSeason
end function

function artworkAt(fs as Object, folder as String, names as Object) as String
    for each name in names
        candidate = folder + name
        if fs.Exists(candidate) then return candidate
    end for
    return ""
end function

function scanUsb() as Object
    fs = CreateObject("roFileSystem")
    rows = []
    volumes = fs.GetVolumeList()
    if volumes = invalid then return {ok: true, rows: rows}
    for each volume in volumes
        if Left(volume, 3) = "ext"
            root = volume
            if Right(root, 1) <> "/" then root = root + "/"
            scanDirectory(fs, root, "", "", 1, rows, 0)
        end if
    end for
    return {ok: true, rows: rows}
end function

sub scanDirectory(fs as Object, path as String, folder as String, animeRoot as String, season as Integer, rows as Object, depth as Integer)
    if depth > 12 or rows.Count() >= 2000 then return
    names = fs.GetDirectoryListing(path)
    if names = invalid then return
    for each name in names
        if rows.Count() >= 2000 then exit for
        if Left(name, 1) <> "."
            full = path + name
            stat = fs.Stat(full)
            if stat <> invalid
                if stat.type = "directory"
                    group = folder
                    root = animeRoot
                    if group = ""
                        group = name
                        root = full + "/"
                    end if
                    scanDirectory(fs, full + "/", group, root, seasonFolder(name, season), rows, depth + 1)
                else if stat.type = "file"
                    fmt = mediaFormat(name)
                    if fmt <> ""
                        title = folder
                        if title = "" then title = Left(name, Len(name) - 4)
                        parsed = episodeIdentity(name, season)
                        cover = ""
                        banner = ""
                        if animeRoot <> ""
                            cover = artworkAt(fs, animeRoot, ["poster.jpg", "poster.png", "cover.jpg", "cover.png", "folder.jpg"])
                            banner = artworkAt(fs, animeRoot, ["banner.jpg", "banner.png", "fanart.jpg", "background.jpg"])
                        end if
                        rows.Push({id: full, title: title, episode: name, url: full, format: fmt, season: parsed.season, number: parsed.number, sortKey: parsed.sortKey, poster: cover, banner: banner, added: 0})
                    end if
                end if
            end if
        end if
    end for
end sub

function requestJson(url as String, payload = invalid as Dynamic) as Dynamic
    transfer = CreateObject("roUrlTransfer")
    transfer.SetCertificatesFile("common:/certs/ca-bundle.crt")
    transfer.InitClientCertificates()
    transfer.SetUrl(url)
    transfer.AddHeader("Accept", "application/json")
    port = CreateObject("roMessagePort")
    transfer.SetMessagePort(port)
    if payload = invalid
        started = transfer.AsyncGetToString()
    else
        transfer.AddHeader("Content-Type", "application/json")
        started = transfer.AsyncPostFromString(FormatJson(payload))
    end if
    if not started then return invalid
    event = wait(12000, port)
    if type(event) <> "roUrlEvent"
        transfer.AsyncCancel()
        return invalid
    end if
    if event.GetResponseCode() <> 200 then return invalid
    if Len(event.GetString()) > 3000000 then return invalid
    return ParseJson(event.GetString())
end function

function isText(value as Dynamic) as Boolean
    return type(value) = "String" or type(value) = "roString"
end function

function cleanText(value as Dynamic, maxLength as Integer) as String
    if not isText(value) then return ""
    html = CreateObject("roRegex", "<[^>]*>", "")
    return Left(html.ReplaceAll(value, " ").Trim(), maxLength)
end function

function joinGenres(value as Dynamic) as String
    if type(value) <> "roArray" then return ""
    text = ""
    for each genre in value
        if isText(genre)
            if text <> "" then text = text + ", "
            text = text + genre
        end if
    end for
    return Left(text, 240)
end function

function loadWifi(base as String) as Object
    rx = CreateObject("roRegex", "^http://(192[.]168[.][0-9]{1,3}[.][0-9]{1,3}|10[.][0-9]{1,3}[.][0-9]{1,3}[.][0-9]{1,3}|172[.](1[6-9]|2[0-9]|3[01])[.][0-9]{1,3}[.][0-9]{1,3}):[0-9]{1,5}/[a-zA-Z0-9_-]{16,64}$", "")
    if not rx.IsMatch(base) then return {ok: false, error: "Informe o endereço local completo exibido no celular."}
    data = requestJson(base + "/catalog")
    if type(data) <> "roAssociativeArray" then return {ok: false, error: "Não foi possível conectar. Confira o Wi-Fi e o compartilhador."}
    if type(data.items) <> "roArray" then return {ok: false, error: "Catálogo inválido."}
    rows = []
    idPattern = CreateObject("roRegex", "^[a-f0-9]{32}$", "")
    for each row in data.items
        if rows.Count() >= 2000 then exit for
        if type(row) = "roAssociativeArray"
            if isText(row.id) and isText(row.title) and isText(row.episode)
                if idPattern.IsMatch(row.id)
                    fmt = mediaFormat(row.episode)
                    if fmt <> ""
                        season = 1
                        if isText(row.seasonFolder) then season = seasonFolder(row.seasonFolder, 1)
                        parsed = episodeIdentity(row.episode, season)
                        item = {id: "wifi:" + row.id, title: Left(row.title, 250), episode: Left(row.episode, 250), url: base + "/media/" + row.id, format: fmt, season: parsed.season, number: parsed.number, sortKey: parsed.sortKey, poster: "", banner: "", subtitle: "", added: 0}
                        if row.poster = true then item.poster = base + "/poster/" + row.id
                        if row.banner = true then item.banner = base + "/banner/" + row.id
                        if row.subtitle = true then item.subtitle = base + "/subtitle/" + row.id + ".srt"
                        if type(row.added) = "Integer" or type(row.added) = "LongInteger" or type(row.added) = "Float" or type(row.added) = "Double" then item.added = row.added
                        rows.Push(item)
                    end if
                end if
            end if
        end if
    end for
    return {ok: true, rows: rows}
end function

function lookupMetadata(title as String, provider as String) as Object
    clock = CreateObject("roDateTime")
    candidates = []
    if provider = "AniList"
        response = requestJson("https://graphql.anilist.co", {query: "query ($name: String) { Page(page: 1, perPage: 6) { media(search: $name, type: ANIME) { id title { romaji } description(asHtml: false) coverImage { large } bannerImage genres averageScore seasonYear status format } } }", variables: {name: title}})
        if response <> invalid
            if response.data <> invalid
                if response.data.Page <> invalid
                    if type(response.data.Page.media) = "roArray"
                        for each item in response.data.Page.media
                            candidates.Push({title: cleanText(item.title.romaji, 160), description: cleanText(item.description, 1400), poster: cleanText(item.coverImage.large, 500), banner: cleanText(item.bannerImage, 500), genres: joinGenres(item.genres), score: item.averageScore, year: item.seasonYear, provider: provider, savedAt: clock.AsSeconds(), externalId: item.id, status: item.status, format: item.format})
                        end for
                    end if
                end if
            end if
        end if
    else
        transfer = CreateObject("roUrlTransfer")
        url = "https://kitsu.io/api/edge/anime?page%5Blimit%5D=6&filter%5Btext%5D=" + transfer.Escape(title)
        response = requestJson(url)
        if response <> invalid
            if type(response.data) = "roArray"
                for each entry in response.data
                    item = entry.attributes
                    poster = ""
                    banner = ""
                    year = 0
                    score = 0
                    if item.posterImage <> invalid then poster = cleanText(item.posterImage.large, 500)
                    if item.coverImage <> invalid then banner = cleanText(item.coverImage.large, 500)
                    if isText(item.startDate) then year = Val(Left(item.startDate, 4))
                    if isText(item.averageRating) then score = Val(item.averageRating)
                    candidates.Push({title: cleanText(item.canonicalTitle, 160), description: cleanText(item.synopsis, 1400), poster: poster, banner: banner, genres: "", score: score, year: year, provider: provider, savedAt: clock.AsSeconds(), externalId: entry.id, status: item.status, format: item.subtype})
                end for
            end if
        end if
    end if
    if candidates.Count() > 0 then return {ok: true, provider: provider, candidates: candidates}
    return {ok: false, error: "Metadados não encontrados em " + provider + "."}
end function

function lookupCharacters(id as Dynamic) as Object
    response = requestJson("https://graphql.anilist.co", {query: "query ($id: Int) { Media(id: $id, type: ANIME) { characters(page: 1, perPage: 24, sort: ROLE) { edges { role node { name { full } description(asHtml: false) image { medium } } } } } }", variables: {id: id}})
    rows = []
    if response <> invalid
        if response.data <> invalid
            media = response.data.Media
            if media <> invalid
                if media.characters <> invalid
                    if type(media.characters.edges) = "roArray"
                        for each edge in media.characters.edges
                            rows.Push({name: cleanText(edge.node.name.full, 150), role: cleanText(edge.role, 40), description: cleanText(edge.node.description, 1200), image: cleanText(edge.node.image.medium, 500)})
                        end for
                    end if
                end if
            end if
        end if
    end if
    if rows.Count() = 0 then return {ok: false, error: "Personagens indisponíveis."}
    return {ok: true, characters: rows}
end function
