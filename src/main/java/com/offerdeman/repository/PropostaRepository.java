package com.offerdeman.repository;

import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.Proposta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PropostaRepository extends JpaRepository<Proposta, UUID> {

    List<Proposta> findByPedidoOrderByCreatedAtAsc(Pedido pedido);

    List<Proposta> findByPedido(Pedido pedido);

    List<Proposta> findByPedidoAndStatus(Pedido pedido, Proposta.Status status);

    boolean existsByPedidoAndPrestador(Pedido pedido, Prestador prestador);

    Optional<Proposta> findByPedidoAndPrestador(Pedido pedido, Prestador prestador);

    void deleteByPedido(Pedido pedido);

    void deleteByPrestador(Prestador prestador);
}
