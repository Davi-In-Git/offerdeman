package com.offerdeman.repository;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.DenunciaConversa;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface DenunciaConversaRepository extends JpaRepository<DenunciaConversa, UUID> {

    List<DenunciaConversa> findAllByOrderByCreatedAtDesc();

    List<DenunciaConversa> findByStatusOrderByCreatedAtDesc(DenunciaConversa.Status status);

    long countByStatusIn(Collection<DenunciaConversa.Status> statuses);

    boolean existsByConversationAndDenuncianteAndStatusIn(
        Conversation conversation, User denunciante, Collection<DenunciaConversa.Status> statuses);

    List<DenunciaConversa> findByConversation(Conversation conversation);

    List<DenunciaConversa> findByDenunciante(User denunciante);

    List<DenunciaConversa> findByDenunciado(User denunciado);
}
