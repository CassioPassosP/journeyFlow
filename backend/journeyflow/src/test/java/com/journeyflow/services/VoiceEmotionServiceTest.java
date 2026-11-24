package com.journeyflow.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.journeyflow.models.AlertEntity;
import com.journeyflow.models.ChatEntity;
import com.journeyflow.models.EmployeeEntity;
import com.journeyflow.models.ManagerEntity;
import com.journeyflow.models.StoreEntity;
import com.journeyflow.models.VoiceEmotionEntity;
import com.journeyflow.models.enums.AlertDestination;
import com.journeyflow.models.enums.ContentSource;
import com.journeyflow.models.enums.VoiceEmotion;
import com.journeyflow.repositories.AlertRepository;
import com.journeyflow.repositories.ChatRepository;
import com.journeyflow.repositories.EmployeeRepository;
import com.journeyflow.repositories.ManagerRepository;
import com.journeyflow.repositories.StoreRepository;
import com.journeyflow.repositories.VoiceEmotionRepository;

@ExtendWith(MockitoExtension.class)
class VoiceEmotionServiceTest {

    private static final UUID EMPLOYEE_ID = UUID.fromString("f82278c7-954e-4f78-8791-c9440e78c864");
    private static final String EMPLOYEE_EMAIL = "worker@example.test";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"), ZoneOffset.UTC);

    @Mock private VoiceEmotionRepository voiceEmotionRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private ManagerRepository managerRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private AlertRepository alertRepository;

    private VoiceEmotionService service;
    private EmployeeEntity employee;
    private ChatEntity message;
    private StoreEntity store;

    @BeforeEach
    void setUp() {
        service = new VoiceEmotionService(voiceEmotionRepository, chatRepository, employeeRepository,
                managerRepository, storeRepository, alertRepository, CLOCK);
        ReflectionTestUtils.setField(service, "confidenceThreshold", 0.70);
        ReflectionTestUtils.setField(service, "storeOriginalAudio", false);
        ReflectionTestUtils.setField(service, "consentVersion", "2026-11-06-v1");

        store = new StoreEntity();
        store.setId(42L);
        employee = new EmployeeEntity();
        employee.setId(EMPLOYEE_ID);
        employee.setEmail(EMPLOYEE_EMAIL);
        employee.setStore(store);
        employee.setVoiceEmotionConsent(true);
        employee.setVoiceEmotionConsentVersion("2026-11-06-v1");
        message = new ChatEntity();
        message.setEmployee(employee);
        message.setSender(com.journeyflow.models.enums.MessageSender.USER);
        message.setSource(ContentSource.AUDIO);

        when(chatRepository.findById(10L)).thenReturn(Optional.of(message));
        when(employeeRepository.findById(EMPLOYEE_ID)).thenReturn(Optional.of(employee));
        lenient().when(voiceEmotionRepository.saveAndFlush(any(VoiceEmotionEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void lowConfidenceIsStoredAsInconclusiveAndDoesNotCreateAlert() {
        service.recordPrediction(10L, EMPLOYEE_EMAIL,
                new VoiceEmotionPrediction(VoiceEmotion.SAD, 0.69), new byte[] { 1, 2 }, "audio/webm");

        ArgumentCaptor<VoiceEmotionEntity> record = ArgumentCaptor.forClass(VoiceEmotionEntity.class);
        verify(voiceEmotionRepository).saveAndFlush(record.capture());
        assertEquals(VoiceEmotion.INCONCLUSIVE, record.getValue().getEmotion());
        assertEquals(0.69, record.getValue().getConfidence(), 0.0001);
        verify(alertRepository, never()).save(any(AlertEntity.class));
    }

    @Test
    void highConfidenceDistressCreatesOnlyGenericManagerFollowUp() {
        ManagerEntity manager = new ManagerEntity();
        manager.setStore(store);
        when(managerRepository.findFirstByStoreIdAndPositionIgnoreCaseOrderByNameAsc(42L, "MANAGER"))
                .thenReturn(Optional.of(manager));
        when(storeRepository.findById(42L)).thenReturn(Optional.of(store));

        service.recordPrediction(10L, EMPLOYEE_EMAIL,
                new VoiceEmotionPrediction(VoiceEmotion.DISTRESSED, 0.91), new byte[] { 1 }, "audio/webm");

        ArgumentCaptor<AlertEntity> alert = ArgumentCaptor.forClass(AlertEntity.class);
        verify(alertRepository).save(alert.capture());
        assertEquals(AlertDestination.MANAGER, alert.getValue().getDestination());
        assertFalse(alert.getValue().getSubtitle().contains("ANGUSTIADO"));
        assertFalse(alert.getValue().getSuggestion().contains("angústia"));
    }

    @Test
    void revokedConsentDiscardsPrediction() {
        employee.setVoiceEmotionConsent(false);

        service.recordPrediction(10L, EMPLOYEE_EMAIL,
                new VoiceEmotionPrediction(VoiceEmotion.SAD, 0.95), new byte[] { 1 }, "audio/webm");

        verify(voiceEmotionRepository, never()).saveAndFlush(any(VoiceEmotionEntity.class));
        verify(alertRepository, never()).save(any(AlertEntity.class));
    }

    @Test
    void employeeCanDeleteOwnEmotionHistoryAndItsLinkedFollowUpAlerts() {
        when(employeeRepository.findByEmailIgnoreCase(EMPLOYEE_EMAIL)).thenReturn(Optional.of(employee));
        when(voiceEmotionRepository.findIdsByEmployeeId(EMPLOYEE_ID)).thenReturn(List.of(30L, 31L));

        service.deleteOwnHistory(EMPLOYEE_EMAIL);

        verify(alertRepository).deleteByVoiceEmotionId(30L);
        verify(alertRepository).deleteByVoiceEmotionId(31L);
        verify(voiceEmotionRepository).deleteAllByIdInBatch(List.of(30L, 31L));
    }
}
