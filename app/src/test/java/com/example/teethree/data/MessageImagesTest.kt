package com.example.teethree.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageImagesTest {
    @Test
    fun filesOnTheHostGoThroughTheServerAndTheWebLoadsAsItIs() {
        assertEquals(
            MessageImageSource.HostFile("/tmp/scratch/pair qr.png"),
            classifyMessageImage("/tmp/scratch/pair%20qr.png"),
        )
        assertEquals(
            MessageImageSource.HostFile("/tmp/with space.png"),
            classifyMessageImage(" </tmp/with space.png> "),
        )
        assertEquals(
            MessageImageSource.HostFile("docs/screenshots/chat.png"),
            classifyMessageImage("docs/screenshots/chat.png?raw=1#dark"),
        )
        assertEquals(MessageImageSource.HostFile("C:/shots/a.png"), classifyMessageImage("C:/shots/a.png"))
        assertEquals(
            MessageImageSource.HostFile("C:/shots/a b.png"),
            classifyMessageImage("file:///C:/shots/a%20b.png"),
        )
        assertEquals(
            MessageImageSource.HostFile("/Users/me/shot.png"),
            classifyMessageImage("file:///Users/me/shot.png"),
        )
        assertEquals(
            MessageImageSource.Web("https://example.com/a.png"),
            classifyMessageImage("https://example.com/a.png"),
        )
        assertEquals(
            MessageImageSource.Web("https://cdn.example.com/a.png"),
            classifyMessageImage("//cdn.example.com/a.png"),
        )
        assertEquals(
            MessageImageSource.Inline("data:image/png;base64,AAAA"),
            classifyMessageImage("data:image/png;base64,AAAA"),
        )
    }

    @Test
    fun contextReferencesHomeAndNetworkPathsAndOtherSchemesStayWords() {
        listOf(
                "t3-context://v1/image/abc",
                "~/Desktop/shot.png",
                "\\\\server\\share\\a.png",
                "file://server/share/a.png",
                "blob:https://example.com/x",
                "data:text/html;base64,AAAA",
                "mailto:me@example.com",
                "#anchor",
                "",
            )
            .forEach { assertEquals(it, MessageImageSource.Blocked, classifyMessageImage(it)) }
    }

    @Test
    fun videoAndAudioAreNotPicturesAndUnknownKindsAreTried() {
        assertTrue(MessageImageSource.HostFile("/tmp/a.PNG").isPicture())
        assertTrue(MessageImageSource.Web("https://avatars.example.com/u/1?v=4").isPicture())
        assertTrue(MessageImageSource.Inline("data:image/gif;base64,AA").isPicture())
        assertFalse(MessageImageSource.HostFile("/tmp/clip.mp4").isPicture())
        assertFalse(MessageImageSource.Web("https://example.com/talk.mp3?x=1").isPicture())
        assertFalse(MessageImageSource.Blocked.isPicture())
        assertEquals("pair-qr.png", MessageImageSource.HostFile("/tmp/pair-qr.png").label())
        assertEquals("a.png", MessageImageSource.Web("https://example.com/a.png?x=1").label())
        assertEquals("Picture", MessageImageSource.Inline("data:image/png;base64,AA").label())
    }

    @Test
    fun percentDecodingKeepsPlusAndBrokenEscapes() {
        assertEquals("a+b c", decodePercent("a+b%20c"))
        assertEquals("žluť.png", decodePercent("%C5%BElu%C5%A5.png"))
        assertEquals("100%.png", decodePercent("100%.png"))
        assertEquals("%ZZ.png", decodePercent("%ZZ.png"))
        assertEquals("%FF.png", decodePercent("%FF.png"))
    }
}
