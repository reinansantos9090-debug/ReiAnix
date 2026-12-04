sub init()
    m.top.functionName = "runJob"
end sub

sub runJob()
    op = m.top.operation
    data = m.top.input
    result = { ok: false, error: "Operação desconhecida" }
    if op = "usb"
        result = scanUsb()
    else if op = "wifi"
        result = loadWifi(data.base)
    else if op = "metadata"
        result = lookupMetadata(data.title, data.provider)
    else if op = "load"
        reg = CreateObject("roRegistrySection", "ReiAnixTV")
        saved = ParseJson(reg.Read("state"))
        if saved = invalid then saved = {}
        result = { ok: true, saved: saved }
    else if op = "save"
        reg = CreateObject("roRegistrySection", "ReiAnixTV")
        ok = reg.Write("state", FormatJson(data))
        if ok then ok = reg.Flush()
        result = { ok: ok }
    end if
    m.top.result = result
end sub

function scanUsb() as Object
    fs = CreateObject("roFileSystem")
    rows = []
    for each volume in fs.GetVolumeList()
        if Left(volume, 3) = "ext"
            root = volume
            if Right(root, 1) <> "/" then root = root + "/"
            scanDirectory(fs, root, "", rows, 0)
        end if
    end for
    return { ok: true, rows: rows }
end function

sub scanDirectory(fs as Object, path as String, folder as String, rows as Object, depth as Integer)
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
                    if group = "" then group = name
                    scanDirectory(fs, full + "/", group, rows, depth + 1)
                else if stat.type = "file"
                    fmt = mediaFormat(name)
                    if fmt <> ""
                        title = folder
                        if title = "" then title = name
                        rows.Push({ id: full, title: title, episode: name, url: full, format: fmt })
                    end if
                end if
            end if
        end if
    end for
end sub

function mediaFormat(name as String) as String
    ext = LCase(name)
    if Right(ext, 4) = ".mkv" then return "mkv"
    if Right(ext, 4) = ".mp4" or Right(ext, 4) = ".m4v" or Right(ext, 4) = ".mov" then return "mp4"
    return ""
end function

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
    return ParseJson(event.GetString())
end function

function loadWifi(base as String) as Object
    ' No public sources, arbitrary stream URLs, or server-provided redirects in the catalog.
    rx = CreateObject("roRegex", "^http://(192\\.168\\.[0-9]{1,3}\\.[0-9]{1,3}|10\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}|172\\.(1[6-9]|2[0-9]|3[01])\\.[0-9]{1,3}\\.[0-9]{1,3}):[0-9]{1,5}/[a-zA-Z0-9_-]{16,64}$", "")
    if not rx.IsMatch(base) then return { ok: false, error: "Informe o endereço local completo exibido no celular." }
    data = requestJson(base + "/catalog")
    if type(data) <> "roAssociativeArray" then return { ok: false, error: "Não foi possível conectar. Confira o Wi-Fi e o compartilhador." }
    if type(data.items) <> "roArray" then return { ok: false, error: "Catálogo inválido." }
    rows = []
    idPattern = CreateObject("roRegex", "^[a-f0-9]{32}$", "")
    for each row in data.items
        if rows.Count() >= 2000 then exit for
        if type(row) = "roAssociativeArray"
            if type(row.id) = "roString" or type(row.id) = "String"
                if idPattern.IsMatch(row.id)
                    if type(row.title) = "roString" or type(row.title) = "String"
                        if type(row.episode) = "roString" or type(row.episode) = "String"
                            fmt = mediaFormat(row.episode)
                            if fmt <> ""
                                rows.Push({ id: "wifi:" + row.id, title: row.title, episode: row.episode, url: base + "/media/" + row.id, format: fmt })
                            end if
                        end if
                    end if
                end if
            end if
        end if
    end for
    return { ok: true, rows: rows }
end function

function lookupMetadata(title as String, provider as String) as Object
    if provider = "AniList"
        response = requestJson("https://graphql.anilist.co", { query: "query ($name: String) { Media(search: $name, type: ANIME) { title { romaji } description(asHtml: false) coverImage { large } } }", variables: { name: title } })
        if response <> invalid
            if response.data <> invalid
                item = response.data.Media
                if item <> invalid
                    return { ok: true, title: item.title.romaji, description: item.description, poster: item.coverImage.large, provider: provider }
                end if
            end if
        end if
    else
        transfer = CreateObject("roUrlTransfer")
        url = "https://kitsu.io/api/edge/anime?page%5Blimit%5D=1&filter%5Btext%5D=" + transfer.Escape(title)
        response = requestJson(url)
        if response <> invalid
            if type(response.data) = "roArray"
                if response.data.Count() > 0
                    item = response.data[0].attributes
                    poster = ""
                    if item.posterImage <> invalid then poster = item.posterImage.large
                    return { ok: true, title: item.canonicalTitle, description: item.synopsis, poster: poster, provider: provider }
                end if
            end if
        end if
    end if
    return { ok: false, error: "Metadados não encontrados em " + provider + "." }
end function
