package com.reianix.reianix_local.data.reiia

/**
 * Rota interna da caixinha (frente 5/10): builder puro (JVM, sem
 * android.net.Uri) pra ser testavel e pra navegacao so registrar o
 * destino. Kind invalido/sem id => null, e quem chama cai no fallback
 * externo — nunca monta rota interna inventada.
 */
object ReiLinkBoxRoute {
    const val PATTERN =
        "rei_community/{kind}/{itemId}" +
            "?mediaId={mediaId}&title={title}&subtitle={subtitle}" +
            "&mediaTitle={mediaTitle}&cover={cover}&score={score}" +
            "&url={url}"

    fun build(box: ReiLinkBox): String? {
        val safe = ReiIaHistoryWindow.capLinkBoxes(listOf(box)).first()
        if (!ReiIaHistoryWindow.isInternal(safe)) return null
        val itemId = safe.itemId ?: return null
        return "rei_community/${safe.kind.name}/$itemId" +
            "?mediaId=${safe.mediaId ?: 0}" +
            "&title=${encode(safe.title.take(120))}" +
            "&subtitle=${encode(safe.subtitle.orEmpty().take(80))}" +
            "&mediaTitle=${encode(safe.mediaTitle.orEmpty().take(120))}" +
            "&cover=${encode(safe.coverUrl.orEmpty().take(200))}" +
            "&score=${encode(safe.scoreLabel.orEmpty().take(16))}" +
            "&url=${encode(safe.url.take(200))}"
    }

    /** Percent-encode UTF-8 (espaco = %20, nunca '+'). */
    fun encode(value: String): String {
        val out = StringBuilder()
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '-' || ch == '_' || ch == '.' || ch == '~'
            ) {
                out.append(ch)
            } else {
                out.append('%')
                out.append("0123456789ABCDEF"[c shr 4])
                out.append("0123456789ABCDEF"[c and 0xF])
            }
        }
        return out.toString()
    }
}
