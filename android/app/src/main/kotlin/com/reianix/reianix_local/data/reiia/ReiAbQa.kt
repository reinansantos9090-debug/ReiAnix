package com.reianix.reianix_local.data.reiia

import java.security.MessageDigest
import java.text.Normalizer

/**
 * Frente 6 QA (2026-12-25): A/B cerebro normal x mistura
 * (regras+NB x cascata/ensemble com encoder) com as MESMAS
 * perguntas, pelo modo teste automatizado, com registro
 * pareavel. Este arquivo e puro (sem Android): so define a
 * convencao de sessao, o pareamento dos turnos registrados
 * e a regua do veredito. Quem liga/desliga a mistura e a
 * frente do cerebro; quem injeta as perguntas e o harness
 * (deep link assinado do build reiTest); aqui nada muda o
 * comportamento do Rei nem a interface.
 *
 * Convencao de sessao do modo automatizado:
 *   ab-<rodada>-normal   (ex.: ab-20261225a-normal)
 *   ab-<rodada>-mistura  (ex.: ab-20261225a-mistura)
 * Mesma rodada + mesma bateria de perguntas, na mesma
 * ordem, conversa nova em cada sessao. O registro
 * (ReiTestLog) grava teste_session/ab_rodada/ab_modo em
 * cada turno; sem isso o log so tinha o id da conversa e
 * o pareamento A/B era chute. Sessao fora da convencao
 * nao e A/B: parse devolve null e o registro segue como
 * sempre foi (campos null).
 *
 * Regua (falha fechada, divergencia nao e falha por si):
 * bateria identica (hash + ordem), completude dos dois
 * lados, mistura nao pode ter mais crash nem mais
 * resposta generica que o normal, nem menos turnos ok;
 * latencia mediana da mistura <= max(2x normal,
 * normal+2s) quando os dois lados tem duracao (encoder
 * so entra no incerto; folga e p/ 1a carga do modelo).
 * PASS aqui = pronto p/ julgamento humano/A15, nunca
 * "mistura aprovada": qualidade da resposta divergente
 * quem julga e o Reinan no aparelho, com a lista de
 * divergencias deste registro na mao.
 */
object ReiAbQa {

    enum class Modo(val id: String) {
        NORMAL("normal"),
        MISTURA("mistura"),
    }

    data class SessaoAb(val rodada: String, val modo: Modo)

    /** Monta a sessao da rodada; rodada sem espacos e sem
     * sufixo de modo (senao o parse fica ambiguo). */
    fun sessao(rodada: String, modo: Modo): String {
        require(RODADA_REGEX.matches(rodada)) {
            "rodada invalida: use [A-Za-z0-9._-]{1,40}"
        }
        require(
            !rodada.endsWith("-normal") &&
                !rodada.endsWith("-mistura"),
        ) { "rodada nao pode terminar em -normal/-mistura" }
        return "ab-$rodada-${modo.id}"
    }

    /** null = sessao comum do modo teste, nao e A/B. */
    fun parseSessao(session: String?): SessaoAb? {
        val s = session?.trim().orEmpty()
        if (!s.startsWith("ab-")) return null
        val modo = Modo.entries.firstOrNull {
            s.endsWith("-" + it.id)
        } ?: return null
        val rodada = s.removePrefix("ab-")
            .removeSuffix("-" + modo.id)
        if (!RODADA_REGEX.matches(rodada)) return null
        if (rodada.endsWith("-normal") ||
            rodada.endsWith("-mistura")
        ) return null
        return SessaoAb(rodada, modo)
    }

    /** Um turno como fica no registro (ReiTestLog). */
    data class TurnoAb(
        val pergunta: String,
        val resposta: String,
        val status: String,
        val duracaoMs: Long? = null,
        val cards: Int = 0,
        val fonte: String? = null,
    )

    data class PlacarAb(
        val total: Int,
        val ok: Int,
        val crash: Int,
        val genericos: Int,
        val medianaMs: Long?,
        val hashBateria: String,
    )

    data class ComparacaoAb(
        val rodada: String,
        val normal: PlacarAb,
        val mistura: PlacarAb,
        /** Indices (0-based) com resposta/cards/fonte
         * diferentes entre os lados, p/ julgamento. */
        val divergencias: List<Int>,
        /** Vazio = PASS da regua (nao e aprovacao). */
        val falhas: List<String>,
    ) {
        val pass: Boolean get() = falhas.isEmpty()
    }

    private val RODADA_REGEX = Regex("[A-Za-z0-9._-]{1,40}")

    /** Hash da bateria: perguntas aparadas, na ordem. */
    fun hashBateria(perguntas: List<String>): String {
        val texto = perguntas.joinToString("\n") { it.trim() }
        return MessageDigest.getInstance("SHA-256")
            .digest(texto.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun ehCrash(t: TurnoAb): Boolean =
        t.status != "ok" ||
            t.resposta.trimStart().startsWith("Travei") ||
            t.resposta.trim() == "Resposta interrompida."

    /** Generico proibido pelo dono: nao entendi/nesta fase. */
    fun ehGenerico(t: TurnoAb): Boolean {
        val r = semAcento(t.resposta.lowercase())
        return "nao entendi" in r || "nesta fase" in r
    }

    fun placar(turnos: List<TurnoAb>): PlacarAb {
        val duracoes = turnos.mapNotNull { it.duracaoMs }
            .sorted()
        return PlacarAb(
            total = turnos.size,
            ok = turnos.count { it.status == "ok" },
            crash = turnos.count { ehCrash(it) },
            genericos = turnos.count { ehGenerico(it) },
            medianaMs = duracoes.getOrNull(
                duracoes.size / 2,
            ),
            hashBateria = hashBateria(
                turnos.map { it.pergunta },
            ),
        )
    }

    /**
     * Pareia os dois lados da mesma rodada. Pergunta
     * diferente/fora de ordem/faltando = falha nomeando o
     * indice (nunca o texto: pergunta pode ser sensivel e
     * o registro ja redige; aqui so posicao + hash).
     */
    fun comparar(
        rodada: String,
        normal: List<TurnoAb>,
        mistura: List<TurnoAb>,
    ): ComparacaoAb {
        val falhas = mutableListOf<String>()
        if (normal.isEmpty() || mistura.isEmpty()) {
            falhas += "lado vazio: normal=${normal.size} " +
                "mistura=${mistura.size}"
        }
        if (normal.size != mistura.size) {
            falhas += "completude: normal=${normal.size} " +
                "mistura=${mistura.size} turnos"
        }
        val pares = minOf(normal.size, mistura.size)
        for (i in 0 until pares) {
            if (normal[i].pergunta.trim() !=
                mistura[i].pergunta.trim()
            ) {
                falhas += "pergunta divergente no indice $i " +
                    "(bateria nao e a mesma)"
            }
        }
        val pn = placar(normal)
        val pm = placar(mistura)
        if (pn.hashBateria != pm.hashBateria &&
            normal.size == mistura.size
        ) {
            falhas += "hash da bateria difere: " +
                "${pn.hashBateria.take(12)} x " +
                pm.hashBateria.take(12)
        }
        if (pm.crash > pn.crash) {
            falhas += "crash mistura=${pm.crash} > " +
                "normal=${pn.crash}"
        }
        if (pm.genericos > pn.genericos) {
            falhas += "genericos mistura=${pm.genericos} > " +
                "normal=${pn.genericos}"
        }
        if (pm.ok < pn.ok) {
            falhas += "turnos ok mistura=${pm.ok} < " +
                "normal=${pn.ok}"
        }
        val medN = pn.medianaMs
        val medM = pm.medianaMs
        if (medN != null && medM != null &&
            medM > maxOf(medN * 2, medN + 2_000L)
        ) {
            falhas += "latencia mediana mistura=${medM}ms " +
                "acima da folga sobre normal=${medN}ms"
        }
        val divergencias = (0 until pares).filter { i ->
            normal[i].resposta.trim() !=
                mistura[i].resposta.trim() ||
                normal[i].cards != mistura[i].cards ||
                normal[i].fonte != mistura[i].fonte
        }
        return ComparacaoAb(
            rodada = rodada,
            normal = pn,
            mistura = pm,
            divergencias = divergencias,
            falhas = falhas,
        )
    }

    /** Registro legivel da rodada (vai junto do log .md). */
    fun registroMarkdown(c: ComparacaoAb): String =
        buildString {
            append("## A/B rodada ").append(c.rodada)
                .append(" — normal x mistura\n\n")
            append("| lado | turnos | ok | crash | ")
                .append("genericos | mediana ms |\n")
            append("|---|---:|---:|---:|---:|---:|\n")
            for ((nome, p) in listOf(
                "normal" to c.normal,
                "mistura" to c.mistura,
            )) {
                append("| ").append(nome)
                    .append(" | ").append(p.total)
                    .append(" | ").append(p.ok)
                    .append(" | ").append(p.crash)
                    .append(" | ").append(p.genericos)
                    .append(" | ")
                    .append(p.medianaMs?.toString() ?: "-")
                    .append(" |\n")
            }
            append("\n- hash bateria normal: `")
                .append(c.normal.hashBateria.take(16))
                .append("`\n- hash bateria mistura: `")
                .append(c.mistura.hashBateria.take(16))
                .append("`\n- divergencias (indices): ")
                .append(
                    if (c.divergencias.isEmpty()) "nenhuma"
                    else c.divergencias.joinToString(", "),
                )
                .append("\n- regua: ")
                .append(
                    if (c.pass) {
                        "PASS (pronto p/ julgamento no " +
                            "aparelho, nao aprovado)"
                    } else {
                        "FAIL: " + c.falhas.joinToString(" | ")
                    },
                )
                .append("\n")
        }

    private fun semAcento(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
}
