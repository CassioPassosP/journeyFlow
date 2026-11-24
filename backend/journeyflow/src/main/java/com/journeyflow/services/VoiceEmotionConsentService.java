package com.journeyflow.services;

import java.time.Clock;
import java.time.OffsetDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.journeyflow.dto.Chat.VoiceEmotionConsentResponseDto;
import com.journeyflow.models.EmployeeEntity;
import com.journeyflow.repositories.EmployeeRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VoiceEmotionConsentService {

    private final EmployeeRepository employeeRepository;
    private final Clock clock;

    @Value("${journeyflow.emotion.consent-version}")
    private String consentVersion;

    @Transactional(readOnly = true)
    public VoiceEmotionConsentResponseDto getConsent(String actorEmail) {
        return response(findActorEmployee(actorEmail));
    }

    @Transactional
    public VoiceEmotionConsentResponseDto updateConsent(boolean consent, String actorEmail) {
        EmployeeEntity employee = findActorEmployee(actorEmail);
        if (consent && !hasCurrentConsent(employee)) {
            employee.setVoiceEmotionConsent(true);
            employee.setVoiceEmotionConsentAt(OffsetDateTime.now(clock));
            employee.setVoiceEmotionConsentRevokedAt(null);
            employee.setVoiceEmotionConsentVersion(consentVersion);
        } else if (!consent && employee.isVoiceEmotionConsent()) {
            employee.setVoiceEmotionConsent(false);
            employee.setVoiceEmotionConsentRevokedAt(OffsetDateTime.now(clock));
        }
        return response(employee);
    }

    @Transactional(readOnly = true)
    public boolean hasActiveConsent(String actorEmail) {
        return hasCurrentConsent(findActorEmployee(actorEmail));
    }

    private EmployeeEntity findActorEmployee(String actorEmail) {
        EmployeeEntity employee = employeeRepository.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Este recurso está disponível apenas para colaboradores"));
        return employee;
    }

    private boolean hasCurrentConsent(EmployeeEntity employee) {
        return employee.isVoiceEmotionConsent()
                && consentVersion.equals(employee.getVoiceEmotionConsentVersion());
    }

    private VoiceEmotionConsentResponseDto response(EmployeeEntity employee) {
        return new VoiceEmotionConsentResponseDto(
                hasCurrentConsent(employee),
                employee.getVoiceEmotionConsentAt(),
                employee.getVoiceEmotionConsentRevokedAt(),
                consentVersion);
    }
}
