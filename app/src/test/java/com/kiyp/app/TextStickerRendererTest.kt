package com.kiyp.app

import com.kiyp.app.data.sticker.TextMediaDeliveryMode
import com.kiyp.app.data.sticker.TextStickerRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextStickerRendererTest {

    @Test
    fun testWhatsAppAndTelegramResolveToTransparentSticker() {
        assertEquals(
            TextMediaDeliveryMode.TRANSPARENT_STICKER,
            TextStickerRenderer.resolveDeliveryMode("com.whatsapp")
        )
        assertEquals(
            TextMediaDeliveryMode.TRANSPARENT_STICKER,
            TextStickerRenderer.resolveDeliveryMode("com.whatsapp.w4b")
        )
        assertEquals(
            TextMediaDeliveryMode.TRANSPARENT_STICKER,
            TextStickerRenderer.resolveDeliveryMode("org.telegram.messenger")
        )
        assertEquals(
            TextMediaDeliveryMode.TRANSPARENT_STICKER,
            TextStickerRenderer.resolveDeliveryMode("tw.nekomimi.nekogram")
        )
    }

    @Test
    fun testInstagramResolvesToWhiteCardImage() {
        assertEquals(
            TextMediaDeliveryMode.WHITE_CARD_IMAGE,
            TextStickerRenderer.resolveDeliveryMode("com.instagram.android")
        )
        assertTrue(TextStickerRenderer.isInstagramPackage("com.instagram.android"))
        assertFalse(TextStickerRenderer.isInstagramPackage("com.whatsapp"))
    }

    @Test
    fun testMimeFallbackForOtherApps() {
        assertEquals(
            TextMediaDeliveryMode.WHITE_CARD_IMAGE,
            TextStickerRenderer.resolveDeliveryMode("com.example.chat", arrayOf("image/png", "image/jpeg"))
        )
        assertEquals(
            TextMediaDeliveryMode.TRANSPARENT_STICKER,
            TextStickerRenderer.resolveDeliveryMode("com.example.chat", arrayOf("image/webp", "image/png"))
        )
    }
}
