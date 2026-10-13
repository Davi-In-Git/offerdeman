package com.offerdeman.repository;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByClienteAndPrestador(User cliente, Prestador prestador);

    List<Conversation> findByClienteOrderByUpdatedAtDesc(User cliente);

    List<Conversation> findByPrestadorUsuarioOrderByUpdatedAtDesc(User prestador);

    List<Conversation> findByPrestador(Prestador prestador);
}
