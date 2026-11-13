package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * A fake embedding model for tests: each word adds 1 to one of 1024
 * positions. Texts that share words get similar vectors. Deterministic,
 * offline and instant; it understands no meaning at all. A copy of the
 * one in opspilot-knowledge's tests.
 */
public class WordHashEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 1024;

    private volatile boolean failing;

    /** Makes every following call fail, like a model that is down. */
    public void fail(boolean failing) {
        this.failing = failing;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        if (failing) {
            throw new IllegalStateException("Embedding model unavailable");
        }
        List<Embedding> embeddings = new ArrayList<>();
        for (String text : request.getInstructions()) {
            embeddings.add(new Embedding(vector(text), embeddings.size()));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    static float[] vector(String text) {
        float[] vector = new float[DIMENSIONS];
        for (String word : text.toLowerCase(Locale.ROOT).split("\\W+")) {
            if (word.length() > 2) {
                vector[Math.floorMod(word.hashCode(), DIMENSIONS)] += 1;
            }
        }
        double length = 0;
        for (float value : vector) {
            length += value * value;
        }
        length = Math.sqrt(length);
        for (int i = 0; i < vector.length && length > 0; i++) {
            vector[i] /= (float) length;
        }
        return vector;
    }
}
