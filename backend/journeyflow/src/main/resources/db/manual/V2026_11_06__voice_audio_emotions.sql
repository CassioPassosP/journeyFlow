ALTER TABLE employee
    ADD COLUMN IF NOT EXISTS voice_emotion_consent BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS voice_emotion_consent_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS voice_emotion_consent_revoked_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS voice_emotion_consent_version VARCHAR(80);

CREATE TABLE IF NOT EXISTS voice_emotions (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL UNIQUE REFERENCES messages(id) ON DELETE CASCADE,
    emotion VARCHAR(32) NOT NULL CHECK (emotion IN (
        'HAPPY', 'SAD', 'DISTRESSED', 'ANGRY', 'NEUTRAL', 'INCONCLUSIVE'
    )),
    confidence NUMERIC(5, 4) NOT NULL CHECK (confidence >= 0 AND confidence <= 1),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    original_audio_content_type VARCHAR(120),
    original_audio BYTEA
);

CREATE INDEX IF NOT EXISTS idx_voice_emotions_created_at
    ON voice_emotions (created_at);

ALTER TABLE alerts
    ADD COLUMN IF NOT EXISTS voice_emotion_id BIGINT
        REFERENCES voice_emotions(id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_alerts_voice_emotion_id
    ON alerts (voice_emotion_id)
    WHERE voice_emotion_id IS NOT NULL;
