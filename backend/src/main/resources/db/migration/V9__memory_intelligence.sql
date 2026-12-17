-- Memory intelligence metadata. Everything is nullable: unknown metadata must stay unknown.
-- Confidence, verification status and validity status are derived from the stored source,
-- timestamps and conflict analysis instead of being invented at write time.
ALTER TABLE ai_memories ADD COLUMN last_confirmed_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_ai_memories_user_source ON ai_memories(user_id, source);
