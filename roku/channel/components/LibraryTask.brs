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
    else if op = "discoverPhone"
        result = discoverPhone()
    else if op = "pairPhone"
        result = pairPhone(data.origin, data.code)
    else if op = "resumePhone"
        result = rxResumePhone(data.pair)
    else if op = "unlinkPhone"
        removed=false
        if validWifiBase(data.base)
            response=requestJson(data.base+"/unlink",{},2000)
            if type(response)="roAssociativeArray" then removed=response.ok=true
        end if
        reg=CreateObject("roRegistrySection","ReiAnixTVPair")
        reg.Delete("pair")
        reg.Flush()
        result={ok:true,remoteRemoved:removed}
    else if op = "syncPhone"
        result = sendPhoneChanges(data.base, data.changes)
    else if op = "pullPhone"
        if validWifiBase(data.base)
            response = requestJson(data.base + "/state")
            if type(response) = "roAssociativeArray" then result = response
        end if
    else if op = "metadata"
        result = lookupMetadata(data.title, data.provider)
    else if op = "load"
        reg = CreateObject("roRegistrySection", "ReiAnixTV")
        saved = ParseJson(reg.Read("state"))
        if type(saved) <> "roAssociativeArray" then saved = {}
        saved.Delete("language")
        regPair=CreateObject("roRegistrySection","ReiAnixTVPair")
        pair=ParseJson(regPair.Read("pair"))
        if not rxValidPair(pair) then pair=invalid
        result = {ok: true, saved: saved, pair:pair}
    else if op = "artwork"
        result = cacheLocalArtwork(data.urls)
    else if op = "clearArtwork"
        fs = CreateObject("roFileSystem")
        if fs.Exists("cachefs:/reianix-tv-artwork") then fs.Delete("cachefs:/reianix-tv-artwork")
        result = {ok: true}
    else if op = "save"
        result = persistState(data)
    else if op = "backupExport"
        result = exportBackup(data.base, data.state)
    else if op = "backupImport"
        result = importBackup(data.base)
    else if op = "translate"
        result = translateSynopsis(data.description)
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
    kind = "episode"
    special = CreateObject("roRegex", "(^|[ ._(-])(ova|oad|ona|special|extra|sp)([ ._)-]|$)", "i")
    movie = CreateObject("roRegex", "(^|[ ._(-])(movie|filme)([ ._)-]|$)", "i")
    if special.IsMatch(name)
        kind = "special"
        season = 0
    else if movie.IsMatch(name)
        kind = "movie"
    end if
    return {season: season, number: number, kind: kind, sortKey: Right("000" + StrI(season).Trim(), 3) + ":" + Right("00000" + StrI(number).Trim(), 5) + ":" + LCase(name)}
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
                        if not genericFolder(name) or isAlbumFolder(fs, full + "/")
                            group = name
                            root = full + "/"
                        end if
                    end if
                    scanDirectory(fs, full + "/", group, root, seasonFolder(name, season), rows, depth + 1)
                else if stat.type = "file"
                    fmt = mediaFormat(name)
                    if fmt <> ""
                        title = folder
                        if title = "" then title = mediaTitle(name)
                        parsed = episodeIdentity(name, season)
                        cover = ""
                        banner = ""
                        if animeRoot <> ""
                            cover = artworkAt(fs, animeRoot, ["poster.jpg", "poster.png", "cover.jpg", "cover.png", "folder.jpg"])
                            banner = artworkAt(fs, animeRoot, ["banner.jpg", "banner.png", "fanart.jpg", "background.jpg"])
                        end if
                        subtitle = path + Left(name, Len(name) - 4) + ".srt"
                        if not fs.Exists(subtitle) then subtitle = ""
                        rows.Push({id: full, title: title, episode: name, url: full, format: fmt, season: parsed.season, number: parsed.number, sortKey: parsed.sortKey, poster: cover, banner: banner, subtitle: subtitle, added: 0, kind: parsed.kind})
                    end if
                end if
            end if
        end if
    end for
end sub

function requestJson(url as String, payload = invalid as Dynamic, timeoutMs = 12000 as Integer) as Dynamic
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
    event = wait(timeoutMs, port)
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

function validWifiBase(base as String) as Boolean
    rx = CreateObject("roRegex", "^http://(192[.]168[.][0-9]{1,3}[.][0-9]{1,3}|10[.][0-9]{1,3}[.][0-9]{1,3}[.][0-9]{1,3}|172[.](1[6-9]|2[0-9]|3[01])[.][0-9]{1,3}[.][0-9]{1,3}):[0-9]{1,5}/[a-zA-Z0-9_-]{16,64}$", "")
    return rx.IsMatch(base)
end function

function loadWifi(base as String) as Object
    if not validWifiBase(base) then return {ok: false, error: "Informe o endereço local completo exibido no celular."}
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
                        item = {id: "wifi:" + row.id, title: Left(row.title, 250), episode: Left(row.episode, 250), url: base + "/media/" + row.id, format: fmt, season: parsed.season, number: parsed.number, kind: parsed.kind, sortKey: parsed.sortKey, poster: "", banner: "", subtitle: "", added: 0}
                        if row.poster = true then item.poster = base + "/poster/" + row.id
                        if row.banner = true then item.banner = base + "/banner/" + row.id
                        if row.subtitle = true then item.subtitle = base + "/subtitle/" + row.id + ".srt"
                        if type(row.added) = "Integer" or type(row.added) = "LongInteger" or type(row.added) = "Float" or type(row.added) = "Double" then item.added = row.added
                        if data.native = true and isText(row.animeId)
                            if idPattern.IsMatch(row.animeId)
                                item.id = "phone:" + row.id
                                item.phoneId = row.id
                                item.phoneAnime = row.animeId
                                item.season = row.season
                                item.number = row.number
                                item.sortKey = Right("000" + StrI(Int(row.season)).Trim(), 3) + ":" + Right("00000" + StrI(Int(row.number)).Trim(), 5) + ":" + LCase(item.episode)
                                item.progress = row.progress
                                item.watched = row.watched
                                item.recent = row.recent
                            end if
                        end if
                        rows.Push(item)
                    end if
                end if
            end if
        end if
    end for
    return {ok: true, rows: rows, native: data.native = true, animes: data.animes}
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

function exportBackup(base as String, state as Object) as Object
    if not validWifiBase(base) then return {ok: false, error: "Conecte o compartilhador local."}
    ' Do not export the network address/token, or device-specific source preferences.
    state.Delete("base")
    state.Delete("source")
    state.Delete("usb")
    result = requestJson(base + "/backup", {format: "reianix-roku", version: 1, state: state})
    if type(result) = "roAssociativeArray"
        if result.ok = true then return {ok: true}
    end if
    return {ok: false, error: "Backup indisponível. Inicie o compartilhador com --backup-dir."}
end function

function importBackup(base as String) as Object
    if not validWifiBase(base) then return {ok: false, error: "Conecte o compartilhador local."}
    result = requestJson(base + "/backup")
    if type(result) = "roAssociativeArray"
        if result.format = "reianix-roku" and result.version = 1
            if type(result.state) = "roAssociativeArray"
                result.state.Delete("language")
                return {ok: true, saved: result.state}
            end if
        end if
    end if
    return {ok: false, error: "Nenhum backup válido disponível no compartilhador."}
end function

' MyMemory GET only: send public English synopsis in bounded UTF-8 segments.
' Never submit user notes or files. Preserve original when any segment fails.
function translateSynopsis(description as String) as Object
    if description = "" then return {ok: false, error: "Sinopse indisponível."}
    transfer = CreateObject("roUrlTransfer")
    text = ""
    part = ""
    words = description.Split(" ")
    segments = []
    for each word in words
        candidate = word
        if part <> "" then candidate = part + " " + word
        ' Escape length is a conservative upper bound of the UTF-8 byte length.
        if Len(transfer.Escape(candidate)) > 470
            if part = "" then return {ok: false, error: "Trecho longo demais para tradução."}
            segments.Push(part)
            part = word
            if Len(transfer.Escape(part)) > 470 then return {ok: false, error: "Trecho longo demais para tradução."}
        else
            part = candidate
        end if
    end for
    if part <> "" then segments.Push(part)
    if segments.Count() > 16 then return {ok: false, error: "Sinopse longa demais para o serviço."}
    for each segment in segments
        url = "https://api.mymemory.translated.net/get?q=" + transfer.Escape(segment) + "&langpair=en%7Cpt"
        response = requestJson(url)
        if response = invalid then return {ok: false, error: "Tradução temporariamente indisponível."}
        if response.responseStatus <> 200 then return {ok: false, error: "Limite do serviço de tradução ou erro de conexão."}
        if response.responseData = invalid then return {ok: false, error: "Tradução indisponível."}
        translated = cleanText(response.responseData.translatedText, 700)
        if translated = "" then return {ok: false, error: "Tradução incompleta."}
        if text <> "" then text = text + " "
        text = text + translated
    end for
    return {ok: true, text: Left(text, 2800)}
end function

function genericFolder(name as String) as Boolean
    clean = LCase(name.Trim())
    return clean = "anime" or clean = "animes" or clean = "videos" or clean = "video" or clean = "media" or clean = "library" or clean = "biblioteca" or clean = "downloads"
end function

function mediaTitle(filename as String) as String
    title = filename
    if Len(title) > 4 then title = Left(title, Len(title) - 4)
    leadingGroup = CreateObject("roRegex", "^\\[[^]]+\\][ ._-]*", "")
    title = leadingGroup.Replace(title, "")
    episode = CreateObject("roRegex", "[ ._-]+(s[0-9]{1,3}[ ._-]*e[0-9]{1,4}|ep[ ._-]*[0-9]{1,4}|e[0-9]{1,4}|[0-9]{1,3})([ ._\\[(-].*|$)", "i")
    title = episode.Replace(title, "")
    title = title.Trim()
    if title = "" then return filename
    return title
end function

function isAlbumFolder(fs as Object, path as String) as Boolean
    entries = fs.GetDirectoryListing(path)
    if entries = invalid then return false
    season = CreateObject("roRegex", "^(season|temporada|s)[ _.-]*[0-9]{1,3}$", "i")
    for each entry in entries
        if mediaFormat(entry) <> "" or season.IsMatch(entry) then return true
    end for
    return false
end function

' Cache only user-owned local sidecars, not a bulk copy of metadata-provider artwork.
' cachefs may be evicted by Roku; all entries are revalidated before use.
function cacheLocalArtwork(urls as Object) as Object
    fs = CreateObject("roFileSystem")
    root = "cachefs:/reianix-tv-artwork"
    if not fs.Exists(root)
        if not fs.CreateDirectory(root) then return {ok: true, cached: {}}
    end if
    pattern = CreateObject("roRegex", "^http://(192[.]168[.][0-9]{1,3}[.][0-9]{1,3}|10[.][0-9]{1,3}[.][0-9]{1,3}[.][0-9]{1,3}|172[.](1[6-9]|2[0-9]|3[01])[.][0-9]{1,3}[.][0-9]{1,3}):[0-9]{1,5}/[a-zA-Z0-9_-]{16,64}/(poster|banner)/[a-f0-9]{32}$", "")
    cached = {}
    entries = fs.GetDirectoryListing(root)
    if entries <> invalid
        count = 0
        total = 0
        for each name in entries
            stat = fs.Stat(root + "/" + name)
            if stat <> invalid
                if stat.type = "file"
                    count = count + 1
                    total = total + stat.size
                end if
            end if
        end for
        ' Do not let a large catalog fill the cache or keep stale tokens forever.
        if count >= 80 or total > 48 * 1024 * 1024
            fs.Delete(root)
            if not fs.CreateDirectory(root) then return {ok: true, cached: {}}
            cleared = true
        else
            cleared = false
        end if
    else
        cleared = false
    end if
    for each url in urls
        if isText(url)
            if pattern.IsMatch(url)
                bytes = CreateObject("roByteArray")
                bytes.FromAsciiString(url)
                digest = CreateObject("roEVPDigest")
                digest.Setup("sha256")
                file = root + "/" + digest.Process(bytes)
                if not fs.Exists(file)
                    transfer = CreateObject("roUrlTransfer")
                    transfer.SetUrl(url)
                    port = CreateObject("roMessagePort")
                    transfer.SetMessagePort(port)
                    if transfer.AsyncGetToFile(file)
                        event = wait(6000, port)
                        if type(event) = "roUrlEvent"
                            if event.GetResponseCode() <> 200 then fs.Delete(file)
                        else
                            transfer.AsyncCancel()
                            if fs.Exists(file) then fs.Delete(file)
                        end if
                    end if
                end if
                if fs.Exists(file)
                    stat = fs.Stat(file)
                    if stat <> invalid
                        if stat.size > 0 and stat.size <= 12 * 1024 * 1024
                            cached[url] = file
                        else
                            fs.Delete(file)
                        end if
                    end if
                end if
            end if
        end if
    end for
    return {ok: true, cached: cached, cleared: cleared}
end function

function discoverPhone() as Object
    socket = CreateObject("roDatagramSocket")
    port = CreateObject("roMessagePort")
    socket.SetMessagePort(port)
    socket.SetBroadcast(true)
    bindAddress = CreateObject("roSocketAddress")
    bindAddress.SetPort(0)
    if not socket.SetAddress(bindAddress) then return {ok: false, error: "Rede local indisponível."}
    address = CreateObject("roSocketAddress")
    address.SetHostName("255.255.255.255")
    address.SetPort(45873)
    socket.SetSendToAddress(address)
    socket.NotifyReadable(true)
    info = CreateObject("roDeviceInfo")
    message = FormatJson({type: "reianix-roku-discover-v1", name: info.GetFriendlyName()})
    found = {}
    clock = CreateObject("roTimespan")
    clock.Mark()
    rxSendDiscovery(socket,address,info,message)
    while clock.TotalMilliseconds() < 4500
        event = wait(600, port)
        if type(event) = "roSocketEvent"
            if socket.IsReadable()
                raw = socket.ReceiveStr(1024)
                result = ParseJson(raw)
                if type(result) = "roAssociativeArray"
                    if result.type = "reianix-phone-v1" and isText(result.origin)
                        if validWifiBase(result.origin + "/0000000000000000")
                            source = socket.GetReceivedFromAddress()
                            if source <> invalid
                                host = result.origin.Split("/")[2].Split(":")[0]
                                if source.GetHostName() = host
                                    label="ReiAnix Android"
                                    if result.hotspot=true then label=label+" • Roteador Wi-Fi"
                                    found[result.origin] = {origin: result.origin, name: label}
                                end if
                            end if
                        end if
                    end if
                end if
            end if
        else
            rxSendDiscovery(socket,address,info,message)
        end if
    end while
    socket.Close()
    devices = []
    for each key in found
        devices.Push(found[key])
    end for
    return {ok: true, devices: devices}
end function

function pairPhone(origin as String, code as String) as Object
    if not validWifiBase(origin + "/0000000000000000") then return {ok: false, error: "Endereço inválido."}
    pattern = CreateObject("roRegex", "^[0-9]{6}$", "")
    if not pattern.IsMatch(code) then return {ok: false, error: "Digite os seis números do código."}
    result = requestJson(origin + "/pair", {code: code})
    if type(result) <> "roAssociativeArray" then return {ok: false, error: "Celular indisponível."}
    if result.ok <> true or not isText(result.token) then return {ok: false, error: "Código inválido ou expirado. Aperte Conectar no celular novamente."}
    base = origin + "/" + result.token
    if not validWifiBase(base) then return {ok: false, error: "Sessão inválida."}
    catalog = loadWifi(base)
    if catalog.ok = true
        catalog.base = base
        if isText(result.pairId) and isText(result.pairKey)
            pair={id:result.pairId,key:result.pairKey,origin:origin}
            if rxValidPair(pair)
                rxWritePair(pair)
                catalog.pair=pair
            end if
        end if
    end if
    return catalog
end function

function sendPhoneChanges(base as String, changes as Object) as Object
    if not validWifiBase(base) then return {ok: false, sent: 0}
    count = 0
    for each change in changes
        result = requestJson(base + "/sync", change)
        if type(result) <> "roAssociativeArray" then exit for
        if result.ok <> true then exit for
        count = count + 1
    end for
    return {ok: count = changes.Count(), sent: count}
end function


' Broadcast plus the Wi-Fi gateway (the phone itself when Roku uses its hotspot).
sub rxSendDiscovery(socket as Object,address as Object,info as Object,message as String)
    socket.SetSendToAddress(address)
    socket.SendStr(message)
    connection=info.GetConnectionInfo()
    if connection=invalid then return
    if not isText(connection.gateway) then return
    if not validWifiBase("http://"+connection.gateway+":45873/0000000000000000") then return
    gateway=CreateObject("roSocketAddress")
    gateway.SetHostName(connection.gateway)
    gateway.SetPort(45873)
    socket.SetSendToAddress(gateway)
    socket.SendStr(message)
    socket.SetSendToAddress(address)
end sub

function rxValidPair(pair as Dynamic) as Boolean
    if type(pair)<>"roAssociativeArray" then return false
    if not isText(pair.id) or not isText(pair.key) or not isText(pair.origin) then return false
    ids=CreateObject("roRegex","^[a-f0-9]{32}$","")
    keys=CreateObject("roRegex","^[a-f0-9]{64}$","")
    return ids.IsMatch(pair.id) and keys.IsMatch(pair.key) and validWifiBase(pair.origin+"/0000000000000000")
end function

sub rxWritePair(pair as Object)
    reg=CreateObject("roRegistrySection","ReiAnixTVPair")
    reg.Write("pair",FormatJson(pair))
    reg.Flush()
end sub

function rxPairMac(key as String,message as String) as String
    hmac=CreateObject("roHMAC")
    if hmac=invalid then return ""
    secret=CreateObject("roByteArray")
    secret.FromAsciiString(key)
    if hmac.Setup("sha256",secret)<>0 then return ""
    bytes=CreateObject("roByteArray")
    bytes.FromAsciiString(message)
    digest=hmac.Process(bytes)
    if digest=invalid then return ""
    return LCase(digest.ToHexString())
end function

function rxTryResume(origin as String,pair as Object) as Object
    if not validWifiBase(origin+"/0000000000000000") then return {ok:false}
    info=CreateObject("roDeviceInfo")
    client=LCase(info.GetRandomUUID().Replace("-",""))
    pattern=CreateObject("roRegex","^[a-f0-9]{32}$","")
    if not pattern.IsMatch(client) then return {ok:false}
    hello=requestJson(origin+"/resumeHello",{pairId:pair.id,clientNonce:client},1800)
    if type(hello)<>"roAssociativeArray" then return {ok:false}
    if hello.ok<>true or hello.pairId<>pair.id then return {ok:false}
    if not isText(hello.serverNonce) or not isText(hello.proof) then return {ok:false}
    if not pattern.IsMatch(hello.serverNonce) then return {ok:false}
    message=pair.id+"|"+client+"|"+hello.serverNonce+"|"+origin
    expected=rxPairMac(pair.key,"phone|"+message)
    if expected="" or expected<>hello.proof then return {ok:false}
    proof=rxPairMac(pair.key,"tv|"+message)
    session=Left(rxPairMac(pair.key,"session|"+message),32)
    if proof="" or not pattern.IsMatch(session) then return {ok:false}
    confirm=requestJson(origin+"/resumeConfirm",{pairId:pair.id,clientNonce:client,serverNonce:hello.serverNonce,proof:proof},3000)
    if type(confirm)<>"roAssociativeArray" then return {ok:false}
    if confirm.ok<>true then return {ok:false}
    verified=rxPairMac(pair.key,"confirmed|"+session)
    if verified="" or verified<>confirm.proof then return {ok:false}
    base=origin+"/"+session
    catalog=loadWifi(base)
    if catalog.ok=true and catalog.native=true
        pair.origin=origin
        rxWritePair(pair)
        catalog.pair=pair
        catalog.base=base
        return catalog
    end if
    return {ok:false}
end function

function rxResumePhone(pair as Object) as Object
    if not rxValidPair(pair) then return {ok:false,error:"Pareamento inválido."}
    result=rxTryResume(pair.origin,pair)
    if result.ok=true then return result
    found=discoverPhone()
    if found.ok=true
        tried=0
        for each phone in found.devices
            if phone.origin<>pair.origin
                result=rxTryResume(phone.origin,pair)
                if result.ok=true then return result
                tried=tried+1
                if tried>=6 then exit for
            end if
        end for
    end if
    return {ok:false,error:"Aguardando celular vinculado. Ative o compartilhamento no ReiAnix."}
end function
