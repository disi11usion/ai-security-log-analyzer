SELECT EXISTS (
    SELECT FROM knowledge_publication p
    JOIN knowledge_catalog k ON k.active_space_id=p.space_id
    JOIN knowledge_document d ON d.id=p.document_id
    JOIN knowledge_index i ON i.id=p.index_id
    JOIN knowledge_version v ON v.id=i.version_id
    JOIN knowledge_chunk c ON c.version_id=v.id
    WHERE i.status='READY' AND d.status='CHUNKED' AND d.visibility='SHARED'
      AND i.id=:index AND c.id=:chunk AND i.category<>'CUSTOM'
      AND v.content_hash IN (:approved)
      AND encode(sha256(convert_to(v.content,'UTF8')),'hex')=v.content_hash
      AND substring(v.content FROM c.source_start+1 FOR c.character_count)=c.content
      AND c.content=:content
)
