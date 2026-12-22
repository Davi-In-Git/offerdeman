package com.offerdeman.repository;

import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, UUID> {

    List<Pedido> findByClienteOrderByCreatedAtDesc(User cliente);

    // histórico de "Minha equipe": pedidos concluídos (com o valor da proposta aceita)
    List<Pedido> findByClienteAndStatusOrderByUpdatedAtDesc(User cliente, Pedido.Status status);

    List<Pedido> findByPrestadorOrderByCreatedAtDesc(Prestador prestador);

    List<Pedido> findByStatus(Pedido.Status status);

    List<Pedido> findByStatusAndCategoria(Pedido.Status status, Prestador.Categoria categoria);

    List<Pedido> findByStatusAndCategoriaAndRegiao(Pedido.Status status, Prestador.Categoria categoria, Prestador.RegiaoAtendimento regiao);
}
