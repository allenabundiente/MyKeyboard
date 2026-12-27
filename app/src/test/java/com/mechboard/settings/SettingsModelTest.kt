package com.mechboard.settings

import com.mechboard.input.ControllerAction
import com.mechboard.input.ControllerBindings
import com.mechboard.input.ControllerChord
import com.mechboard.input.HardwareShortcut
import com.mechboard.layout.KeyCustomizationLimits
import com.mechboard.layout.KeyCustomizations
import com.mechboard.layout.KeyStyle
import com.mechboard.layout.Layer
import com.mechboard.layout.LayerCustomization
import com.mechboard.layout.LayoutConfig
import com.mechboard.render.BuiltinThemes
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsModelTest {

    @Test
    fun defaultModeIsWholeOnPortraitAndSplitOnTabletLandscape() {
        assertEquals(LayoutConfig.MODE_WHOLE, SettingsLimits.defaultMode(ScreenOrientation.PORTRAIT, 800))
        assertEquals(LayoutConfig.MODE_WHOLE, SettingsLimits.defaultMode(ScreenOrientation.PORTRAIT, 600))
        assertEquals(LayoutConfig.MODE_SPLIT, SettingsLimits.defaultMode(ScreenOrientation.LANDSCAPE, 600))
        assertEquals(LayoutConfig.MODE_SPLIT, SettingsLimits.defaultMode(ScreenOrientation.LANDSCAPE, 800))
        // Phone landscape (smallest width below 600 dp) stays whole by default.
        assertEquals(LayoutConfig.MODE_WHOLE, SettingsLimits.defaultMode(ScreenOrientation.LANDSCAPE, 411))
    }

    @Test
    fun modeFallsBackToOrientationDefault() {
        assertEquals(
            LayoutConfig.MODE_SPLIT,
            SettingsLimits.normalizeMode(null, ScreenOrientation.LANDSCAPE, 800)
        )
        assertEquals(
            LayoutConfig.MODE_SPLIT,
            SettingsLimits.normalizeMode("bogus", ScreenOrientation.LANDSCAPE, 800)
        )
        assertEquals(
            LayoutConfig.MODE_WHOLE,
            SettingsLimits.normalizeMode("bogus", ScreenOrientation.PORTRAIT, 800)
        )
        // Explicit saved choices always win.
        assertEquals(
            LayoutConfig.MODE_WHOLE,
            SettingsLimits.normalizeMode(LayoutConfig.MODE_WHOLE, ScreenOrientation.LANDSCAPE, 800)
        )
        assertEquals(
            LayoutConfig.MODE_SPLIT,
            SettingsLimits.normalizeMode(LayoutConfig.MODE_SPLIT, ScreenOrientation.PORTRAIT, 400)
        )
        assertEquals(
            LayoutConfig.MODE_FLOATING,
            SettingsLimits.normalizeMode(LayoutConfig.MODE_FLOATING, ScreenOrientation.PORTRAIT, 400)
        )
    }

    @Test
    fun rowHeightIsClampedAndDefaultsPerOrientation() {
        assertEquals(52f, SettingsLimits.defaultRowHeightDp(ScreenOrientation.PORTRAIT))
        assertEquals(48f, SettingsLimits.defaultRowHeightDp(ScreenOrientation.LANDSCAPE))
        assertEquals(52f, SettingsLimits.rowHeightDp(Float.NaN, ScreenOrientation.PORTRAIT))
        assertEquals(48f, SettingsLimits.rowHeightDp(Float.NaN, ScreenOrientation.LANDSCAPE))
        assertEquals(28f, SettingsLimits.rowHeightDp(-5f, ScreenOrientation.PORTRAIT))
        assertEquals(110f, SettingsLimits.rowHeightDp(500f, ScreenOrientation.PORTRAIT))
        assertEquals(64f, SettingsLimits.rowHeightDp(64f, ScreenOrientation.LANDSCAPE))
    }

    @Test
    fun splitGapIsClamped() {
        assertEquals(64f, SettingsLimits.splitGapDp(Float.NaN))
        assertEquals(0f, SettingsLimits.splitGapDp(-20f))
        assertEquals(160f, SettingsLimits.splitGapDp(999f))
        assertEquals(90f, SettingsLimits.splitGapDp(90f))
    }

    @Test
    fun soundVolumeAndHapticStrengthAreClamped() {
        assertEquals(0.85f, SettingsLimits.soundVolume(Float.NaN))
        assertEquals(0f, SettingsLimits.soundVolume(-1f))
        assertEquals(1f, SettingsLimits.soundVolume(3f))
        assertEquals(0.4f, SettingsLimits.soundVolume(0.4f))

        assertEquals(9L, SettingsLimits.DEFAULT_HAPTIC_MS)
        assertEquals(0L, SettingsLimits.hapticMs(-4L))
        assertEquals(20L, SettingsLimits.hapticMs(99L))
        assertEquals(9L, SettingsLimits.hapticMsFromPercent(45))
        assertEquals(45, SettingsLimits.hapticPercentFromMs(9L))
        assertEquals(0L, SettingsLimits.hapticMsFromPercent(0))
        assertEquals(20L, SettingsLimits.hapticMsFromPercent(100))
        assertEquals(100, SettingsLimits.hapticPercentFromMs(20L))
    }

    @Test
    fun orientationSettingsAreNormalizedTogether() {
        val raw = OrientationSettings(mode = "nope", rowHeightDp = 999f, splitGapDp = -10f)
        val clean = SettingsLimits.normalizeOrientationSettings(raw, ScreenOrientation.LANDSCAPE, 800)
        assertEquals(OrientationSettings(LayoutConfig.MODE_SPLIT, 110f, 0f), clean)
    }

    @Test
    fun oneHandedModeIsNormalized() {
        assertEquals(SettingsLimits.ONE_HANDED_OFF, SettingsLimits.normalizeOneHanded(null))
        assertEquals(SettingsLimits.ONE_HANDED_OFF, SettingsLimits.normalizeOneHanded("sideways"))
        assertEquals(SettingsLimits.ONE_HANDED_LEFT, SettingsLimits.normalizeOneHanded("left"))
        assertEquals(SettingsLimits.ONE_HANDED_RIGHT, SettingsLimits.normalizeOneHanded("right"))
        val raw = OrientationSettings(mode = "whole", rowHeightDp = 52f, splitGapDp = 64f, oneHanded = "left")
        assertEquals("left", SettingsLimits.normalizeOrientationSettings(raw, ScreenOrientation.PORTRAIT, 400).oneHanded)
        val bad = raw.copy(oneHanded = "both")
        assertEquals(SettingsLimits.ONE_HANDED_OFF, SettingsLimits.normalizeOrientationSettings(bad, ScreenOrientation.PORTRAIT, 400).oneHanded)
    }

    @Test
    fun oneHandedCyclesOffLeftRight() {
        assertEquals(SettingsLimits.ONE_HANDED_LEFT, SettingsLimits.nextOneHanded(SettingsLimits.ONE_HANDED_OFF))
        assertEquals(SettingsLimits.ONE_HANDED_RIGHT, SettingsLimits.nextOneHanded(SettingsLimits.ONE_HANDED_LEFT))
        assertEquals(SettingsLimits.ONE_HANDED_OFF, SettingsLimits.nextOneHanded(SettingsLimits.ONE_HANDED_RIGHT))
        assertEquals(SettingsLimits.ONE_HANDED_LEFT, SettingsLimits.nextOneHanded("bogus"))
    }

    @Test
    fun floatingPositionFractionsAreClamped() {
        assertEquals(0.5f, SettingsLimits.floatingFraction(Float.NaN, SettingsLimits.DEFAULT_FLOATING_X))
        assertEquals(1f, SettingsLimits.floatingFraction(Float.NaN, SettingsLimits.DEFAULT_FLOATING_Y))
        assertEquals(0f, SettingsLimits.floatingFraction(-1f, SettingsLimits.DEFAULT_FLOATING_X))
        assertEquals(1f, SettingsLimits.floatingFraction(7f, SettingsLimits.DEFAULT_FLOATING_X))
        val raw = OrientationSettings("floating", 52f, 64f, "off", -1f, 9f)
        val clean = SettingsLimits.normalizeOrientationSettings(raw, ScreenOrientation.PORTRAIT, 400)
        assertEquals(0f, clean.floatingX)
        assertEquals(1f, clean.floatingY)
    }

    @Test
    fun backupRoundTripAndClamping() {
        val shared = KeyboardSettings(
            themeId = "amber",
            soundVolume = 0.4f,
            hapticMs = 15L,
            soundEnabled = false,
            hapticsEnabled = true,
            suggestionsEnabled = true,
            numberRowEnabled = true
        )
        val portrait = OrientationSettings("whole", 60f, 80f, "left", 0.25f, 0.75f)
        val landscape = OrientationSettings("split", 72f, 120f, "right", 0.4f, 1f)
        val text = SettingsBackup.encode(shared, portrait, landscape, "my_pack")
        val backup = SettingsBackup.decode(text, 800)!!
        assertEquals(shared, backup.shared)
        assertEquals(portrait, backup.portrait)
        assertEquals(landscape, backup.landscape)
        assertEquals("my_pack", backup.activePackId)

        // Out-of-range values are clamped and unsafe pack ids are dropped.
        val tampered = text.replace("\"soundVolume\":0.4", "\"soundVolume\":9.0").replace("\"my_pack\"", "\"../bad\"")
        val clamped = SettingsBackup.decode(tampered, 800)!!
        assertEquals(1f, clamped.shared.soundVolume)
        org.junit.Assert.assertNull(clamped.activePackId)

        // An older backup without the suggestions or number row fields turns both off.
        val old = SettingsBackup.decode("""{"version":1}""", 800)!!
        org.junit.Assert.assertFalse(old.shared.suggestionsEnabled)
        org.junit.Assert.assertFalse(old.shared.numberRowEnabled)
        assertEquals(SettingsLimits.DEFAULT_FLOATING_X, old.portrait.floatingX)
        assertEquals(SettingsLimits.DEFAULT_FLOATING_Y, old.portrait.floatingY)
        // Bad input returns null or safe defaults.
        org.junit.Assert.assertNull(SettingsBackup.decode("nope", 800))
        org.junit.Assert.assertNull(SettingsBackup.decode("{\"version\":2}", 800))
        org.junit.Assert.assertNull(SettingsBackup.decode("[]", 800))
        val badOrient = SettingsBackup.decode(
            """{"version":1,"portrait":{"mode":"bogus","oneHanded":"sideways","rowHeightDp":999,"splitGapDp":-5,"floatingX":4.0,"floatingY":-2.0}}""",
            800
        )!!
        assertEquals(LayoutConfig.MODE_WHOLE, badOrient.portrait.mode)
        assertEquals("off", badOrient.portrait.oneHanded)
        assertEquals(110f, badOrient.portrait.rowHeightDp)
        assertEquals(0f, badOrient.portrait.splitGapDp)
        assertEquals(1f, badOrient.portrait.floatingX)
        assertEquals(0f, badOrient.portrait.floatingY)
        assertEquals(LayoutConfig.MODE_SPLIT, badOrient.landscape.mode)
        assertEquals(48f, badOrient.landscape.rowHeightDp)
        assertEquals("off", badOrient.landscape.oneHanded)
    }

    @Test
    fun backupRoundTripsKeyCustomizations() {
        val keyCustomizations = KeyCustomizations().withLayer(
            Layer.LETTERS,
            LayerCustomization(
                order = listOf("q", "w", "e"),
                styles = mapOf(
                    "enter" to KeyStyle(0xFFE8541A.toInt(), 1.4f),
                    "bksp" to KeyStyle(null, 0.75f)
                )
            )
        )
        val text = SettingsBackup.encode(
            KeyboardSettings(),
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null,
            keyCustomizations
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        assertEquals(keyCustomizations, decoded.keyCustomizations)
        // Older backups without custom key data keep the default layout.
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        assertEquals(KeyCustomizations(), old.keyCustomizations)
        // Bad colors, out-of-range sizes and unknown layers are ignored or clamped.
        val bad = SettingsBackup.decode(
            """{"version":1,"keyCustomizations":{"layers":{"letters":{"order":["q"],"styles":{"a":{"color":"nope","size":99},"b":{"color":"#112233","size":0.01}}},"bogus":{"styles":{"x":{"size":2}}}}}}""",
            400
        )!!
        assertEquals(setOf(Layer.LETTERS), bad.keyCustomizations.layers.keys)
        val letter = bad.keyCustomizations.layer(Layer.LETTERS)
        assertEquals(listOf("q"), letter.order)
        assertEquals(2.2f, letter.styles.getValue("a").sizeScale, 0.0001f)
        assertEquals(0xFF112233.toInt(), letter.styles.getValue("b").colorArgb)
        assertEquals(0.35f, letter.styles.getValue("b").sizeScale, 0.0001f)
    }

    @Test
    fun backupRoundTripsMouseToggles() {
        val shared = KeyboardSettings(
            mouseLeftEnabled = false,
            mouseRightEnabled = true,
            mouseWheelEnabled = false
        )
        val text = SettingsBackup.encode(
            shared,
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        org.junit.Assert.assertFalse(decoded.shared.mouseLeftEnabled)
        org.junit.Assert.assertTrue(decoded.shared.mouseRightEnabled)
        org.junit.Assert.assertFalse(decoded.shared.mouseWheelEnabled)
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        org.junit.Assert.assertTrue(old.shared.mouseLeftEnabled)
        org.junit.Assert.assertTrue(old.shared.mouseRightEnabled)
        org.junit.Assert.assertTrue(old.shared.mouseWheelEnabled)
    }

    @Test
    fun orientationAndThemeLookups() {
        assertEquals(ScreenOrientation.PORTRAIT, SettingsLimits.orientationFor(isLandscape = false))
        assertEquals(ScreenOrientation.LANDSCAPE, SettingsLimits.orientationFor(isLandscape = true))

        assertEquals(BuiltinThemes.DEFAULT_ID, BuiltinThemes.byId(null).id)
        assertEquals(BuiltinThemes.DEFAULT_ID, BuiltinThemes.byId("missing").id)
        assertEquals("amber", BuiltinThemes.byId("amber").id)
        assertEquals("lcd", BuiltinThemes.byId("lcd").id)
        assertEquals(13, BuiltinThemes.all.size)
        assertEquals("Redline Breathe", BuiltinThemes.byId("redline").name)
        assertEquals("Manifesto Paper", BuiltinThemes.byId("manifesto").name)
        // Every theme gives the four key categories, a valid border style and distinct shift colors.
        for (theme in BuiltinThemes.all) {
            for (category in listOf("alpha", "modifier", "accent", "space")) {
                val colors = theme.colorsFor("x", category)
                org.junit.Assert.assertTrue("same face and legend in ${theme.id}/$category", colors.face != colors.text)
            }
            org.junit.Assert.assertTrue(theme.borderStyle in com.mechboard.render.ThemePalette.BORDER_STYLES)
            org.junit.Assert.assertTrue(theme.glassStyle in com.mechboard.render.ThemePalette.GLASS_STYLES)
            assertEquals(true, theme.shiftOneShot.face != theme.shiftCapsLock.face)
        }
        org.junit.Assert.assertNull(BuiltinThemes.builtinOrNull("custom_unknown"))
    }

    @Test
    fun backupRoundTripsLegendColorTabKeyAndKeyRemaps() {
        val shared = KeyboardSettings(
            legendColor = 0xFF1CA8A3.toInt(),
            tabKeyEnabled = true
        )
        val keyCustomizations = KeyCustomizations().withLayer(
            Layer.LETTERS,
            LayerCustomization(
                styles = mapOf("enter" to KeyStyle(imageName = "letters_enter.png")),
                remaps = mapOf("a" to com.mechboard.layout.KeyRemap(label = "TAB", action = "tab"))
            )
        )
        val text = SettingsBackup.encode(
            shared,
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null,
            keyCustomizations
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        assertEquals(0xFF1CA8A3.toInt(), decoded.shared.legendColor)
        org.junit.Assert.assertTrue(decoded.shared.tabKeyEnabled)
        assertEquals(keyCustomizations, decoded.keyCustomizations)
        // Old backups have no legend color and no TAB key.
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        org.junit.Assert.assertNull(old.shared.legendColor)
        org.junit.Assert.assertFalse(old.shared.tabKeyEnabled)
        // Bad legend colors and remaps are dropped.
        val bad = SettingsBackup.decode(
            """{"version":1,"legendColor":"nope","tabKeyEnabled":true,"keyCustomizations":{"layers":{"letters":{"remaps":{"a":{"action":"explode","code":"123456789"},"b":{"action":"tab"}}}}}}""",
            400
        )!!
        org.junit.Assert.assertNull(bad.shared.legendColor)
        org.junit.Assert.assertTrue(bad.shared.tabKeyEnabled)
        assertEquals(setOf("b"), bad.keyCustomizations.layer(Layer.LETTERS).remaps.keys)
        assertEquals("tab", bad.keyCustomizations.layer(Layer.LETTERS).remaps.getValue("b").action)
    }

    @Test
    fun backupRoundTripsGlassFontAndSpaceSeek() {
        val shared = KeyboardSettings(
            themeId = "frost",
            surfaceStyle = SettingsLimits.SURFACE_LIQUID,
            keyFontId = "serif_bold",
            spaceSeekEnabled = false
        )
        val text = SettingsBackup.encode(
            shared,
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        assertEquals(SettingsLimits.SURFACE_LIQUID, decoded.shared.surfaceStyle)
        assertEquals("serif_bold", decoded.shared.keyFontId)
        org.junit.Assert.assertFalse(decoded.shared.spaceSeekEnabled)
        // Old backups use the theme glass style, classic mono bold and space seek on.
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        assertEquals(SettingsLimits.SURFACE_THEME, old.shared.surfaceStyle)
        assertEquals(SettingsLimits.DEFAULT_KEY_FONT, old.shared.keyFontId)
        org.junit.Assert.assertTrue(old.shared.spaceSeekEnabled)
        // Unknown values fall back safely.
        assertEquals(SettingsLimits.SURFACE_THEME, SettingsLimits.normalizeSurfaceStyle("glitter"))
        assertEquals(SettingsLimits.DEFAULT_KEY_FONT, SettingsLimits.normalizeKeyFont("comic"))
        assertEquals("liquid", SettingsLimits.normalizeSurfaceStyle("liquid"))
        assertEquals("serif", SettingsLimits.normalizeKeyFont("serif"))
    }

    @Test
    fun backupRoundTripsControllerBindingsAndRightClickMenu() {
        val shared = KeyboardSettings(
            mouseRightMenu = true,
            mouseDoubleEnabled = false,
            controllerHintsEnabled = false,
            cursorLeftStick = true,
            cursorDpadScroll = false
        )
        val bindings = ControllerBindings.defaults()
            .withoutBinding(ControllerAction.MOUSE_WHEEL)
            .withChord(
                ControllerAction.CURSOR_TOGGLE,
                ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1)
            )
        val shortcuts = HardwareShortcut.defaults + (HardwareShortcut.EMOJI to 45)
        val text = SettingsBackup.encode(
            shared,
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null,
            KeyCustomizations(),
            bindings,
            emptyMap(),
            shortcuts
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        org.junit.Assert.assertTrue(decoded.shared.mouseRightMenu)
        org.junit.Assert.assertFalse(decoded.shared.mouseDoubleEnabled)
        org.junit.Assert.assertFalse(decoded.shared.controllerHintsEnabled)
        org.junit.Assert.assertTrue(decoded.shared.cursorLeftStick)
        org.junit.Assert.assertFalse(decoded.shared.cursorDpadScroll)
        assertEquals(bindings, decoded.controllerBindings)
        assertEquals(shortcuts, decoded.hardwareShortcuts)
        org.junit.Assert.assertFalse(decoded.controllerBindings!!.chord(ControllerAction.MOUSE_WHEEL).isBound)
        assertEquals(
            ControllerChord.combo(ControllerAction.KEYCODE_BUTTON_L1, ControllerAction.KEYCODE_BUTTON_R1),
            decoded.controllerBindings!!.chord(ControllerAction.CURSOR_TOGGLE)
        )
        // Old backups keep defaults and the old right-click behavior.
        val old = SettingsBackup.decode("""{"version":1}""", 400)!!
        org.junit.Assert.assertFalse(old.shared.mouseRightMenu)
        org.junit.Assert.assertTrue(old.shared.mouseDoubleEnabled)
        org.junit.Assert.assertTrue(old.shared.controllerHintsEnabled)
        org.junit.Assert.assertFalse(old.shared.cursorLeftStick)
        org.junit.Assert.assertTrue(old.shared.cursorDpadScroll)
        org.junit.Assert.assertNull(old.controllerBindings)
        org.junit.Assert.assertNull(old.cursorImages)
        org.junit.Assert.assertNull(old.hardwareShortcuts)
        // Bad codes are ignored; unbound actions stay unbound.
        val bad = SettingsBackup.decode(
            """{"version":1,"controllerBindings":{"ctrl_send":[999,999],"ctrl_mouse_left":[0,0]}}""",
            400
        )!!
        val recovered = bad.controllerBindings!!
        assertEquals(ControllerAction.KEYCODE_BUTTON_A, recovered.keyCode(ControllerAction.SEND))
        org.junit.Assert.assertFalse(recovered.chord(ControllerAction.MOUSE_LEFT).isBound)
    }

    @Test
    fun backupRoundTripsCustomCursorImages() {
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4
        )
        val scrollPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8, 7
        )
        val text = SettingsBackup.encode(
            KeyboardSettings(),
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null,
            KeyCustomizations(),
            ControllerBindings.defaults(),
            mapOf(
                "main" to png,
                "scroll" to scrollPng,
                "bogus" to png,
                "pointer" to byteArrayOf(1, 2, 3),
                "loading" to ByteArray(SettingsBackup.MAX_CURSOR_IMAGE_BYTES + 1) { 0x89.toByte() }
            )
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        val images = decoded.cursorImages!!
        assertEquals(setOf("main", "scroll"), images.keys)
        org.junit.Assert.assertArrayEquals(png, images["main"])
        org.junit.Assert.assertArrayEquals(scrollPng, images["scroll"])
        // An empty cursor image map means the backup has no custom cursor PNG files.
        val empty = SettingsBackup.decode("""{"version":1,"cursorImages":{}}""", 400)!!
        org.junit.Assert.assertTrue(empty.cursorImages!!.isEmpty())
        // Bad Base64 and non-PNG data are skipped, never kept.
        val bad = SettingsBackup.decode(
            """{"version":1,"cursorImages":{"main":"not base64!!","pointer":12,"loading":"AQID","scroll":""}}""",
            400
        )!!
        org.junit.Assert.assertTrue(bad.cursorImages!!.isEmpty())
    }

    @Test
    fun backupReadsHardwareShortcutKeysSafely() {
        val decoded = SettingsBackup.decode(
            """{"version":1,"hardwareShortcuts":{"ks_emoji":4,"ks_voice":50,"ks_back":999,"bogus":29}}""",
            400
        )!!
        val keys = decoded.hardwareShortcuts!!
        // Bindable keys are kept; bad keys and system keys fall back to defaults.
        assertEquals(50, keys[HardwareShortcut.VOICE])
        assertEquals(HardwareShortcut.EMOJI.defaultKeyCode, keys[HardwareShortcut.EMOJI])
        assertEquals(HardwareShortcut.BACK.defaultKeyCode, keys[HardwareShortcut.BACK])
        assertEquals(HardwareShortcut.entries.size, keys.size)
        val bad = SettingsBackup.decode(
            """{"version":1,"hardwareShortcuts":{"ks_emoji":117,"ks_voice":0}}""",
            400
        )!!
        org.junit.Assert.assertNull(bad.hardwareShortcuts)
    }

    @Test
    fun backupRoundTripsKeyImageSizeAndTint() {
        val keyCustomizations = KeyCustomizations().withLayer(
            Layer.LETTERS,
            LayerCustomization(
                styles = mapOf(
                    "enter" to KeyStyle(
                        imageName = "letters_enter.png",
                        imageScale = 9f,
                        imageTint = 0xFF1CA8A3.toInt()
                    )
                )
            )
        )
        val text = SettingsBackup.encode(
            KeyboardSettings(),
            OrientationSettings("whole", 52f, 64f),
            OrientationSettings("whole", 48f, 64f),
            null,
            keyCustomizations
        )
        val decoded = SettingsBackup.decode(text, 400)!!
        val style = decoded.keyCustomizations.layer(Layer.LETTERS).styles.getValue("enter")
        assertEquals(KeyCustomizationLimits.MAX_IMAGE_SCALE, style.imageScale, 0.0001f)
        assertEquals(0xFF1CA8A3.toInt(), style.imageTint)
        assertEquals("letters_enter.png", style.imageName)
    }
}
