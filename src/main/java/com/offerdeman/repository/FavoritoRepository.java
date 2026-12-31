package com.offerdeman.repository;

import com.offerdeman.model.Favorito;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FavoritoRepository extends JpaRepository<Favorito, UUID> {

    List<Favorito> findByClienteOrderByCreatedAtAsc(User cliente);

    Optional<Favorito> findByClienteAndPrestador(User cliente, Prestador prestador);

    boolean existsByClienteAndPrestador(User cliente, Prestador prestador);

    void deleteByCliente(User cliente);

    void deleteByPrestador(Prestador prestador);
}
