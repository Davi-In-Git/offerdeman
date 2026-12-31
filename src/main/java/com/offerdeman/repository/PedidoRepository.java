package com.offerdeman.repository;

import com.offerdeman.model.Pedido;
import com.offerdeman.model.Prestador;
import com.offerdeman.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id")
    Optional<Pedido> findByIdWithLock(@Param("id") UUID id);

    List<Pedido> findByClienteOrderByCreatedAtDesc(User cliente);

    // histórico de "Minha equipe": pedidos concluídos (com o valor da proposta aceita)
    List<Pedido> findByClienteAndStatusOrderByUpdatedAtDesc(User cliente, Pedido.Status status);

    List<Pedido> findByPrestadorOrderByCreatedAtDesc(Prestador prestador);

    List<Pedido> findByStatus(Pedido.Status status);

    List<Pedido> findByStatusAndCategoria(Pedido.Status status, Prestador.Categoria categoria);

    List<Pedido> findByStatusAndCategoriaAndRegiao(Pedido.Status status, Prestador.Categoria categoria, Prestador.RegiaoAtendimento regiao);

    List<Pedido> findByPrestadorAndStatusOrderByUpdatedAtDesc(Prestador prestador, Pedido.Status status);

    List<Pedido> findByCliente(User cliente);

    List<Pedido> findByPrestador(Prestador prestador);
}
