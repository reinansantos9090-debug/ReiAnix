package com.reianix.reianix_local.player.tv
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
class ReiAnixShareLanTest {
    private fun bytes(ip:String)=InetAddress.getByName(ip).address
    @Test fun subnet() {
        assertTrue(ReiAnixShareLan.sameSubnet(bytes("192.168.43.1"),bytes("192.168.43.12"),24))
        assertFalse(ReiAnixShareLan.sameSubnet(bytes("192.168.43.1"),bytes("192.168.44.12"),24))
        assertTrue(ReiAnixShareLan.sameSubnet(bytes("192.168.177.1"),bytes("192.168.177.5"),28))
        assertFalse(ReiAnixShareLan.sameSubnet(bytes("192.168.177.1"),bytes("192.168.177.32"),28))
        assertFalse(ReiAnixShareLan.sameSubnet(bytes("192.168.43.1"),bytes("192.168.44.12"),0))
    }
}
