package com.offerdeman.repository;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.User;
import com.offerdeman.model.VideoCall;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VideoCallRepository extends JpaRepository<VideoCall, UUID> {

    Optional<VideoCall> findByRoomId(String roomId);

    Optional<VideoCall> findFirstByAgendamentoAndStatusOrderByCreatedAtDesc(Agendamento agendamento, VideoCall.Status status);

    List<VideoCall> findByAgendamentoOrderByCreatedAtDesc(Agendamento agendamento);

    List<VideoCall> findByCreatedByOrderByCreatedAtDesc(User createdBy);

    void deleteByCreatedBy(User createdBy);

    void deleteByAgendamento(Agendamento agendamento);
}
