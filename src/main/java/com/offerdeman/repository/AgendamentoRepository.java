package com.offerdeman.repository;

import com.offerdeman.model.Agendamento;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface AgendamentoRepository extends JpaRepository<Agendamento, UUID> {

    List<Agendamento> findByPrestadorAndDataAndStatusNot(Prestador prestador, LocalDate data, Agendamento.Status status);

    List<Agendamento> findByClienteOrderByDataAscHoraInicioAsc(User cliente);

    List<Agendamento> findByPrestadorOrderByDataAscHoraInicioAsc(Prestador prestador);

    List<Agendamento> findByPrestadorAndDataBetweenAndStatusNot(Prestador prestador, LocalDate inicio, LocalDate fim, Agendamento.Status status);
}
