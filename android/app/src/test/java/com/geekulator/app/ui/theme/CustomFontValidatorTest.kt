package com.geekulator.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomFontValidatorTest {

    @Test
    fun extractSupportedExtension_acceptsAllFourFontFormatsCaseInsensitive() {
        assertEquals("ttf", CustomFontValidator.extractSupportedExtension("Inter-Regular.ttf"))
        assertEquals("otf", CustomFontValidator.extractSupportedExtension("FiraCode.OTF"))
        assertEquals("ttc", CustomFontValidator.extractSupportedExtension("NotoSansCJK.ttc"))
        assertEquals("otc", CustomFontValidator.extractSupportedExtension("SourceHan.OTC"))
    }

    @Test
    fun extractSupportedExtension_rejectsUnsupportedExtensions() {
        assertNull(CustomFontValidator.extractSupportedExtension("web.woff2"))
        assertNull(CustomFontValidator.extractSupportedExtension("image.png"))
        assertNull(CustomFontValidator.extractSupportedExtension("document.pdf"))
        assertNull(CustomFontValidator.extractSupportedExtension("no_extension"))
        assertNull(CustomFontValidator.extractSupportedExtension(null))
    }

    @Test
    fun hasValidFontMagicHeader_recognizesSfntHeadersAndRejectsGarbage() {
        assertTrue(CustomFontValidator.hasValidFontMagicHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
        assertTrue(CustomFontValidator.hasValidFontMagicHeader("OTTO".toByteArray(Charsets.US_ASCII)))
        assertTrue(CustomFontValidator.hasValidFontMagicHeader("ttcf".toByteArray(Charsets.US_ASCII)))
        assertTrue(CustomFontValidator.hasValidFontMagicHeader("true".toByteArray(Charsets.US_ASCII)))

        assertFalse(CustomFontValidator.hasValidFontMagicHeader("wOF2".toByteArray(Charsets.US_ASCII)))
        assertFalse(CustomFontValidator.hasValidFontMagicHeader("PK\u0003\u0004".toByteArray(Charsets.US_ASCII)))
        assertFalse(CustomFontValidator.hasValidFontMagicHeader(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun cleanDisplayName_stripsDirectoryAndExtension() {
        assertEquals("JetBrainsMono-Regular", CustomFontValidator.cleanDisplayName("fonts/JetBrainsMono-Regular.ttf"))
        assertEquals("MyFont", CustomFontValidator.cleanDisplayName("MyFont.otc"))
        assertEquals("Custom", CustomFontValidator.cleanDisplayName(""))
    }
}
