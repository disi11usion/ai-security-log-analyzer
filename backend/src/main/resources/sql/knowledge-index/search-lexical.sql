WITH terms AS (
    SELECT websearch_to_tsquery('english', :disjunction) AS query,
           tsvector_to_array(to_tsvector('english', :terms)) AS lexemes
)
SELECT i.source_id, i.category, d.id AS document_id, d.title, d.source, d.license,
       v.id AS version_id, v.version_number, c.id AS chunk_id, c.heading_path, c.content,
       c.source_start, c.source_end, i.id AS index_id, i.publication_revision,
       NULL::double precision AS distance,
       ts_rank_cd(c.search_vector, terms.query, 1) AS lexical_score,
       cardinality(ARRAY(SELECT unnest(terms.lexemes) INTERSECT
                         SELECT unnest(tsvector_to_array(c.search_vector)))) AS matched_terms
FROM knowledge_chunk c
JOIN knowledge_chunk_embedding e ON c.id = e.chunk_id
JOIN knowledge_index i ON i.id = e.index_id
JOIN knowledge_publication p ON p.index_id = i.id
JOIN knowledge_document d ON d.id = p.document_id
JOIN knowledge_version v ON v.id = i.version_id
CROSS JOIN terms
WHERE p.space_id = :space AND i.status = 'READY' AND d.status = 'CHUNKED'
  AND (:admin OR d.visibility = 'SHARED') AND (:category = '' OR i.category = :category)
  AND c.search_vector @@ terms.query
ORDER BY lexical_score DESC, c.id
LIMIT :limit
