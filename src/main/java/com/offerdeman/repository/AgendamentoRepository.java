package com.offerdeman.repository;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AgendamentoRepository extends JpaRepository<Agendamento, UUID> {

    List<Agendamento> findByPrestadorAndDataAndStatusNot(Prestador prestador, LocalDate data, Agendamento.Status status);

    List<Agendamento> findByClienteOrderByDataAscHoraInicioAsc(User cliente);

    List<Agendamento> findByClienteAndStatusAndDataGreaterThanEqualOrderByDataDescHoraInicioDesc(
        User cliente, Agendamento.Status status, LocalDate desde);

    List<Agendamento> findByPrestadorOrderByDataAscHoraInicioAsc(Prestador prestador);

    List<Agendamento> findByPrestadorAndDataBetweenAndStatusNot(Prestador prestador, LocalDate inicio, LocalDate fim, Agendamento.Status status);

    // "Minha equipe": serviços concluídos do cliente (histórico) e o último com um profissional
    List<Agendamento> findByClienteAndStatusOrderByDataDescHoraInicioDesc(User cliente, Agendamento.Status status);

    Optional<Agendamento> findFirstByClienteAndPrestadorAndStatusOrderByDataDescHoraInicioDesc(
        User cliente, Prestador prestador, Agendamento.Status status);

    // candidatos ao lembrete da véspera
    List<Agendamento> findByDataBetweenAndStatusIn(LocalDate inicio, LocalDate fim, Collection<Agendamento.Status> status);

    // "Compareceu a X de Y serviços": Y = serviços com registro (concluído ou falta), X = os em que compareceu
    long countByPrestadorAndPrestadorCompareceuTrue(Prestador prestador);

    long countByPrestadorAndPrestadorCompareceuNotNull(Prestador prestador);

    long countByClienteAndClienteCompareceuTrue(User cliente);

    long countByClienteAndClienteCompareceuNotNull(User cliente);

    // agendamentos em aberto de um cliente com um profissional (limite contra lotar a agenda dele)
    long countByClienteAndPrestadorAndStatusIn(User cliente, Prestador prestador, Collection<Agendamento.Status> status);

    List<Agendamento> findByPrestadorAndStatusOrderByDataDescHoraInicioDesc(Prestador prestador, Agendamento.Status status);

    List<Agendamento> findByCliente(User cliente);

    List<Agendamento> findByPrestador(Prestador prestador);
}
