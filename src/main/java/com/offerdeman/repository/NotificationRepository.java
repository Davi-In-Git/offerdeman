package com.offerdeman.repository;

import com.offerdeman.model.Notification;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findByUsuarioOrderByCreatedAtDesc(User usuario);

    List<Notification> findByUsuarioAndLidaFalse(User usuario);

    List<Notification> findByUsuarioAndLidaFalseAndLinkIn(User usuario, Collection<String> links);

    @Query("select distinct n.link from Notification n where n.usuario = :usuario and n.lida = false and n.link like :inicio")
    List<String> linksNaoLidosQueComecamCom(@Param("usuario") User usuario, @Param("inicio") String inicio);

    long countByUsuarioAndLidaFalse(User usuario);

    void deleteByUsuario(User usuario);
}
