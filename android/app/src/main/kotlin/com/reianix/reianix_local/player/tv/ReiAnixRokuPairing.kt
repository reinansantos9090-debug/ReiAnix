package com.reianix.reianix_local.player.tv

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** One remembered TV; new session tokens require mutually authenticated fresh nonces. */
internal class ReiAnixRokuPairing(context:Context) {
    private val prefs=context.getSharedPreferences("roku_share",Context.MODE_PRIVATE)
    private val random=SecureRandom()
    data class Pairing(val id:String,val key:String,val name:String)
    private data class Challenge(val address:String,val client:String,val server:String,val origin:String,val until:Long)
    private val challenges=LinkedHashMap<String,Challenge>()
    private val noncePattern=Regex("[a-f0-9]{32}")
    private fun randomHex(n:Int)=ByteArray(n).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    @Synchronized fun saved():Pairing?=runCatching {
        val j=JSONObject(prefs.getString("pairing",null) ?: return null)
        Pairing(j.getString("id"),j.getString("key"),j.getString("name")).takeIf { noncePattern.matches(it.id) && Regex("[a-f0-9]{64}").matches(it.key) }
    }.getOrNull()
    @Synchronized fun create(name:String):Pairing {
        val p=Pairing(randomHex(16),randomHex(32),name.take(80))
        challenges.clear()
        check(prefs.edit().putString("pairing",JSONObject().put("id",p.id).put("key",p.key).put("name",p.name).toString()).commit())
        return p
    }
    @Synchronized fun revoke() { challenges.clear(); prefs.edit().remove("pairing").commit() }
    @Synchronized fun hello(address:String,id:String,client:String,origin:String):JSONObject? {
        val p=saved()?.takeIf { it.id==id } ?: return null
        if(!noncePattern.matches(client)) return null
        val now=System.currentTimeMillis()
        challenges.entries.removeAll { it.value.until<now }
        if(challenges.size>=16) challenges.remove(challenges.keys.first())
        val c=Challenge(address,client,randomHex(16),origin,now+15000)
        challenges[c.server]=c
        val message="$id|$client|${c.server}|$origin"
        return JSONObject().put("ok",true).put("pairId",id).put("serverNonce",c.server).put("proof",mac(p.key,"phone|$message"))
    }
    @Synchronized fun confirm(address:String,id:String,client:String,server:String,origin:String,proof:String):String? {
        val p=saved()?.takeIf { it.id==id } ?: return null
        val c=challenges[server] ?: return null
        if(c.address!=address || c.client!=client || c.origin!=origin || c.until<System.currentTimeMillis()) return null
        val message="$id|$client|$server|$origin"
        if(!MessageDigest.isEqual(mac(p.key,"tv|$message").toByteArray(),proof.toByteArray())) return null
        challenges.remove(server)
        return mac(p.key,"session|$message").take(32)
    }
    @Synchronized fun confirmation(token:String)=saved()?.let { mac(it.key,"confirmed|$token") }
    companion object {
        internal fun mac(key:String,message:String):String {
            val h=Mac.getInstance("HmacSHA256")
            h.init(SecretKeySpec(key.toByteArray(Charsets.US_ASCII),"HmacSHA256"))
            return h.doFinal(message.toByteArray(Charsets.US_ASCII)).joinToString("") { "%02x".format(it.toInt() and 255) }
        }
    }
}
