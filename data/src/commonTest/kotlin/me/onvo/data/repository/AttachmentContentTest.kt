package me.onvo.data.repository

import kotlin.test.*
import me.onvo.domain.feature.feed.MediaKind
import me.onvo.domain.feature.feed.PostContent

class AttachmentContentTest {
    @Test fun drawingWithoutItsUrlStillHasAnAttachmentRegion() {
        val drawing = assertIs<PostContent.Drawing>(buildPostContent(null, "draw", null, null))
        assertNull(drawing.text)
        assertEquals("", drawing.imageUrl)
    }
    @Test fun imageWithTextKeepsBothCaptionAndMissingAttachment() {
        val media = assertIs<PostContent.Media>(buildPostContent("Caption", "image/png", null, ""))
        assertEquals("Caption", media.text)
        assertEquals(MediaKind.Image, media.media.single().kind)
        assertEquals("", media.media.single().url)
    }
    @Test fun knownVideoAndGifTypesSurviveMissingUrlsWithoutChangingTextOnlyCards() {
        assertEquals(MediaKind.Video, assertIs<PostContent.Media>(buildPostContent(null, "video/mp4", null)).media.single().kind)
        assertEquals(MediaKind.Gif, assertIs<PostContent.Media>(buildPostContent(null, "image/gif", null)).media.single().kind)
        assertEquals(PostContent.Text("Only text"), buildPostContent("Only text", null, null))
    }
}
