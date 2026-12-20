package com.reianix.reianix_local.ui.profile

import android.app.Application
import com.reianix.reianix_local.data.profile.ReiAnixArtPack
import com.reianix.reianix_local.data.profile.ReiAnixWallpaper
import com.reianix.reianix_local.data.profile.ReiAnixWallpaperStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiAnixArtPackTest {
    @Test
    fun catalogHasFifteenUniqueWallpapers() {
        val all = ReiAnixArtPack.wallpapers
        assertEquals(15, all.size)
        assertEquals(15, all.map { it.path }.distinct().size)
        assertEquals(15, all.count { it.path.endsWith(".webp") })
    }

    @Test
    fun allWallpapersAreBundledAndReadableWithoutImport() {
        val context = RuntimeEnvironment.getApplication()
        val expected = ReiAnixArtPack.wallpapers.map { "${it.id}.${it.extension}" }.toSet()
        assertEquals(expected, context.assets.list("personalization/wallpapers")!!.toSet())
        assertTrue(context.assets.list("personalization/banners").isNullOrEmpty())
        for (art in ReiAnixArtPack.wallpapers) {
            val bytes = ReiAnixArtPack.open(context, art).use { it.readBytes() }
            assertTrue(bytes.size > 1000)
            if (art.extension == "png") {
                assertArrayEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a), bytes.copyOfRange(0, 8))
                val dimensions = java.nio.ByteBuffer.wrap(bytes, 16, 8)
                val width = dimensions.int
                val height = dimensions.int
                assertEquals(width * 16, height * 9)
            } else {
                assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
                assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
            }
        }
    }

    @Test
    fun remainingReferenceImageIsFirstInGallery() {
        assertEquals("cidade_chuvosa_violeta", ReiAnixArtPack.wallpapers.first().id)
    }

    @Test
    fun bannersAreNotOffered() {
        assertTrue(com.reianix.reianix_local.data.collector.CollectorRewardItem.entries.none { it.slot == "banner" })
    }

    @Test
    fun removedWallpapersAreNotOffered() {
        val removedIds = setOf("costa_ao_entardecer", "samurai_escarlate", "toquio_violeta", "manga_lunar", "cascatas_misticas", "cidade_cyberpunk", "montanhas_estreladas", "vale_dos_templos", "ceu_de_estrelas", "santuario_esmeralda", "templo_do_sol_poente", "caminho_sakura", "campo_dourado", "ceu_de_aurora", "chuva_magenta")
        assertTrue(ReiAnixArtPack.wallpapers.none { it.id in removedIds })
    }

    @Test
    fun lowResolutionWallpapersAreNotOffered() {
        val removedIds = setOf("samurai_lua_vermelha", "torii_via_lactea", "retrato_manga", "portal_floresta_luminosa", "pagoda_ao_entardecer")
        assertTrue(ReiAnixArtPack.wallpapers.none { it.id in removedIds })
    }

    @Test
    fun referenceImagesCanBeAppliedOffline() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = ReiAnixWallpaperStore.from(context)
        val art = ReiAnixArtPack.wallpapers.first()
        val name = store.importPreset(art)
        val file = requireNotNull(store.file(name))
        try {
            assertArrayEquals(ReiAnixArtPack.open(context, art).use { it.readBytes() }, file.readBytes())
            store.save(ReiAnixWallpaper(imageName = name))
            assertEquals(name, store.state.value.imageName)
        } finally {
            store.save(ReiAnixWallpaper())
            store.discard(name)
        }
    }


}
