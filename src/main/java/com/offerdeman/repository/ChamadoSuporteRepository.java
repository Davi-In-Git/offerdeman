package com.offerdeman.repository;

import com.offerdeman.model.ChamadoSuporte;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface ChamadoSuporteRepository extends JpaRepository<ChamadoSuporte, UUID> {

    List<ChamadoSuporte> findAllByOrderByUltimaAtualizacaoDesc();

    List<ChamadoSuporte> findByStatusOrderByUltimaAtualizacaoDesc(ChamadoSuporte.Status status);

    List<ChamadoSuporte> findByUsuarioOrderByUltimaAtualizacaoDesc(User usuario);

    List<ChamadoSuporte> findByEmailSolicitanteIgnoreCaseOrderByUltimaAtualizacaoDesc(String email);

    long countByStatusIn(Collection<ChamadoSuporte.Status> statuses);
}
