package com.mechboard.pack

import com.mechboard.layout.BuiltinLayouts
import com.mechboard.layout.KeyAction
import com.mechboard.layout.Layer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackParserTest {

    private fun packJson(
        id: String = "p1",
        name: String = "Test Pack",
        layers: String = """"letters": {"rows": [
            {"splitIndex": 1, "keys": [
                {"id": "a", "label": "A", "code": "a", "weight": 99, "category": "weird", "altCodes": ["á", "à"]},
                {"id": "b", "label": "B", "code": "b"}
            ]}
        ]}""",
        layoutExtra: String = """"rowGapDp": 999, "keyGapDp": -5, "splitGapDp": 999"""
    ): String = """
        {
          "id": "$id",
          "name": "$name",
          "version": 2,
          "layout": {
            $layoutExtra,
            "layers": { $layers }
          }
        }
    """.trimIndent()

    private fun ok(result: PackResult): PackInfo {
        assertTrue("expected Ok but got $result", result is PackResult.Ok)
        return (result as PackResult.Ok).pack
    }

    private fun error(result: PackResult): String {
        assertTrue("expected Error but got $result", result is PackResult.Error)
        return (result as PackResult.Error).message
    }

    @Test
    fun validPackIsParsedAndValuesAreClamped() {
        val pack = ok(PackParser.parseText(packJson()))
        assertEquals("p1", pack.id)
        assertEquals("Test Pack", pack.name)
        assertEquals(2, pack.version)
        assertEquals("pack_p1", pack.layout.id)
        assertEquals(24f, pack.layout.rowGapDp)
        assertEquals(0f, pack.layout.keyGapDp)
        assertEquals(160f, pack.layout.splitGapDp)

        val letters = pack.layout.layer(Layer.LETTERS)
        assertEquals(1, letters.rows.size)
        val row = letters.rows[0]
        assertEquals(1, row.splitIndex)
        val a = row.keys[0]
        assertEquals(6f, a.weight)
        assertEquals("alpha", a.category)
        assertEquals(listOf("á", "à"), a.altCodes)
        assertEquals(KeyAction.CHARACTER, a.action)

        // Layers that the pack does not define keep the built-in layout.
        assertEquals(BuiltinLayouts.defaultConfig.layer(Layer.NUMBERS), pack.layout.layer(Layer.NUMBERS))
        assertEquals(BuiltinLayouts.defaultConfig.layer(Layer.SYMBOLS1), pack.layout.layer(Layer.SYMBOLS1))
        assertNull(pack.theme)
        assertTrue(pack.sounds.isEmpty())
    }

    @Test
    fun invalidSplitIndexFallsBackToNull() {
        val json = packJson(
            layers = """"letters": {"rows": [
                {"splitIndex": 0, "keys": [{"id": "a", "label": "A", "code": "a"}]},
                {"splitIndex": 9, "keys": [{"id": "b", "label": "B", "code": "b"}]}
            ]}"""
        )
        val pack = ok(PackParser.parseText(json))
        val rows = pack.layout.layer(Layer.LETTERS).rows
        assertNull(rows[0].splitIndex)
        assertNull(rows[1].splitIndex)
    }

    @Test
    fun brokenJsonAndBadMetadataAreRejected() {
        assertTrue(error(PackParser.parseText("{not json")).contains("not valid JSON"))
        assertTrue(error(PackParser.parseText("[]")).contains("JSON object"))
        assertTrue(error(PackParser.parseText(packJson(id = "Bad Id!"))).contains("Pack id"))
        assertTrue(error(PackParser.parseText(packJson(name = ""))).contains("Pack name"))
        assertTrue(error(PackParser.parseText(packJson(layers = """"numbers": {"rows": [{"keys": [{"id": "a", "label": "A", "code": "a"}]}]}"""))).contains("letters"))
        assertTrue(error(PackParser.parseText(packJson(layers = """"letters": {"rows": []}"""))).contains("rows"))
    }

    @Test
    fun badLayoutEntriesAreRejected() {
        fun withKey(keyJson: String): PackResult = PackParser.parseText(
            packJson(layers = """"letters": {"rows": [{"keys": [$keyJson]}]}""")
        )
        assertTrue(error(withKey("""{"id": "a", "label": "A", "code": "a", "action": "explode"}""")).contains("action"))
        assertTrue(error(withKey("""{"id": "a", "label": "A", "code": "a", "action": "character", "code": ""}""")).contains("code"))
        assertTrue(error(withKey("""{"id": "a", "label": ""}""")).contains("label"))
        assertTrue(error(withKey("""{"id": "bad id!", "label": "A", "code": "a"}""")).contains("unsupported"))
        assertTrue(error(withKey("""{"id": "a", "label": "A", "code": "a", "altCodes": ["12345"]}""")).contains("alternate"))
        val dup = PackParser.parseText(
            packJson(
                layers = """"letters": {"rows": [{"keys": [
                    {"id": "a", "label": "A", "code": "a"},
                    {"id": "a", "label": "A", "code": "a"}
                ]}]}"""
            )
        )
        assertTrue(error(dup).contains("Duplicate"))
        val tooManyKeys = (1..17).joinToString(",") { """{"id": "k$it", "label": "K", "code": "k"}""" }
        assertTrue(error(withKey(tooManyKeys)).contains("16"))
        // Space keys always commit a plain space.
        val spacePack = ok(
            withPlainKey("""{"id": "space", "label": "SPACE", "action": "space", "code": "x", "category": "space"}""")
        )
        val spaceKey = spacePack.layout.layer(Layer.LETTERS).rows[0].keys[0]
        assertEquals(KeyAction.SPACE, spaceKey.action)
        assertEquals(" ", spaceKey.code)
    }

    private fun withPlainKey(keyJson: String): PackResult = PackParser.parseText(
        packJson(layers = """"letters": {"rows": [{"keys": [$keyJson]}]}""")
    )

    @Test
    fun themeIsParsedClampedAndBadValuesAreIgnored() {
        val themeJson = """
            {
              "name": "Neon",
              "chassisBg": "#102030",
              "chassisBorder": "#80FFAA00",
              "pressTravelDp": 999,
              "keyCornerRadiusDp": -4,
              "categories": {
                "alpha": {"face": "#FFFFFF", "skirt": "#000000", "text": "#111111"},
                "space": {"face": "oops", "skirt": "#000000", "text": "#111111"}
              },
              "shiftOneShot": {"face": "#112233", "skirt": "#445566", "text": "#778899"}
            }
        """.trimIndent()
        val pack = ok(PackParser.parseText(packJson(), themeText = themeJson))
        val theme = pack.theme
        assertNotNull(theme)
        theme!!
        assertEquals("pack_p1", theme.id)
        assertEquals("Neon", theme.name)
        assertEquals(0xFF102030.toInt(), theme.chassisBg)
        assertEquals(0x80FFAA00.toInt(), theme.chassisBorder)
        assertEquals(10f, theme.pressTravelDp)
        assertEquals(0f, theme.keyCornerRadiusDp)
        assertEquals(0xFFFFFFFF.toInt(), theme.colorsFor("a", "alpha").face)
        // Bad space colors keep the built-in space colors.
        assertEquals(0xFF363532.toInt(), theme.colorsFor("space", "space").face)
        assertEquals(0xFF112233.toInt(), theme.shiftOneShot.face)

        assertNull(PackParser.parseTheme("not json", "p1"))
        assertNull(PackParser.parseTheme("[]", "p1"))
        // Border style is parsed and unknown values fall back to solid.
        val bordered = PackParser.parseThemeWithId("""{"name":"Hud","borderStyle":"hud"}""", "custom_hud")
        assertNotNull(bordered)
        assertEquals("custom_hud", bordered!!.id)
        assertEquals("Hud", bordered.name)
        assertEquals(com.mechboard.render.ThemePalette.BORDER_HUD, bordered.borderStyle)
        val weird = PackParser.parseThemeWithId("""{"borderStyle":"glitter"}""", "custom_x")!!
        assertEquals(com.mechboard.render.ThemePalette.BORDER_SOLID, weird.borderStyle)
        assertNull(PackParser.parseThemeWithId("not json", "custom_x"))
        // A broken theme.json is ignored; the layout still loads.
        val brokenThemePack = ok(PackParser.parseText(packJson(), themeText = "{broken"))
        assertNull(brokenThemePack.theme)
    }

    @Test
    fun colorParserAcceptsRgbAndArgbOnly() {
        assertEquals(0xFFAABBCC.toInt(), PackParser.parseColor("#AABBCC"))
        assertEquals(0x7FAABBCC, PackParser.parseColor("#7FAABBCC"))
        assertNull(PackParser.parseColor("#ABC"))
        assertNull(PackParser.parseColor("AABBCC"))
        assertNull(PackParser.parseColor("#GGGGGG"))
        assertNull(PackParser.parseColor(123))
    }

    @Test
    fun soundMappingsMustStayInsideThePack() {
        val soundsJson = """
            {
              "alpha": "sounds/alpha.wav",
              "modifier": "sounds/missing.wav",
              "accent": "sounds/../evil.wav",
              "space": "sounds/space.ogg",
              "unknown": "sounds/alpha.wav"
            }
        """.trimIndent()
        val pack = ok(
            PackParser.parseText(
                packJson(),
                soundsText = soundsJson,
                availableFiles = setOf("pack.json", "sounds/alpha.wav", "sounds/space.ogg", "sounds/../evil.wav")
            )
        )
        assertEquals(
            mapOf("alpha" to "sounds/alpha.wav", "space" to "sounds/space.ogg"),
            pack.sounds
        )
        // Bad sounds.json is ignored.
        val broken = ok(PackParser.parseText(packJson(), soundsText = "{oops", availableFiles = emptySet()))
        assertTrue(broken.sounds.isEmpty())
        assertTrue(PackParser.isSafeSoundPath("sounds/thock_deep.wav"))
        assertFalse(PackParser.isSafeSoundPath("sounds/../../x.wav"))
        assertFalse(PackParser.isSafeSoundPath("fonts/x.ttf"))
    }

    @Test
    fun parseFromFileMapRequiresPackJsonAndSizeLimit() {
        val files = mapOf("pack.json" to packJson().toByteArray())
        assertEquals("p1", ok(PackParser.parse(files)).id)
        assertTrue(error(PackParser.parse(emptyMap())).contains("pack.json"))
        val huge = mapOf("pack.json" to ByteArray(PackParser.MAX_JSON_BYTES + 1) { ' '.code.toByte() })
        assertTrue(error(PackParser.parse(huge)).contains("too big"))
    }
}
