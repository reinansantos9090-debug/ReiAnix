' Roku Video owns playback, decoding, native seek UI and supported track selection.
sub rxPlay(episode as Object, restart as Boolean)
    rxPlayInternal(episode, restart, -1)
end sub

sub rxPlayAt(episode as Object, position as Integer)
    rxPlayInternal(episode, true, position)
end sub

sub rxPlayInternal(episode as Object, restart as Boolean, forcedPosition as Integer)
    m.playing = episode
    m.playPage = m.page
    m.lastPosition = -1
    content = CreateObject("roSGNode", "ContentNode")
    content.title = episode.episode
    content.url = episode.url
    content.streamFormat = episode.format
    if forcedPosition >= 0
        content.playStart = forcedPosition
    else if not restart and m.saved.resume
        position = rxNumber(m.saved.progress[episode.id])
        if position > 0 then content.playStart = position
    end if
    subtitle = rxText(episode.subtitle)
    if subtitle <> ""
        content.subtitleTracks = [{Language: "por", Description: "SRT", TrackName: subtitle}]
    end if
    m.video.content = content
    m.browser.visible = false
    m.video.visible = true
    m.video.SetFocus(true)
    m.video.control = "play"
end sub

sub onPosition()
    if m.playing = invalid then return
    position = Int(m.video.position)
    if position < 5 or position = m.lastPosition then return
    m.lastPosition = position
    id = m.playing.id
    m.saved.progress[id] = position
    m.saved.history[id] = "started"
    m.saved.recent[id] = rxNow()
    rxQueuePhone(m.playing, "progress", false, position, rxNumber(m.video.duration))
    saveState()
end sub

function rxFollowing(episode as Object) as Dynamic
    group = m.byId[episode.groupId]
    if group = invalid then return invalid
    for i = 0 to group.episodes.Count() - 2
        if group.episodes[i].id = episode.id then return group.episodes[i + 1]
    end for
    return invalid
end function

sub onVideoState()
    if m.playing = invalid then return
    if m.video.state = "finished"
        episode = m.playing
        m.saved.history[episode.id] = "completed"
        m.saved.recent[episode.id] = rxNow()
        m.saved.progress.Delete(episode.id)
        rxQueuePhone(episode, "watched", true, 0, 0)
        saveState()
        nextEpisode = rxFollowing(episode)
        if m.saved.autoplay and nextEpisode <> invalid
            rxRefreshSummaries()
            oldPage = m.playPage
            rxPlay(nextEpisode, false)
            m.playPage = oldPage
        else
            rxCloseVideo(false)
        end if
    else if m.video.state = "error"
        rxCloseVideo(false)
        m.status.text = "Arquivo indisponível ou codec incompatível com esta Roku."
    else if m.video.state = "paused"
        onPosition()
    end if
end sub

sub rxCloseVideo(rememberPosition as Boolean)
    if rememberPosition then onPosition()
    m.playing = invalid
    m.video.control = "stop"
    m.video.visible = false
    m.browser.visible = true
    rxRefreshSummaries()
    rxShow(m.playPage)
    rxFocusContent()
end sub
