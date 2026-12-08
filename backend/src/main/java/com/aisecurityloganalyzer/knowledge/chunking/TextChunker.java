package com.aisecurityloganalyzer.knowledge.chunking;

import com.aisecurityloganalyzer.knowledge.model.Knowledge.ContentType;

import java.util.List;

public interface TextChunker {
    List<Segment> split(String text, ContentType type);
    String strategy();
    int strategyVersion();

    record Segment(String content, List<String> headingPath, int sourceStart, int sourceEnd) {
        public int characterCount() {
            return sourceEnd - sourceStart;
        }
    }
}
