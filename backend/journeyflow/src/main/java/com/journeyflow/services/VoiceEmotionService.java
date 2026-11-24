package com.journeyflow.services;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.journeyflow.models.AlertEntity;
import com.journeyflow.models.ChatEntity;
import com.journeyflow.models.EmployeeEntity;
import com.journeyflow.models.ManagerEntity;
import com.journeyflow.models.StoreEntity;
import com.journeyflow.models.VoiceEmotionEntity;
import com.journeyflow.models.enums.AlertDestination;
import com.journeyflow.models.enums.AlertUrgency;
import com.journeyflow.models.enums.ContentSource;
import com.journeyflow.models.enums.MessageSender;
import com.journeyflow.models.enums.VoiceEmotion;
import com.journeyflow.repositories.AlertRepository;
import com.journeyflow.repositories.ChatRepository;
import com.journeyflow.repositories.ManagerRepository;
import com.journeyflow.repositories.StoreRepository;
import com.journeyflow.repositories.VoiceEmotionRepository;
import com.journeyflow.repositories.EmployeeRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VoiceEmotionService {

    private final VoiceEmotionRepository voiceEmotionRepository;
    private final ChatRepository chatRepository;
    private final EmployeeRepository employeeRepository;
    private final ManagerRepository managerRepository;
    private final StoreRepository storeRepository;
    private final AlertRepository alertRepository;
    private final Clock clock;

    @Value("${journeyflow.emotion.confidence-threshold:0.70}")
    private double confidenceThreshold;

    @Value("${journeyflow.audio.store-original:false}")
    private boolean storeOriginalAudio;

    @Value("${journeyflow.emotion.consent-version}")
    private String consentVersion;

    @Transactional
    public void recordPrediction(long messageId, String actorEmail, VoiceEmotionPrediction prediction,
                                 byte[] originalAudio, String audioContentType) {
        if (prediction == null) return;
        ChatEntity message = chatRepository.findById(messageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mensagem de áudio não encontrada"));
        if (message.getSender() != MessageSender.USER
                || message.getSource() != ContentSource.AUDIO
                || !message.getEmployee().getEmail().equalsIgnoreCase(actorEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A mensagem não pertence ao colaborador autenticado");
        }

        EmployeeEntity employee = employeeRepository.findById(message.getEmployee().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Colaborador não encontrado"));
        // A revogação pode ocorrer durante a análise; nunca persista o resultado depois dela.
        if (!employee.isVoiceEmotionConsent()
                || !consentVersion.equals(employee.getVoiceEmotionConsentVersion())) return;

        double confidence = Double.isFinite(prediction.confidence())
                ? Math.max(0, Math.min(1, prediction.confidence()))
                : 0;
        VoiceEmotion emotion = confidence < confidenceThreshold
                ? VoiceEmotion.INCONCLUSIVE
                : prediction.emotion();
        if (emotion == null) emotion = VoiceEmotion.INCONCLUSIVE;

        VoiceEmotionEntity record = new VoiceEmotionEntity();
        record.setMessage(message);
        record.setEmotion(emotion);
        record.setConfidence(confidence);
        if (storeOriginalAudio && originalAudio != null) {
            record.setOriginalAudio(originalAudio.clone());
            record.setOriginalAudioContentType(audioContentType);
        }
        VoiceEmotionEntity saved = voiceEmotionRepository.saveAndFlush(record);

        if (confidence >= confidenceThreshold
                && (emotion == VoiceEmotion.SAD || emotion == VoiceEmotion.DISTRESSED)) {
            createHumanFollowUpAlert(employee, saved);
        }
    }

    @Transactional
    public void deleteOwnHistory(String actorEmail) {
        EmployeeEntity employee = employeeRepository.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Este recurso está disponível apenas para colaboradores"));
        List<Long> ids = voiceEmotionRepository.findIdsByEmployeeId(employee.getId());
        if (ids.isEmpty()) return;
        ids.forEach(alertRepository::deleteByVoiceEmotionId);
        voiceEmotionRepository.deleteAllByIdInBatch(ids);
    }

    private void createHumanFollowUpAlert(EmployeeEntity employee, VoiceEmotionEntity signal) {
        Long storeId = employee.getStore().getId();
        Optional<ManagerEntity> recipient = managerRepository
                .findFirstByStoreIdAndPositionIgnoreCaseOrderByNameAsc(storeId, "MANAGER");
        if (recipient.isEmpty()) {
            recipient = managerRepository.findFirstByStoreIdAndPositionIgnoreCaseOrderByNameAsc(storeId, "GERENTE");
        }
        if (recipient.isEmpty()) return;

        StoreEntity store = storeRepository.findById(storeId).orElse(null);
        if (store == null) return;

        AlertEntity alert = new AlertEntity();
        alert.setEmployeeId(employee.getId());
        alert.setStore(store);
        alert.setAssignedTo(recipient.get());
        alert.setDestination(AlertDestination.MANAGER);
        alert.setVoiceEmotion(signal);
        alert.setUrgency(AlertUrgency.ATTENTION);
        alert.setSuggestion("Oferecer uma conversa privada e confirmar com o colaborador se deseja apoio.");
        alert.setAlertDate(LocalDateTime.now(clock));
        alert.setAlertTitle("Sugestão de acompanhamento humano");
        alert.setSubtitle("Indício probabilístico pela voz; validar com o colaborador. Não é diagnóstico nem decisão automática.");
        alertRepository.save(alert);
    }
}
