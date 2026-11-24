package com.journeyflow.services;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.journeyflow.repositories.AlertRepository;
import com.journeyflow.repositories.VoiceEmotionRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class VoiceEmotionRetentionJob {

    private final VoiceEmotionRepository voiceEmotionRepository;
    private final AlertRepository alertRepository;
    private final Clock clock;

    @Value("${journeyflow.emotion.retention-days:180}")
    private long retentionDays;

    @Scheduled(cron = "${journeyflow.emotion.cleanup-cron:0 15 3 * * *}")
    @Transactional
    public void deleteExpiredRecords() {
        if (retentionDays <= 0) return;
        OffsetDateTime cutoff = OffsetDateTime.now(clock).minusDays(retentionDays);
        List<Long> expiredIds = voiceEmotionRepository.findExpiredIds(cutoff);
        if (expiredIds.isEmpty()) return;
        expiredIds.forEach(alertRepository::deleteByVoiceEmotionId);
        voiceEmotionRepository.deleteAllByIdInBatch(expiredIds);
    }
}
