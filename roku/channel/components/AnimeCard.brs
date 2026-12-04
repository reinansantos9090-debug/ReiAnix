sub init()
    m.image = m.top.FindNode("image")
    m.title = m.top.FindNode("title")
    m.selection = m.top.FindNode("selection")
    m.well = m.top.FindNode("well")
end sub

sub bindCard()
    item = m.top.itemContent
    if item = invalid
        m.image.uri = ""
        m.title.text = ""
        return
    end if
    m.image.uri = item.HDPosterUrl
    m.title.text = item.title
end sub

sub focusCard()
    percent = m.top.focusPercent
    m.selection.opacity = percent
    m.top.scaleRotateCenter = [110, 160]
    m.top.scale = [1.0 + 0.045 * percent, 1.0 + 0.045 * percent]
end sub
