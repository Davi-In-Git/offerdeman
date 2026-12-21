package com.offerdeman.repository;

import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PrestadorRepository extends JpaRepository<Prestador, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Prestador p where p.id = :id")
    Optional<Prestador> findByIdWithLock(@Param("id") UUID id);

    Optional<Prestador> findByUsuario(User usuario);

    boolean existsByUsuario(User usuario);

    List<Prestador> findByAtivoTrueAndCategoria(Prestador.Categoria categoria);

    List<Prestador> findByAtivoTrue();
}
