package com.journeyflow.dto.Chat;

import java.time.OffsetDateTime;

public record VoiceEmotionConsentResponseDto(
        boolean consent,
        OffsetDateTime acceptedAt,
        OffsetDateTime revokedAt,
        String textVersion
) {}
