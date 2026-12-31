package com.offerdeman.repository;

import com.offerdeman.model.SessaoDispositivo;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface SessaoDispositivoRepository extends JpaRepository<SessaoDispositivo, UUID> {

    List<SessaoDispositivo> findByUsuarioOrderByUltimoAcessoDesc(User usuario);

    List<SessaoDispositivo> findByUsuarioAndAparelhoIdAndEncerradaEmIsNull(User usuario, UUID aparelhoId);

    void deleteByUsuario(User usuario);

    void deleteByUsuarioAndAparelhoId(User usuario, UUID aparelhoId);

    void deleteByUltimoAcessoBefore(Instant limite);
}
