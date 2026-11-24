package com.journeyflow.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.journeyflow.models.EmployeeEntity;
import com.journeyflow.repositories.EmployeeRepository;

@ExtendWith(MockitoExtension.class)
class VoiceEmotionConsentServiceTest {

    @Mock private EmployeeRepository employeeRepository;

    private VoiceEmotionConsentService service;
    private EmployeeEntity employee;

    @BeforeEach
    void setUp() {
        service = new VoiceEmotionConsentService(employeeRepository,
                Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "consentVersion", "2026-11-06-v1");
        employee = new EmployeeEntity();
        employee.setEmail("worker@example.test");
        when(employeeRepository.findByEmailIgnoreCase("worker@example.test")).thenReturn(Optional.of(employee));
    }

    @Test
    void acceptanceStoresVersionAndRevocationTime() {
        var accepted = service.updateConsent(true, "worker@example.test");

        assertTrue(accepted.consent());
        assertEquals("2026-11-06-v1", accepted.textVersion());
        assertEquals(OffsetDateTime.parse("2026-11-06T12:00Z"), accepted.acceptedAt());
        assertTrue(service.hasActiveConsent("worker@example.test"));

        var revoked = service.updateConsent(false, "worker@example.test");
        assertFalse(revoked.consent());
        assertEquals(OffsetDateTime.parse("2026-11-06T12:00Z"), revoked.revokedAt());
        assertFalse(service.hasActiveConsent("worker@example.test"));
    }

    @Test
    void consentFromAnOlderNoticeVersionMustBeRenewed() {
        employee.setVoiceEmotionConsent(true);
        employee.setVoiceEmotionConsentAt(OffsetDateTime.parse("2026-11-05T12:00Z"));
        employee.setVoiceEmotionConsentVersion("old-version");

        assertFalse(service.hasActiveConsent("worker@example.test"));
        var refreshed = service.updateConsent(true, "worker@example.test");
        assertTrue(refreshed.consent());
        assertEquals("2026-11-06-v1", refreshed.textVersion());
        assertEquals(OffsetDateTime.parse("2026-11-06T12:00Z"), refreshed.acceptedAt());
    }
}
