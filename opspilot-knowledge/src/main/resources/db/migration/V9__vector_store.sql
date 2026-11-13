-- Spring AI's PgVectorStore table, owned by Flyway. The vector size must
-- match the embedding model: mxbai-embed-large returns 1024 numbers.
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE vector_store (
    id        UUID PRIMARY KEY,
    content   TEXT,
    metadata  JSON,
    embedding VECTOR(1024)
);

-- Approximate nearest-neighbour index for cosine distance.
CREATE INDEX spring_ai_vector_index ON vector_store
    USING hnsw (embedding vector_cosine_ops);
