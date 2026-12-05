package com.reianix.reianix_local.player.tv

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

/** Bind only to a private Wi-Fi/Ethernet or tethering downstream address, never a mobile/VPN upstream. */
internal data class ReiAnixShareLan(val address:Inet4Address,val prefix:Int,val hotspot:Boolean) {
    fun accepts(peer:InetAddress):Boolean {
        if(peer !is Inet4Address || !peer.isSiteLocalAddress || peer==address) return false
        return sameSubnet(address.address,peer.address,prefix)
    }
    companion object {
        internal fun sameSubnet(a:ByteArray,b:ByteArray,prefix:Int):Boolean {
            if(a.size!=4 || b.size!=4 || prefix !in 8..30) return false
            return (0 until prefix).all { i ->
                val mask=1 shl (7-i%8)
                (a[i/8].toInt() and mask)==(b[i/8].toInt() and mask)
            }
        }
        fun find(cm:ConnectivityManager):ReiAnixShareLan? {
            val upstreamNames=mutableSetOf<String>()
            val upstreamAddresses=mutableSetOf<InetAddress>()
            val station=mutableListOf<ReiAnixShareLan>()
            for(n in cm.allNetworks) {
                val props=cm.getLinkProperties(n) ?: continue
                props.interfaceName?.let(upstreamNames::add)
                upstreamAddresses.addAll(props.linkAddresses.map { it.address })
                val caps=cm.getNetworkCapabilities(n) ?: continue
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                    (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) continue
                for(link in props.linkAddresses) {
                    val ip=link.address as? Inet4Address ?: continue
                    if(ip.isSiteLocalAddress && link.prefixLength in 8..30) station.add(ReiAnixShareLan(ip,link.prefixLength,false))
                }
            }
            // SoftAP downstream interfaces generally have no android.net.Network.
            val wifiName=Regex("(?i)(?:wlan|swlan|ap|softap|wifi|sap)[0-9_]*")
            val hotspot=runCatching {
                Collections.list(NetworkInterface.getNetworkInterfaces()).asSequence()
                    .filter { it.isUp && !it.isLoopback && !it.isVirtual && wifiName.matches(it.name) && it.name !in upstreamNames }
                    .flatMap { it.interfaceAddresses.asSequence() }
                    .mapNotNull { link ->
                        val ip=link.address as? Inet4Address ?: return@mapNotNull null
                        val prefix=link.networkPrefixLength.toInt()
                        if(ip.isSiteLocalAddress && ip !in upstreamAddresses && prefix in 8..30) ReiAnixShareLan(ip,prefix,true) else null
                    }.firstOrNull()
            }.getOrNull()
            return hotspot ?: station.firstOrNull()
        }
    }
}
