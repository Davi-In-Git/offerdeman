package com.offerdeman.repository;

import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PrestadorRepository extends JpaRepository<Prestador, UUID> {

    Optional<Prestador> findByUsuario(User usuario);

    boolean existsByUsuario(User usuario);

    List<Prestador> findByAtivoTrueAndCategoria(Prestador.Categoria categoria);

    List<Prestador> findByAtivoTrueAndRegiaoAtendimento(Prestador.RegiaoAtendimento regiaoAtendimento);

    List<Prestador> findByAtivoTrueAndCategoriaAndRegiaoAtendimento(Prestador.Categoria categoria, Prestador.RegiaoAtendimento regiaoAtendimento);

    List<Prestador> findByAtivoTrue();
}
