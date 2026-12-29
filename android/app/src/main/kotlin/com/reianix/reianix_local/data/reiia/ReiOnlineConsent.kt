package com.reianix.reianix_local.data.reiia

import android.content.Context

/**
 * Consentimento de primeiro uso + interruptor do
 * Rei online (auditoria Ram, opcao 3 do Rei,
 * 2026-12-29). Sem consentimento ou desligado,
 * nada sai para provedor/modelo: a tela nem chama
 * a corrida e o Brain trata como offline, com a
 * rota local/privada seguindo no aparelho.
 * Recusar nao filtra a pergunta nem trava modelo:
 * so nao envia.
 */
object ReiOnlineConsent {
    private fun prefs(context: Context) =
        context.applicationContext
            .getSharedPreferences(
                "reianix_rei_online_v1",
                Context.MODE_PRIVATE,
            )

    /** Ja decidiu no primeiro uso? */
    fun decidido(context: Context): Boolean =
        prefs(context).getBoolean("decidido", false)

    /** Consentiu com o envio aos provedores? */
    fun consentido(context: Context): Boolean =
        prefs(context).getBoolean("consentido", false)

    /** Interruptor das configuracoes (padrao ligado
     * apos consentir; recusar desliga). */
    fun ligado(context: Context): Boolean =
        prefs(context).getBoolean("ligado", true)

    /** Pode enviar a provedores/modelos agora? */
    fun podeEnviar(context: Context): Boolean =
        decidido(context) && consentido(context) &&
            ligado(context)

    /** Aceitar no primeiro uso ou religar. */
    fun aceitar(context: Context): Boolean =
        prefs(context).edit()
            .putBoolean("decidido", true)
            .putBoolean("consentido", true)
            .putBoolean("ligado", true)
            .commit()

    /** Recusar no primeiro uso: nao envia. */
    fun recusar(context: Context): Boolean =
        prefs(context).edit()
            .putBoolean("decidido", true)
            .putBoolean("consentido", false)
            .putBoolean("ligado", false)
            .commit()

    /** Interruptor: desligar barra o envio na hora;
     * religar exige consentimento previo (a tela
     * pede de novo se nao houver). */
    fun definirLigado(
        context: Context,
        valor: Boolean,
    ): Boolean =
        prefs(context).edit()
            .putBoolean("ligado", valor)
            .commit()
}
