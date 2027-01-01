-- V2: approximate nearest-neighbour index for cosine search (duplicate-identity check at enrollment)
CREATE INDEX idx_face_embedding_cosine ON face_embeddings USING hnsw (embedding_vector vector_cosine_ops);
