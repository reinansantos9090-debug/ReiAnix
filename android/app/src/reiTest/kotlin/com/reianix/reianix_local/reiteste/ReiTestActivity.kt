package com.reianix.reianix_local.reiteste

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.data.reiia.ReiTesteBus
import com.reianix.reianix_local.data.reiia.ReiTesteReturn
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Porta do modo teste automatizado — SO no build type reiTest, fora da loja.
 * Link: reianix://rei-teste/ask?v=1&kid=2026-12-a&exp=<epoch>&nonce=<b64url>
 *       &session=<sessao>&q=<pergunta>&sig=<b64url DER ECDSA P-256>
 * Payload assinado: "rei-teste-v1\n<kid>\n<exp>\n<nonce>\n<session>\n<sha256hex(q)>"
 * A chave privada fica fora do aparelho/repo; aqui so a publica. Validade
 * <=10 min, nonce de uso unico, data de morte do build. Qualquer falha:
 * nao abre o Rei, nao loga pergunta/assinatura, mas RETORNA
 * notificacao status=rejeitado com o motivo (nunca silencio,
 * seq53). Aceito: carimba a entrada, poda expirados e liga o
 * watchdog que destrava a fila sem tela do Rei aberta.
 */
class ReiTestActivity : Activity() {
    private var pendingUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Canal de retorno: registrado a cada link (processo pode
        // ter renascido). So este build tem o notificador.
        ReiTesteReturn.handler = ReiTesteNotifier::notify
        ReiTesteNotifier.ensureChannel(this)
        val uri = intent?.data
        if (uri == null) {
            registrarRejeicao("sem-uri")
            ReiTesteNotifier.notifyRejection(
                this, "-", "sem-uri",
                fila = ReiTesteBus.queue.value.size,
            )
            finish()
            return
        }
        // POST_NOTIFICATIONS (Android 13+): sem ela a resposta e
        // descartada em silencio e a Rem nao ve nada. Pedir 1x,
        // segurando o link ate o Reinan responder; negar nao
        // bloqueia a pergunta, so o retorno ate liberar nas
        // configuracoes.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            !ReiTesteNotifier.allowed(this)
        ) {
            pendingUri = uri
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_NOTIFICATIONS,
            )
            return
        }
        dispatch(uri)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults,
        )
        val uri = pendingUri
        pendingUri = null
        if (uri != null) dispatch(uri) else finish()
    }

    private fun dispatch(uri: Uri) {
        val motivo = verifyAndEnqueue(uri)
        if (motivo != null) {
            registrarRejeicao(motivo)
            val sessao = uri.getQueryParameter("session")
                ?.takeIf { SESSION_REGEX.matches(it) } ?: "-"
            ReiTesteNotifier.notifyRejection(
                this, sessao, motivo,
                fila = ReiTesteBus.queue.value.size,
            )
        }
        if (motivo == null) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        // Watchdog sempre que ha fila: destrava cabeca travada,
        // poda expirado e cobra retorno de turno consumido.
        if (ReiTesteBus.queue.value.isNotEmpty()) {
            ReiTesteWatchdog.start(this)
        }
        finish()
    }

    /** null = aceito e enfileirado; senao, codigo do motivo (sem dados do link). */
    private fun verifyAndEnqueue(uri: Uri): String? {
        val now = System.currentTimeMillis() / 1000L
        if (now >= BuildConfig.REI_TEST_UNTIL_EPOCH_S) return "build-vencido"
        if (uri.scheme != "reianix" || uri.host != "rei-teste" || uri.path != "/ask") return "uri"
        if (uri.fragment != null) return "fragmento"
        val names = uri.queryParameterNames
        if (names != setOf("v", "kid", "exp", "nonce", "session", "q", "sig")) return "params"
        for (name in names) {
            if (uri.getQueryParameters(name).size != 1) return "param-repetido"
        }
        if (uri.getQueryParameter("v") != "1") return "versao"
        val kid = uri.getQueryParameter("kid") ?: return "kid"
        val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: return "exp"
        val nonce = uri.getQueryParameter("nonce") ?: return "nonce"
        val session = uri.getQueryParameter("session") ?: return "session"
        val q = uri.getQueryParameter("q")?.trim() ?: return "q"
        val sig = uri.getQueryParameter("sig") ?: return "sig"
        if (exp < now - 60 || exp > now + 600) return "exp-fora-da-janela"
        if (q.isEmpty() || q.length > 500 || q.any { it.isISOControl() && it != '\n' && it != '\t' }) return "q-invalida"
        if (!SESSION_REGEX.matches(session) || !NONCE_REGEX.matches(nonce)) return "formato"
        val keyB64 = PUBLIC_KEYS[kid] ?: return "kid-desconhecido"
        val payload = "rei-teste-v1\n$kid\n$exp\n$nonce\n$session\n${sha256Hex(q)}"
        val ok = runCatching {
            val key = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(Base64.decode(keyB64, Base64.DEFAULT)))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(payload.toByteArray(StandardCharsets.UTF_8))
                verify(Base64.decode(sig, Base64.URL_SAFE or Base64.NO_WRAP))
            }
        }.getOrDefault(false)
        if (!ok) return "assinatura"
        // Expirado sai antes de contar fila cheia: leva velha
        // nao rejeita link fresco (99 links, 67 rejeitados).
        ReiTesteWatchdog.pruneExpired(this)
        // Fila cheia nao queima o nonce: o harness reenvia o mesmo
        // link depois que a fila drenar, sem precisar re-assinar.
        if (ReiTesteBus.queue.value.size >= ReiTesteBus.MAX_QUEUE) return "fila-cheia"
        if (!consumeNonce(nonce, exp)) return "nonce-repetido"
        if (!ReiTesteBus.enqueue(session, q, nonce)) return "fila-cheia"
        ReiTesteBus.queue.value.lastOrNull { it.nonce == nonce }
            ?.let { ReiTesteWatchdog.registrarEntrada(this, it.id) }
        return null
    }

    /**
     * Diagnostico sem vazar nada do link: so ts + codigo do motivo,
     * em Android/data/<pkg>/files/rei-teste/rejeicoes.txt (mesma
     * pasta do log de turnos). Sem pergunta, assinatura, nonce ou
     * sessao. Falha aqui nunca derruba o app.
     */
    private fun registrarRejeicao(motivo: String) {
        runCatching {
            val base = getExternalFilesDir(null) ?: filesDir
            val pasta = File(base, "rei-teste").apply { mkdirs() }
            File(pasta, "rejeicoes.txt").appendText(
                "${System.currentTimeMillis() / 1000L} $motivo\n",
                StandardCharsets.UTF_8,
            )
        }
    }

    private fun consumeNonce(nonce: String, exp: Long): Boolean {
        val prefs = getSharedPreferences("rei_teste_nonces", MODE_PRIVATE)
        val hash = sha256Hex(nonce)
        val now = System.currentTimeMillis() / 1000L
        val editor = prefs.edit()
        for ((key, value) in prefs.all) {
            val seenExp = (value as? Long) ?: 0L
            if (seenExp < now - 120) editor.remove(key)
        }
        if (prefs.contains(hash)) {
            editor.apply()
            return false
        }
        editor.putLong(hash, exp).apply()
        return true
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val REQ_NOTIFICATIONS = 20261225
        private val SESSION_REGEX = Regex("[A-Za-z0-9._-]{1,64}")
        private val NONCE_REGEX = Regex("[A-Za-z0-9._-]{8,64}")
        // Multi-kid: cada assinante tem o proprio par ECDSA P-256;
        // aqui entra SO a chave publica (SPKI base64). A privada nunca
        // sai do dono: 2026-12-a = Rem, ram-2026-12-a = Ram (celular
        // da Palominha). Kid desconhecido = rejeitado ("kid-desconhecido").
        private val PUBLIC_KEYS = mapOf(
            "2026-12-a" to
                "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAELivXZ51BIfm2CpAQzFUil5I7tEB24H3dX+RS2NVgYEjDJf9MP2XXlUBUPp28Ps63103tKaN7ueRtVRfQ3BiZEw==",
            "ram-2026-12-a" to
                "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEhX9coU0HQ4lUPeFzrTyekURwNjfKVpP/oWroXWEDQZE2ps5PUFT18JhZ2w6Z1/sef068vEAa3s6FpNl3avleAw==",
        )
    }
}
