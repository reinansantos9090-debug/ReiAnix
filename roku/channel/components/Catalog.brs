' Shared catalog model; derived groups and home sections are built once per scan.
function rxText(value as Dynamic, fallback = "" as String) as String
    if value = invalid then return fallback
    if type(value) = "String" or type(value) = "roString" then return value
    return fallback
end function

function rxMap(value as Dynamic) as Object
    if type(value) = "roAssociativeArray" then return value
    return {}
end function

function rxArray(value as Dynamic) as Object
    if type(value) = "roArray" then return value
    return []
end function

function rxNumber(value as Dynamic) as Double
    if value = invalid then return 0
    if type(value) = "Integer" or type(value) = "LongInteger" or type(value) = "Float" or type(value) = "Double" or type(value) = "roInt" or type(value) = "roInteger" or type(value) = "roLongInteger" or type(value) = "roFloat" or type(value) = "roDouble" then return value
    return 0
end function

function rxStringNumber(value as Dynamic) as String
    return StrI(Int(rxNumber(value))).Trim()
end function

function rxDefaults() as Object
    return { version: 5, profileAvatar: "", profileWallpaper: "", artworkCache: true, userRatings: {}, bookmarks: {}, sourceFilter: "all", genreFilter: "", minRating: 0, heroEnabled: true, posterTitles: true, episodeEdits: {}, collectionOrder: {}, accent: "blue", profileName: "ReiAnix", profileFrame: "classic", favorites: {}, progress: {}, history: {}, recent: {}, pinned: {}, notes: {}, tags: {}, tracking: {}, collections: {}, metadata: {}, theme: "dark", language: "pt", sort: "title", filter: "all", density: "normal", autoplay: false, resume: true, base: "", source: "", usb: true }
end function

sub rxRestore(data as Dynamic)
    m.saved = rxDefaults()
    source = rxMap(data)
    for each key in m.saved
        if source.DoesExist(key)
            if type(m.saved[key]) = "roAssociativeArray"
                m.saved[key] = rxMap(source[key])
            else if source[key] <> invalid
                m.saved[key] = source[key]
            end if
        end if
    end for
    m.saved.version = 5
    if m.saved.theme <> "light" and m.saved.theme <> "dark" then m.saved.theme = "dark"
    if not rxValidLanguage(rxText(m.saved.language)) then m.saved.language = "en"
    if not (type(m.saved.resume) = "Boolean" or type(m.saved.resume) = "roBoolean") then m.saved.resume = true
    if not (type(m.saved.autoplay) = "Boolean" or type(m.saved.autoplay) = "roBoolean") then m.saved.autoplay = false
    if not (type(m.saved.usb) = "Boolean" or type(m.saved.usb) = "roBoolean") then m.saved.usb = true
    if not (type(m.saved.artworkCache) = "Boolean" or type(m.saved.artworkCache) = "roBoolean") then m.saved.artworkCache = true
    if not (type(m.saved.heroEnabled) = "Boolean" or type(m.saved.heroEnabled) = "roBoolean") then m.saved.heroEnabled = true
end sub

function rxNow() as Dynamic
    clock = CreateObject("roDateTime")
    return clock.AsSeconds()
end function

sub rxMergeSource(kind as String, rows as Object)
    m.sources[kind] = rows
    m.rows = []
    for each key in m.sources
        for each row in m.sources[key]
            if m.rows.Count() >= 4000 then exit for
            copy = {}
            copy.Append(row)
            copy.sourceKind = key
            m.rows.Push(copy)
        end for
    end for
    rxBuildGroups()
end sub

sub rxBuildGroups()
    m.groups = []
    m.byId = {}
    m.episodesById = {}
    for each row in m.rows
        title = rxText(row.title, row.episode)
        key = LCase(title.Trim())
        if key = "" then key = LCase(row.id)
        if not m.byId.DoesExist(key)
            group = { id: key, title: title, episodes: [], poster: "", banner: "", added: 0, recent: 0, completed: 0, inProgress: false, seasonCount: 0 }
            m.byId[key] = group
            m.groups.Push(group)
        end if
        group = m.byId[key]
        if not m.episodesById.DoesExist(row.id)
            row.groupId = key
            edit = m.saved.episodeEdits[row.id]
            if edit <> invalid
                row.season = rxNumber(edit.season)
                row.number = rxNumber(edit.number)
                if rxText(edit.title) <> "" then row.episode = edit.title
                row.sortKey = Right("000" + rxStringNumber(row.season), 3) + ":" + Right("00000" + rxStringNumber(row.number), 5) + ":" + LCase(row.episode)
            end if
            m.episodesById[row.id] = row
            if row.sortKey = invalid then row.sortKey = LCase(row.episode)
            group.episodes.Push(row)
            if group.poster = "" then group.poster = rxText(row.poster)
            if group.banner = "" then group.banner = rxText(row.banner)
            if rxNumber(row.added) > group.added then group.added = row.added
        end if
    end for
    for each group in m.groups
        group.episodes.SortBy("sortKey")
        seasons = {}
        for each ep in group.episodes
            season = rxStringNumber(ep.season)
            seasons[season] = true
        end for
        group.seasonCount = seasons.Count()
    end for
    rxRefreshSummaries()
end sub

sub rxRefreshSummaries()
    for each group in m.groups
        group.completed = 0
        group.inProgress = false
        group.recent = 0
        group.titleSort = LCase(group.title)
        group.rating = 0
        meta = m.saved.metadata[group.id]
        if meta <> invalid then group.rating = rxNumber(meta.score)
        if m.saved.userRatings.DoesExist(group.id) then group.rating = rxNumber(m.saved.userRatings[group.id])
        for each ep in group.episodes
            if rxNumber(m.saved.progress[ep.id]) > 0 then group.inProgress = true
            if m.saved.history[ep.id] = "completed" then group.completed = group.completed + 1
            stamp = rxNumber(m.saved.recent[ep.id])
            if stamp > group.recent then group.recent = stamp
        end for
        group.hasUsb = false
        group.hasWifi = false
        for each episode in group.episodes
            if episode.sourceKind = "usb" then group.hasUsb = true
            if episode.sourceKind = "wifi" then group.hasWifi = true
        end for
        group.unwatched = group.episodes.Count() - group.completed
        group.total = group.episodes.Count()
    end for
end sub

function rxTracking(group as Object) as String
    status = rxText(m.saved.tracking[group.id])
    if status <> "" then return status
    if group.completed >= group.episodes.Count() then return "completed"
    if group.inProgress or group.completed > 0 then return "watching"
    return "planned"
end function

function rxMatches(group as Object, page as String) as Boolean
    if page = "favorites" and not m.saved.favorites.DoesExist(group.id) then return false
    if page = "continue" and not group.inProgress then return false
    if page = "history" and group.recent = 0 then return false
    if page = "collection"
        collection = m.saved.collections[m.collectionName]
        if collection = invalid then return false
        if not collection.DoesExist(group.id) then return false
    end if
    if page = "search"
        query = LCase(m.query)
        if query <> ""
            text = LCase(group.title + " " + rxText(m.saved.tags[group.id]) + " " + rxText(m.saved.notes[group.id]))
            meta = m.saved.metadata[group.id]
            if meta <> invalid then text = text + " " + LCase(rxText(meta.title) + " " + rxText(meta.genres))
            if Instr(1, text, query) = 0 then return false
        end if
    end if
    if page = "library" or page = "search"
        if m.saved.sourceFilter = "usb" and not group.hasUsb then return false
        if m.saved.sourceFilter = "wifi" and not group.hasWifi then return false
        if group.rating < rxNumber(m.saved.minRating) then return false
        if m.saved.genreFilter <> ""
            meta = m.saved.metadata[group.id]
            if meta = invalid then return false
            if not rxHasGenre(meta, m.saved.genreFilter) then return false
        end if
        filter = m.saved.filter
        if filter = "unwatched" and group.unwatched = 0 then return false
        if filter = "pinned" and not m.saved.pinned.DoesExist(group.id) then return false
        if filter <> "all" and filter <> "unwatched" and filter <> "pinned"
            if rxTracking(group) <> filter then return false
        end if
    end if
    if page = "genre"
        meta = m.saved.metadata[group.id]
        if meta = invalid then return false
        if not rxHasGenre(meta, m.genre) then return false
    end if
    return true
end function

function rxSorted(page as String) as Object
    result = []
    for each group in m.groups
        if rxMatches(group, page) then result.Push(group)
    end for
    sort = m.saved.sort
    if page = "history" or page = "continue" then sort = "recent"
    if sort = "recent"
        result.SortBy("recent", "r")
    else if sort = "added"
        result.SortBy("added", "r")
    else if sort = "rating"
        result.SortBy("rating", "r")
    else if sort = "episodes"
        result.SortBy("unwatched", "r")
    else if sort = "titleDesc"
        result.SortBy("titleSort", "r")
    else
        result.SortBy("titleSort")
    end if
    pinned = []
    regular = []
    for each group in result
        if m.saved.pinned.DoesExist(group.id)
            pinned.Push(group)
        else
            regular.Push(group)
        end if
    end for
    pinned.Append(regular)
    if page = "collection" then return rxOrderedCollection(pinned)
    return pinned
end function

function rxHomeSections() as Object
    sections = []
    rxAddSection(sections, rxTextLocale("Continuar assistindo", "Continue watching", "Seguir viendo"), rxSorted("continue"))
    added = []
    added.Append(m.groups)
    added.SortBy("added", "r")
    rxAddSection(sections, rxTextLocale("Adicionados recentemente", "Recently added", "Añadidos recientemente"), added)
    rxAddSection(sections, rxTextLocale("Favoritos", "Favorites", "Favoritos"), rxSorted("favorites"))
    rxAddSection(sections, rxTextLocale("Assistidos recentemente", "Recently watched", "Vistos recientemente"), rxSorted("history"))
    rated = []
    for each group in m.groups
        if group.rating > 0 then rated.Push(group)
    end for
    rated.SortBy("rating", "r")
    rxAddSection(sections, rxTextLocale("Mais bem avaliados", "Top rated", "Mejor valorados"), rated)
    airing = []
    movies = []
    genres = {}
    for each group in m.groups
        meta = m.saved.metadata[group.id]
        if meta <> invalid
            status = LCase(rxText(meta.status))
            format = LCase(rxText(meta.format))
            if status = "releasing" or status = "current" then airing.Push(group)
            if format = "movie" then movies.Push(group)
            for each name in rxText(meta.genres).Split(",")
                clean = name.Trim()
                if clean <> ""
                    if not genres.DoesExist(clean) then genres[clean] = []
                    genres[clean].Push(group)
                end if
            end for
        end if
    end for
    rxAddSection(sections, rxTextLocale("Em lançamento", "Airing", "En emisión"), airing)
    rxAddSection(sections, rxTextLocale("Filmes", "Movies", "Películas"), movies)
    for each name in genres
        if sections.Count() >= 15 then exit for
        rxAddSection(sections, name, genres[name])
    end for
    all = []
    all.Append(m.groups)
    all.SortBy("titleSort")
    rxAddSection(sections, rxTextLocale("Recomendações da biblioteca", "Library recommendations", "Recomendaciones de biblioteca"), rxRecommendations(invalid))
    rxAddSection(sections, rxTextLocale("Disponíveis", "Available", "Disponibles"), all)
    return sections
end function

sub rxAddSection(sections as Object, title as String, groups as Object)
    if groups.Count() = 0 then return
    items = []
    for each group in groups
        if items.Count() >= 24 then exit for
        items.Push(group)
    end for
    sections.Push({title: title, groups: items})
end sub

function rxCover(group as Object, banner = false as Boolean) as String
    meta = m.saved.metadata[group.id]
    if banner
        if group.banner <> "" then return rxCachedArtwork(group.banner)
        if meta <> invalid then return rxText(meta.banner)
        return ""
    end if
    if group.poster <> "" then return rxCachedArtwork(group.poster)
    if meta <> invalid
        if rxText(meta.poster) <> "" then return meta.poster
    end if
    return "pkg:/images/poster-placeholder.png"
end function

function rxEpisodeLabel(ep as Object) as String
    label = ep.episode
    if rxText(ep.kind) = "special" then label = "★ " + label
    if rxNumber(ep.number) > 0
        label = "S" + rxStringNumber(ep.season) + " • E" + rxStringNumber(ep.number) + "  " + ep.episode
    end if
    if m.saved.history[ep.id] = "completed" then label = "✓ " + label
    if rxNumber(m.saved.progress[ep.id]) > 0 then label = "▶ " + label
    return label
end function

function rxNext(group as Object) as Dynamic
    for each ep in group.episodes
        if rxNumber(m.saved.progress[ep.id]) > 0 then return ep
    end for
    for each ep in group.episodes
        if m.saved.history[ep.id] <> "completed" then return ep
    end for
    if group.episodes.Count() > 0 then return group.episodes[0]
    return invalid
end function

' Recommend only files in the user's catalog; no online playback sources.
function rxRecommendations(anchor as Dynamic) as Object
    weights = {}
    for each group in m.groups
        include = group.recent > 0 or m.saved.favorites.DoesExist(group.id)
        if anchor <> invalid then include = group.id = anchor.id
        if include
            meta = m.saved.metadata[group.id]
            if meta <> invalid
                for each genre in rxText(meta.genres).Split(",")
                    key = LCase(genre.Trim())
                    if key <> "" then weights[key] = rxNumber(weights[key]) + 1
                end for
            end if
        end if
    end for
    ranked = []
    for each group in m.groups
        include = group.unwatched > 0
        if anchor <> invalid then include = include and group.id <> anchor.id
        if include
            points = 0
            meta = m.saved.metadata[group.id]
            if meta <> invalid
                for each genre in rxText(meta.genres).Split(",")
                    points = points + rxNumber(weights[LCase(genre.Trim())])
                end for
            end if
            if points > 0
                ranked.Push({group: group, rank: points * 1000 + group.rating})
            end if
        end if
    end for
    ranked.SortBy("rank", "r")
    result = []
    for each item in ranked
        if result.Count() >= 24 then exit for
        result.Push(item.group)
    end for
    return result
end function

function rxCollectionNames() as Object
    names = []
    for each name in m.saved.collections
        names.Push(name)
    end for
    names.Sort("i")
    return names
end function

function rxOrderedCollection(groups as Object) as Object
    order = rxArray(m.saved.collectionOrder[m.collectionName])
    result = []
    byKey = {}
    for each group in groups
        byKey[group.id] = group
    end for
    for each key in order
        if byKey.DoesExist(key)
            result.Push(byKey[key])
            byKey.Delete(key)
        end if
    end for
    for each group in groups
        if byKey.DoesExist(group.id) then result.Push(group)
    end for
    return result
end function

function rxDescription(meta as Dynamic) as String
    if meta = invalid then return ""
    if rxText(meta.translationLanguage) = m.saved.language
        translated = rxText(meta.translation)
        if translated <> "" then return translated
    end if
    return rxText(meta.description)
end function

function rxLanguages() as Object
    return [["pt","Português (Brasil)"],["en","English"],["es","Español"],["bg","Български"],["bn","বাংলা"],["cs","Čeština"],["da","Dansk"],["de","Deutsch"],["el","Ελληνικά"],["fi","Suomi"],["fil","Filipino"],["fr","Français"],["hi","हिन्दी"],["hu","Magyar"],["id","Bahasa Indonesia"],["it","Italiano"],["ja","日本語"],["ko","한국어"],["ms","Bahasa Melayu"],["nb","Norsk"],["nl","Nederlands"],["pl","Polski"],["ro","Română"],["ru","Русский"],["sv","Svenska"],["th","ไทย"],["tr","Türkçe"],["uk","Українська"],["vi","Tiếng Việt"],["zh","简体中文"]]
end function

function rxValidLanguage(code as String) as Boolean
    for each language in rxLanguages()
        if language[0] = code then return true
    end for
    return false
end function

function rxHasGenre(meta as Object, genre as String) as Boolean
    for each name in rxText(meta.genres).Split(",")
        if LCase(name.Trim()) = LCase(genre) then return true
    end for
    return false
end function

function rxGenreNames() as Object
    seen = {}
    names = []
    for each group in m.groups
        meta = m.saved.metadata[group.id]
        if meta <> invalid
            for each name in rxText(meta.genres).Split(",")
                clean = name.Trim()
                if clean <> "" and not seen.DoesExist(LCase(clean))
                    seen[LCase(clean)] = true
                    names.Push(clean)
                end if
            end for
        end if
    end for
    names.Sort("i")
    return names
end function

function rxCachedArtwork(uri as String) as String
    if not m.saved.artworkCache then return uri
    cache = m.cachedArtwork[uri]
    if cache <> invalid then return cache
    return uri
end function
