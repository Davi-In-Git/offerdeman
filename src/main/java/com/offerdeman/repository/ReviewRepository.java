package com.offerdeman.repository;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Review;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReviewRepository extends JpaRepository<Review, UUID> {

    List<Review> findByPrestadorOrderByCreatedAtDesc(Prestador prestador);

    boolean existsByAgendamento(Agendamento agendamento);

    Optional<Review> findByAgendamento(Agendamento agendamento);

    void deleteByCliente(User cliente);

    void deleteByPrestador(Prestador prestador);

    void deleteByAgendamento(Agendamento agendamento);
}
