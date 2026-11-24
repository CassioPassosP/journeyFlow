package com.journeyflow.services;

import com.journeyflow.models.enums.VoiceEmotion;

public record VoiceEmotionPrediction(VoiceEmotion emotion, double confidence) {}
