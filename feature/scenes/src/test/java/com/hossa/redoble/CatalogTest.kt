package com.hossa.redoble

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Catálogo de escenas: solo vale con la firma correcta, y lo que trae se valida antes de usarse. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogTest {
    private val builtin = VideoScenes.ALL.map { it.id }.toSet()
    private val known = VideoStore.knownNames()

    @After fun clean() { Catalog.keyOverride = null }

    private fun keys() = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private fun sign(k: java.security.PrivateKey, b: ByteArray) =
        java.security.Signature.getInstance("SHA256withRSA").run { initSign(k); update(b); sign() }

    @Test fun onlyTheRightSignatureIsAccepted() {
        val good = keys(); val other = keys()
        Catalog.keyOverride = good.public
        val json = """{"format":1,"scenes":[]}""".toByteArray()
        assertTrue(Catalog.verify(json, sign(good.private, json)))
        assertFalse("Otra clave", Catalog.verify(json, sign(other.private, json)))
        assertFalse("Texto cambiado", Catalog.verify("""{"format":1,"scenes":[1]}""".toByteArray(), sign(good.private, json)))
        assertFalse("Firma vacía", Catalog.verify(json, ByteArray(0)))
    }

    @Test fun theAppKeyRejectsAnyOtherKey() {
        // Con la clave real de la app, una firma hecha con cualquier otra clave no pasa
        val json = """{"format":1,"scenes":[]}""".toByteArray()
        assertFalse(Catalog.verify(json, sign(keys().private, json)))
    }

    @Test fun badEntriesAreDropped() {
        val text = """{"format":1,"minVersionCode":1,
          "videos":[{"name":"vid_nuevo","sha256":"${"a".repeat(64)}","mb":2,"pin":"${"b".repeat(40)}"},
                    {"name":"../x","sha256":"${"a".repeat(64)}","mb":2,"pin":"${"b".repeat(40)}"},
                    {"name":"vid_gigante","sha256":"${"a".repeat(64)}","mb":900,"pin":"${"b".repeat(40)}"}],
          "scenes":[
            {"id":"ok_uno","name":{"es":"Uno","en":"One"},"category":"cristal","base":"vid_nuevo","over":"vid_anillos"},
            {"id":"r_fogata","name":{"es":"Choca"},"category":"fuego","base":"vid_real_fogata"},
            {"id":"Mal Id","name":{"es":"X"},"category":"cristal","base":"vid_gotas"},
            {"id":"sin_video","name":{"es":"X"},"category":"cristal","base":"vid_inexistente"},
            {"id":"sin_cat","name":{"es":"X"},"category":"rara","base":"vid_gotas"},
            {"id":"sin_nombre","category":"cristal","base":"vid_gotas"},
            {"id":"miniatura_mala","name":{"es":"M"},"category":"cristal","base":"vid_gotas","thumb":{"file":"../../x","sha256":"zz","pin":"1"}}
          ]}"""
        val p = Catalog.parse(text, "en", 999, builtin, known)!!
        assertEquals(listOf("ok_uno", "miniatura_mala"), p.scenes.map { it.id })
        assertEquals("One", p.scenes[0].name)
        assertEquals("cristal", p.scenes[0].cat)
        assertEquals(setOf("vid_nuevo"), p.videos.keys)
        assertNull("Miniatura con nombre inválido se ignora", p.scenes[1].thumbFile)
    }

    @Test fun olderAppsIgnoreNewerCatalogs() {
        assertNull(Catalog.parse("""{"format":1,"minVersionCode":500,"scenes":[]}""", "es", 184, builtin, known))
        assertNull(Catalog.parse("""{"format":2,"scenes":[]}""", "es", 999, builtin, known))
        assertNull(Catalog.parse("no es json", "es", 999, builtin, known))
    }

    @Test fun repoCatalogIsValid() {
        val text = File("../../catalog/scenes.json").readText()
        val p = Catalog.parse(text, "es", 10_000, builtin, known)!!
        assertEquals("Todas las escenas del catálogo pasan la validación", Regex("\"id\"").findAll(text).count(), p.scenes.size)
        assertTrue(p.scenes.all { it.thumbFile != null })
    }

    @Test fun remoteScenesJoinTheList() {
        val p = Catalog.parse("""{"format":1,"scenes":[{"id":"nueva","name":{"es":"Nueva"},"category":"lugares","base":"vid_gotas"}]}""", "es", 10_000, builtin, known)!!
        VideoScenes.remote = p.scenes
        try {
            val first = p.scenes.first()
            assertEquals(first.id, VideoScenes.find(first.id).id)
            assertTrue(VideoScenes.all().size == VideoScenes.ALL.size + p.scenes.size)
            assertEquals(first.cat, VideoScenes.category(first.id))
        } finally { VideoScenes.remote = emptyList() }
    }
}
