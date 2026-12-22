package com.mechboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyCustomizationTest {

    private val letters: LayerSpec = BuiltinLayouts.layer(Layer.LETTERS)

    @Test
    fun swapsDeleteAndEnterAndSnapsBothKeysInPlace() {
        val bkspBefore = BuiltinLayouts.key(Layer.LETTERS, "bksp")!!
        val enterBefore = BuiltinLayouts.key(Layer.LETTERS, "enter")!!
        val order = KeyCustomizationEngine.swappedOrder(letters, null, bkspBefore.id, enterBefore.id)
        assertTrue(KeyCustomizationEngine.isBaseOrder(letters, order) == false)
        val customized = LayerCustomization(order = order)
        val effective = KeyCustomizationEngine.apply(letters, customized)
        val flat = effective.rows.flatMap { it.keys }
        val baseFlat = letters.rows.flatMap { it.keys }
        val bkspPos = flat.indexOfFirst { it.id == "bksp" }
        val enterPos = flat.indexOfFirst { it.id == "enter" }
        assertEquals(baseFlat.indexOfFirst { it.id == "enter" }, bkspPos)
        assertEquals(baseFlat.indexOfFirst { it.id == "bksp" }, enterPos)
        // Row sizes and split indexes stay the same.
        assertEquals(letters.rows.map { it.keys.size }, effective.rows.map { it.keys.size })
        assertEquals(letters.rows.map { it.splitIndex }, effective.rows.map { it.splitIndex })
    }

    @Test
    fun styleFollowsKeyIdAndClampsSize() {
        val order = KeyCustomizationEngine.swappedOrder(letters, null, "bksp", "enter")
        val custom = LayerCustomization(
            order = order,
            styles = mapOf(
                "enter" to KeyStyle(colorArgb = 0xFFE8541A.toInt(), sizeScale = 9f),
                "bksp" to KeyStyle(sizeScale = 0.1f)
            )
        )
        val effective = KeyCustomizationEngine.apply(letters, custom)
        val enter = effective.rows.flatMap { it.keys }.first { it.id == "enter" }
        val bksp = effective.rows.flatMap { it.keys }.first { it.id == "bksp" }
        assertEquals(KeyCustomizationLimits.MAX_SIZE, (enter.weight / BuiltinLayouts.key(Layer.LETTERS, "enter")!!.weight), 0.001f)
        assertEquals(KeyCustomizationLimits.MIN_SIZE, (bksp.weight / BuiltinLayouts.key(Layer.LETTERS, "bksp")!!.weight), 0.001f)
        assertEquals(0.35f, KeyCustomizationLimits.MIN_SIZE, 0.0001f)
        assertEquals(2.2f, KeyCustomizationLimits.MAX_SIZE, 0.0001f)
        assertEquals(0.4f, KeyCustomizationLimits.MIN_IMAGE_SCALE, 0.0001f)
        assertEquals(1.6f, KeyCustomizationLimits.MAX_IMAGE_SCALE, 0.0001f)
        assertEquals(0xFFE8541A.toInt(), enter.customColor)
        assertEquals(null, bksp.customColor)
    }

    @Test
    fun swapsBackToBaseOrderAndRoundTripsAgain() {
        val first = KeyCustomizationEngine.swappedOrder(letters, null, "bksp", "enter")
        val second = KeyCustomizationEngine.swappedOrder(letters, LayerCustomization(order = first), "bksp", "enter")
        assertTrue(KeyCustomizationEngine.isBaseOrder(letters, second))
        val clean = KeyCustomizationLimits.normalize(
            LayerCustomization(
                order = first + first,
                styles = mapOf("a" to KeyStyle(colorArgb = 0x112233, sizeScale = Float.NaN))
            )
        )
        assertEquals(first, clean.order) // duplicates removed
        assertEquals(1, clean.styles.size)
        assertEquals(0xFF112233.toInt(), clean.styles.getValue("a").colorArgb)
        assertEquals(1f, clean.styles.getValue("a").sizeScale, 0.0001f)
    }

    @Test
    fun orderFallsBackOnProfileLayoutWithDifferentBottomKeys() {
        val email = BuiltinLayouts.layer(FieldProfile.EMAIL, Layer.LETTERS)
        val order = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
        val effective = KeyCustomizationEngine.applyOrder(email, order)
        assertEquals(order, effective.rows.first().keys.map { it.id })
        // All keys of the email layout are still present once.
        val ids = effective.rows.flatMap { it.keys }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(email.rows.map { it.keys.size }, effective.rows.map { it.keys.size })
    }

    @Test
    fun remapChangesActionCodeAndLabel() {
        val custom = LayerCustomization(
            remaps = mapOf(
                "a" to KeyRemap(action = "tab"),
                "q" to KeyRemap(code = "!", label = "!"),
                "bksp" to KeyRemap(label = "ERASE")
            )
        )
        val effective = KeyCustomizationEngine.apply(letters, custom)
        val flat = effective.rows.flatMap { it.keys }
        val a = flat.first { it.id == "a" }
        assertEquals(KeyAction.TAB, a.action)
        val q = flat.first { it.id == "q" }
        assertEquals("!", q.code)
        assertEquals("!", q.label)
        assertEquals(KeyAction.CHARACTER, q.action)
        val bksp = flat.first { it.id == "bksp" }
        assertEquals("ERASE", bksp.label)
        assertEquals(KeyAction.BACKSPACE, bksp.action)
        // Bad remap values are cleaned.
        val clean = KeyCustomizationLimits.normalize(
            LayerCustomization(
                remaps = mapOf(
                    "a" to KeyRemap(action = "explode", code = "", label = ""),
                    "b" to KeyRemap(code = "123456789")
                )
            )
        )
        assertTrue(clean.remaps.isEmpty())
    }

    @Test
    fun keyImageStyleIsKeptPerKeyAndChecked() {
        val custom = LayerCustomization(
            styles = mapOf(
                "enter" to KeyStyle(imageName = "letters_enter.png"),
                "bksp" to KeyStyle(imageName = "../bad.png")
            )
        )
        val effective = KeyCustomizationEngine.apply(letters, custom)
        val enter = effective.rows.flatMap { it.keys }.first { it.id == "enter" }
        assertEquals("letters_enter.png", enter.customImage)
        val bksp = effective.rows.flatMap { it.keys }.first { it.id == "bksp" }
        assertEquals(null, bksp.customImage)
        // A style with only an image is not treated as empty.
        val kept = KeyCustomizations().withLayer(Layer.LETTERS, custom)
        assertFalse(kept.isEmpty())
        assertEquals("letters_enter.png", kept.layer(Layer.LETTERS).styles.getValue("enter").imageName)
        assertEquals(null, kept.layer(Layer.LETTERS).styles["bksp"])
    }

    @Test
    fun keyImageSizeAndTintAreAppliedAndClamped() {
        val custom = LayerCustomization(
            styles = mapOf(
                "enter" to KeyStyle(imageName = "letters_enter.png", imageScale = 9f, imageTint = 0x112233),
                "bksp" to KeyStyle(imageName = "letters_bksp.png", imageScale = 0.01f, imageTint = 0xFF1CA8A3.toInt())
            )
        )
        val effective = KeyCustomizationEngine.apply(letters, custom)
        val enter = effective.rows.flatMap { it.keys }.first { it.id == "enter" }
        assertEquals(1.6f, enter.customImageScale, 0.0001f)
        assertEquals(0xFF112233.toInt(), enter.customImageTint)
        val bksp = effective.rows.flatMap { it.keys }.first { it.id == "bksp" }
        assertEquals(0.4f, bksp.customImageScale, 0.0001f)
        assertEquals(0xFF1CA8A3.toInt(), bksp.customImageTint)
        // A style with only image size or tint is not treated as empty.
        val kept = KeyCustomizations().withLayer(
            Layer.LETTERS,
            LayerCustomization(styles = mapOf("a" to KeyStyle(imageName = "letters_a.png", imageScale = 1.3f)))
        )
        assertFalse(kept.isEmpty())
        assertEquals(1.3f, kept.layer(Layer.LETTERS).styles.getValue("a").imageScale, 0.0001f)
    }

    @Test
    fun emptyStyleAndEmptyOrderAreRemoved() {
        val styles = mapOf("a" to KeyStyle(colorArgb = null, sizeScale = 1f))
        val custom = KeyCustomizations().withLayer(Layer.LETTERS, LayerCustomization(emptyList(), styles))
        assertTrue(custom.isEmpty())
        assertFalse(KeyCustomizationEngine.apply(letters, LayerCustomization()).rows.isEmpty())
    }
}
