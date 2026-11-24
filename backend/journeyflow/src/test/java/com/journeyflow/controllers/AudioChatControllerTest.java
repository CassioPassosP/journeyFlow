package com.journeyflow.controllers;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyLong;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import com.journeyflow.services.ChatService;
import com.journeyflow.services.GeminiService;
import com.journeyflow.services.VoiceEmotionConsentService;
import com.journeyflow.services.VoiceEmotionPrediction;
import com.journeyflow.services.VoiceEmotionService;
import com.journeyflow.models.enums.VoiceEmotion;

@ExtendWith(MockitoExtension.class)
class AudioChatControllerTest {

    private static final String EMAIL = "worker@example.test";

    @Mock private ChatService chatService;
    @Mock private GeminiService geminiService;
    @Mock private VoiceEmotionConsentService consentService;
    @Mock private VoiceEmotionService voiceEmotionService;

    private AudioChatController controller;

    @BeforeEach
    void setUp() {
        controller = new AudioChatController(chatService, geminiService, consentService, voiceEmotionService);
        ReflectionTestUtils.setField(controller, "maxAudioBytes", 1024L);
        ReflectionTestUtils.setField(controller, "maxDurationSeconds", 120);
        ReflectionTestUtils.setField(controller, "emotionEnabled", true);
    }

    @Test
    void audioWithoutEmotionConsentStillTranscribesAndUsesNormalChatPipeline() {
        MockHttpServletRequest request = audioRequest();
        when(consentService.hasActiveConsent(EMAIL)).thenReturn(false);
        when(geminiService.transcribeAudio(any(byte[].class), eq("audio/webm")))
                .thenReturn(Optional.of("Preciso conversar sobre minha jornada."));
        when(chatService.createAudioChat("Preciso conversar sobre minha jornada.", EMAIL))
                .thenReturn(new ChatService.AudioChatSubmission(51L, null));

        assertDoesNotThrow(() -> controller.sendAudio(request, "audio/webm", 7,
                new UsernamePasswordAuthenticationToken(EMAIL, "", List.of())));

        verify(chatService).createAudioChat("Preciso conversar sobre minha jornada.", EMAIL);
        verify(geminiService, never()).analyzeVoiceEmotion(any(byte[].class), any());
        verify(voiceEmotionService, never()).recordPrediction(anyLong(), any(), any(), any(), any());
    }

    @Test
    void consentedEmotionRunsSeparatelyAndIsAssociatedAfterTheChatMessageIsCreated() {
        MockHttpServletRequest request = audioRequest();
        VoiceEmotionPrediction prediction = new VoiceEmotionPrediction(VoiceEmotion.SAD, 0.82);
        when(consentService.hasActiveConsent(EMAIL)).thenReturn(true);
        when(geminiService.transcribeAudio(any(byte[].class), eq("audio/webm")))
                .thenReturn(Optional.of("Estou desanimado."));
        when(geminiService.analyzeVoiceEmotion(any(byte[].class), eq("audio/webm")))
                .thenReturn(Optional.of(prediction));
        when(chatService.createAudioChat("Estou desanimado.", EMAIL))
                .thenReturn(new ChatService.AudioChatSubmission(52L, null));

        assertDoesNotThrow(() -> controller.sendAudio(request, "audio/webm", 5,
                new UsernamePasswordAuthenticationToken(EMAIL, "", List.of())));

        verify(geminiService, timeout(1000)).analyzeVoiceEmotion(any(byte[].class), eq("audio/webm"));
        verify(voiceEmotionService, timeout(1000)).recordPrediction(
                eq(52L), eq(EMAIL), eq(prediction), any(byte[].class), eq("audio/webm"));
    }

    private static MockHttpServletRequest audioRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("audio/webm");
        request.setContent(new byte[] { 1, 2, 3, 4 });
        return request;
    }
}
