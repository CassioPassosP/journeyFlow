package com.journeyflow.models;

import java.time.OffsetDateTime;

import org.hibernate.annotations.CreationTimestamp;

import com.journeyflow.models.enums.VoiceEmotion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "voice_emotions")
public class VoiceEmotionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false, unique = true)
    @ToString.Exclude
    private ChatEntity message;

    @Enumerated(EnumType.STRING)
    @Column(name = "emotion", nullable = false, length = 32)
    private VoiceEmotion emotion;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "original_audio_content_type", length = 120)
    private String originalAudioContentType;

    @Column(name = "original_audio", columnDefinition = "bytea")
    @ToString.Exclude
    private byte[] originalAudio;
}
