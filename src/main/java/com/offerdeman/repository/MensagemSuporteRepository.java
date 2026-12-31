package com.offerdeman.repository;

import com.offerdeman.model.ChamadoSuporte;
import com.offerdeman.model.MensagemSuporte;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MensagemSuporteRepository extends JpaRepository<MensagemSuporte, UUID> {

    List<MensagemSuporte> findByChamadoOrderByEnviadaEmAsc(ChamadoSuporte chamado);

    long countByChamado(ChamadoSuporte chamado);

    List<MensagemSuporte> findByAutor(User autor);

    void deleteByChamado(ChamadoSuporte chamado);
}
