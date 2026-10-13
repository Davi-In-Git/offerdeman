package com.offerdeman.repository;

import com.offerdeman.model.DisponibilidadePrestador;
import com.offerdeman.model.Prestador;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DisponibilidadePrestadorRepository extends JpaRepository<DisponibilidadePrestador, UUID> {

    List<DisponibilidadePrestador> findByPrestadorOrderByDiaSemanaAscHoraInicioAsc(Prestador prestador);

    List<DisponibilidadePrestador> findByPrestadorAndDiaSemanaIn(Prestador prestador, List<Integer> diasSemana);

    void deleteByPrestador(Prestador prestador);
}
