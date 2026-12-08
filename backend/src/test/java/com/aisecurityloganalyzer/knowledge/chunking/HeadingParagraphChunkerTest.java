package com.aisecurityloganalyzer.knowledge.chunking;

import com.aisecurityloganalyzer.knowledge.model.Knowledge.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HeadingParagraphChunkerTest {
    @Test
    void retainsStructureAndDoesNotTreatFencedContentAsHeading() {
        String text = "# 调查\n\n- 一项\n- second\n\n~~~sh\n# not a heading\n\nliteral\n~~~\n\n子标题\n---\n\n内容。";
        var chunks = new HeadingParagraphChunker(100, 12).split(text, ContentType.MARKDOWN);
        assertEquals(2, chunks.size());
        assertEquals(List.of("调查"), chunks.getFirst().headingPath());
        assertEquals(List.of("调查", "子标题"), chunks.getLast().headingPath());
        assertTrue(chunks.getFirst().content().contains("~~~sh\n# not a heading\n\nliteral\n~~~"));
        assertEquals(text, chunks.getFirst().content() + chunks.getLast().content());
    }

    @Test
    void prefersParagraphThenSentenceBoundary() {
        var chunker = new HeadingParagraphChunker(18, 3);
        String paragraphs = "First block.\n\n第二段 first. More text follows.";
        assertEquals("First block.\n\n", chunker.split(paragraphs, ContentType.TEXT).getFirst().content());
        assertEquals("First sentence.", chunker.split("First sentence. More text follows.", ContentType.TEXT)
                .getFirst().content());
    }

    @Test
    void boundsUnicodeChunksAndPreservesOverlapAndOffsets() {
        String text = "字📘B".repeat(77);
        var chunker = new HeadingParagraphChunker(16, 5);
        var chunks = chunker.split(text, ContentType.TEXT);
        assertEquals(chunks, chunker.split(text, ContentType.TEXT));
        assertEquals(0, chunks.getFirst().sourceStart());
        assertEquals(231, chunks.getLast().sourceEnd());
        for (int i = 0; i < chunks.size(); i++) {
            var chunk = chunks.get(i);
            assertTrue(chunk.characterCount() <= 16);
            assertEquals(chunk.characterCount(), chunk.content().codePointCount(0, chunk.content().length()));
            assertEquals(text.substring(text.offsetByCodePoints(0, chunk.sourceStart()),
                    text.offsetByCodePoints(0, chunk.sourceEnd())), chunk.content());
            if (i > 0) {
                assertEquals(5, chunks.get(i - 1).sourceEnd() - chunk.sourceStart());
            }
        }
    }

    @Test
    void verifiesConfigurationAndChunkLimit() {
        assertThrows(IllegalArgumentException.class, () -> new HeadingParagraphChunker(20, 20));
        var chunker = new HeadingParagraphChunker(4, 3);
        assertTrue(chunker.split("   \n", ContentType.TEXT).isEmpty());
        assertThrows(ResponseStatusException.class, () -> chunker.split("字".repeat(1000), ContentType.TEXT));
    }
}
