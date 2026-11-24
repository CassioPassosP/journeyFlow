package com.journeyflow.controllers;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.journeyflow.dto.Chat.VoiceEmotionConsentRequestDto;
import com.journeyflow.dto.Chat.VoiceEmotionConsentResponseDto;
import com.journeyflow.dto.Chat.ChatResponseDto;
import com.journeyflow.services.ChatService;
import com.journeyflow.services.GeminiService;
import com.journeyflow.services.VoiceEmotionConsentService;
import com.journeyflow.services.VoiceEmotionService;
import com.journeyflow.services.VoiceEmotionPrediction;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
public class AudioChatController {

    private static final Logger log = LoggerFactory.getLogger(AudioChatController.class);
    private static final Set<String> AUDIO_TYPES = Set.of(
            "audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg", "audio/mp3", "audio/wav",
            "audio/aac", "audio/m4a", "audio/opus", "audio/flac");

    private final ChatService chatService;
    private final GeminiService geminiService;
    private final VoiceEmotionConsentService consentService;
    private final VoiceEmotionService voiceEmotionService;

    @Value("${journeyflow.audio.max-size-bytes:10485760}")
    private long maxAudioBytes;

    @Value("${journeyflow.audio.max-duration-seconds:120}")
    private int maxDurationSeconds;

    @Value("${journeyflow.emotion.enabled:true}")
    private boolean emotionEnabled;

    @GetMapping("/emotion-consent")
    public VoiceEmotionConsentResponseDto getEmotionConsent(Authentication authentication) {
        return consentService.getConsent(authentication.getName());
    }

    @PatchMapping("/emotion-consent")
    public VoiceEmotionConsentResponseDto updateEmotionConsent(
            @Valid @org.springframework.web.bind.annotation.RequestBody VoiceEmotionConsentRequestDto request,
            Authentication authentication) {
        return consentService.updateConsent(request.consent(), authentication.getName());
    }

    @DeleteMapping("/emotion-history")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteOwnEmotionHistory(Authentication authentication) {
        voiceEmotionService.deleteOwnHistory(authentication.getName());
    }

    /** Reads the request body into bounded memory; no upload file or audio log is created. */
    @PostMapping(path = "/audio", consumes = "audio/*")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
    public ChatResponseDto sendAudio(HttpServletRequest request,
                                     @RequestHeader(name = "Content-Type", required = false) String contentType,
                                     @RequestParam(required = false) Integer durationSeconds,
                                     Authentication authentication) {
        String mimeType = normalizeMimeType(contentType);
        if (!AUDIO_TYPES.contains(mimeType)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Formato de áudio não compatível.");
        }
        if (durationSeconds == null || durationSeconds < 1 || durationSeconds > maxDurationSeconds) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Informe a duração. O áudio deve ter até " + maxDurationSeconds + " segundos.");
        }

        long declaredLength = request.getContentLengthLong();
        if (declaredLength > maxAudioBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "O áudio excede o tamanho permitido.");
        }

        byte[] audio = readAudio(request);
        try {
            if (audio.length == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O áudio enviado está vazio.");
            }
            String actorEmail = authentication.getName();
            boolean analyzeEmotion = emotionEnabled && consentService.hasActiveConsent(actorEmail);
            byte[] emotionAudio = analyzeEmotion ? audio.clone() : null;
            CompletableFuture<Optional<VoiceEmotionPrediction>> emotionAnalysis = analyzeEmotion
                    ? CompletableFuture.supplyAsync(() -> consentService.hasActiveConsent(actorEmail)
                            ? geminiService.analyzeVoiceEmotion(emotionAudio, mimeType)
                            : Optional.empty())
                    : null;
            boolean emotionCleanupAttached = false;
            try {
                Optional<String> transcriptResult = geminiService.transcribeAudio(audio, mimeType);
                if (transcriptResult.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                            "Não foi possível transcrever o áudio agora. Tente novamente.");
                }

                String transcript = transcriptResult.get().trim();
                if (transcript.length() > 500) {
                    throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                            "A transcrição ficou longa demais. Envie um áudio mais curto.");
                }

                ChatService.AudioChatSubmission submission = chatService.createAudioChat(transcript, actorEmail);
                if (emotionAnalysis != null) {
                    emotionAnalysis.whenComplete((predictionResult, error) -> {
                        try {
                            if (error != null) {
                                log.warn("Voice emotion analysis messageId={} bytes={} durationSeconds={} status=ERROR",
                                        submission.messageId(), emotionAudio.length, durationSeconds);
                                return;
                            }
                            predictionResult.ifPresent(prediction -> {
                                try {
                                    voiceEmotionService.recordPrediction(submission.messageId(), actorEmail, prediction,
                                            emotionAudio, mimeType);
                                } catch (RuntimeException ignored) {
                                    log.warn("Voice emotion persistence messageId={} bytes={} durationSeconds={} status=ERROR",
                                            submission.messageId(), emotionAudio.length, durationSeconds);
                                }
                            });
                        } finally {
                            Arrays.fill(emotionAudio, (byte) 0);
                        }
                    });
                    emotionCleanupAttached = true;
                }
                log.info("Áudio processado messageId={} bytes={} durationSeconds={} status=SUCCESS",
                        submission.messageId(), audio.length, durationSeconds);
                return submission.response();
            } finally {
                if (emotionAnalysis != null && !emotionCleanupAttached) {
                    emotionAnalysis.whenComplete((ignored, error) -> Arrays.fill(emotionAudio, (byte) 0));
                }
            }
        } finally {
            Arrays.fill(audio, (byte) 0);
        }
    }

    private byte[] readAudio(HttpServletRequest request) {
        int maximum = (int) Math.min(Integer.MAX_VALUE - 1L, Math.max(1, maxAudioBytes));
        WipingByteArrayOutputStream output = new WipingByteArrayOutputStream(Math.min(maximum, 64 * 1024));
        byte[] buffer = new byte[8192];
        try (InputStream input = request.getInputStream()) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > maximum) {
                    throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                            "O áudio excede o tamanho permitido.");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível ler o áudio enviado.");
        } finally {
            Arrays.fill(buffer, (byte) 0);
            output.wipe();
        }
    }

    private static String normalizeMimeType(String contentType) {
        return contentType == null ? "" : contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
    }

    private static final class WipingByteArrayOutputStream extends ByteArrayOutputStream {
        private WipingByteArrayOutputStream(int initialSize) {
            super(initialSize);
        }

        private void wipe() {
            Arrays.fill(buf, (byte) 0);
            reset();
        }
    }
}
