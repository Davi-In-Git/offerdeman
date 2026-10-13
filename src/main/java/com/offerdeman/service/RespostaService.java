package com.offerdeman.service;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import com.offerdeman.model.Prestador;
import com.offerdeman.repository.ConversationRepository;
import com.offerdeman.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RespostaService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    @Transactional(readOnly = true)
    public Integer calcularTempoMedioMinutos(Prestador prestador) {
        List<Conversation> conversas = conversationRepository.findByPrestador(prestador);
        List<Long> tempos = new ArrayList<>();

        for (Conversation c : conversas) {
            LocalDateTime ultimaMensagemCliente = null;
            for (Message m : messageRepository.findByConversationOrderByTimestampAsc(c)) {
                if (m.getSender().getId().equals(c.getCliente().getId())) {
                    ultimaMensagemCliente = m.getTimestamp();
                } else if (ultimaMensagemCliente != null) {
                    long minutos = ChronoUnit.MINUTES.between(ultimaMensagemCliente, m.getTimestamp());
                    if (minutos >= 0) {
                        tempos.add(minutos);
                    }
                    ultimaMensagemCliente = null;
                }
            }
        }

        if (tempos.isEmpty()) {
            return null;
        }
        long soma = tempos.stream().mapToLong(Long::longValue).sum();
        return (int) Math.round((double) soma / tempos.size());
    }
}
