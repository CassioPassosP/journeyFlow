package com.journeyflow.repositories;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.journeyflow.models.VoiceEmotionEntity;

public interface VoiceEmotionRepository extends JpaRepository<VoiceEmotionEntity, Long> {

    @Query("select emotion.id from VoiceEmotionEntity emotion where emotion.createdAt < :cutoff")
    List<Long> findExpiredIds(OffsetDateTime cutoff);

    @Query("select emotion.id from VoiceEmotionEntity emotion where emotion.message.employee.id = :employeeId")
    List<Long> findIdsByEmployeeId(UUID employeeId);
}
