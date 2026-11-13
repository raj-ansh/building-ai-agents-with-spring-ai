package com.rajkumarpanda.agents.knowledge;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads a policy PDF, splits it, embeds the chunks and stores them. */
@Service
public class PolicyIngestion {

    private static final Logger log =
            LoggerFactory.getLogger(PolicyIngestion.class);

    /** PDF text keeps the page layout: runs of spaces, indents. */
    private static final PdfDocumentReaderConfig PLAIN_TEXT =
            PdfDocumentReaderConfig.builder()
                    .withPageExtractedTextFormatter(ExtractedTextFormatter
                            .builder().withLeftAlignment(true).build())
                    .build();

    private final VectorStore vectorStore;
    private final TextSplitter splitter;
    private final ResourceLoader resources;

    public PolicyIngestion(VectorStore vectorStore, TextSplitter splitter,
            ResourceLoader resources) {
        this.vectorStore = vectorStore;
        this.splitter = splitter;
        this.resources = resources;
    }

    /** One transaction: readers see the old chunks or the new ones. */
    @Transactional
    public int ingest(Policy policy) {
        Resource pdf = resources.getResource(
                "classpath:policies/" + policy.file());
        List<Document> pages =
                new PagePdfDocumentReader(pdf, PLAIN_TEXT).get();
        List<Document> chunks = splitter.apply(pages);
        for (Document chunk : chunks) {
            chunk.getMetadata().put("source", policy.file());
            chunk.getMetadata().put("audience", policy.audience());
        }
        // Running this twice must replace the chunks, not add copies.
        vectorStore.delete(new FilterExpressionBuilder()
                .eq("source", policy.file()).build());
        vectorStore.add(chunks);
        log.info("Ingested {}: {} pages, {} chunks", policy.file(),
                pages.size(), chunks.size());
        return chunks.size();
    }

    /** Calls ingest(...) directly, so it needs its own transaction. */
    @Transactional
    public int ingestAll() {
        return Policy.ALL.stream().mapToInt(this::ingest).sum();
    }
}
