package com.journeyflow.dto.Chat;

import jakarta.validation.constraints.NotNull;

public record VoiceEmotionConsentRequestDto(@NotNull Boolean consent) {}
