package com.codeoxy.kicktv.data.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatMessagePartsTest {

    @Test
    fun `plain text becomes a single text part`() {
        val parts = splitIntoParts("merhaba dunya", emptyMap())

        assertEquals(listOf(MessagePart.Text("merhaba dunya")), parts)
    }

    @Test
    fun `emote markers become emote parts with the CDN url`() {
        val parts = splitIntoParts("selam [emote:1082364:xqcAM] nasilsin", emptyMap())

        assertEquals(3, parts.size)
        assertEquals(MessagePart.Text("selam "), parts[0])
        assertEquals(
            MessagePart.Emote(name = "xqcAM", imageUrl = "https://files.kick.com/emotes/1082364/fullsize"),
            parts[1],
        )
        assertEquals(MessagePart.Text(" nasilsin"), parts[2])
    }

    @Test
    fun `back-to-back emotes produce no empty text parts between them`() {
        val parts = splitIntoParts("[emote:1:a][emote:2:b]", emptyMap())

        assertEquals(2, parts.size)
        assertEquals("a", (parts[0] as MessagePart.Emote).name)
        assertEquals("b", (parts[1] as MessagePart.Emote).name)
    }

    @Test
    fun `a message that is only an emote yields one part`() {
        val parts = splitIntoParts("[emote:39261:KEKW]", emptyMap())

        assertEquals(
            listOf(MessagePart.Emote(name = "KEKW", imageUrl = "https://files.kick.com/emotes/39261/fullsize")),
            parts,
        )
    }

    @Test
    fun `text with no emotes is untouched even when the emote map is populated`() {
        val parts = splitIntoParts("KEKW yazdim ama emote degil", mapOf("KEKW" to "https://img/kekw.png"))

        assertEquals(listOf(MessagePart.Text("KEKW yazdim ama emote degil")), parts)
    }
}
