package com.reianix.reianix_local.reiteste

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.data.reiia.ReiTesteBus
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
 * fecha em silencio, sem abrir o Rei e sem logar pergunta/assinatura.
 */
class ReiTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        val accepted = uri != null && verifyAndEnqueue(uri)
        if (accepted) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }

    private fun verifyAndEnqueue(uri: Uri): Boolean {
        val now = System.currentTimeMillis() / 1000L
        if (now >= BuildConfig.REI_TEST_UNTIL_EPOCH_S) return false
        if (uri.scheme != "reianix" || uri.host != "rei-teste" || uri.path != "/ask") return false
        if (uri.fragment != null) return false
        val names = uri.queryParameterNames
        if (names != setOf("v", "kid", "exp", "nonce", "session", "q", "sig")) return false
        for (name in names) {
            if (uri.getQueryParameters(name).size != 1) return false
        }
        if (uri.getQueryParameter("v") != "1") return false
        val kid = uri.getQueryParameter("kid") ?: return false
        val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: return false
        val nonce = uri.getQueryParameter("nonce") ?: return false
        val session = uri.getQueryParameter("session") ?: return false
        val q = uri.getQueryParameter("q")?.trim() ?: return false
        val sig = uri.getQueryParameter("sig") ?: return false
        if (exp < now - 60 || exp > now + 600) return false
        if (q.isEmpty() || q.length > 500 || q.any { it.isISOControl() && it != '\n' && it != '\t' }) return false
        if (!SESSION_REGEX.matches(session) || !NONCE_REGEX.matches(nonce)) return false
        val keyB64 = PUBLIC_KEYS[kid] ?: return false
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
        if (!ok) return false
        if (!consumeNonce(nonce, exp)) return false
        return ReiTesteBus.enqueue(session, q, nonce)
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
        private val SESSION_REGEX = Regex("[A-Za-z0-9._-]{1,64}")
        private val NONCE_REGEX = Regex("[A-Za-z0-9._-]{8,64}")
        private val PUBLIC_KEYS = mapOf(
            "2026-12-a" to
                "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAELivXZ51BIfm2CpAQzFUil5I7tEB24H3dX+RS2NVgYEjDJf9MP2XXlUBUPp28Ps63103tKaN7ueRtVRfQ3BiZEw==",
        )
    }
}
