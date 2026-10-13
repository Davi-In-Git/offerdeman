package com.offerdeman.repository;

import com.offerdeman.model.Notification;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findByUsuarioOrderByCreatedAtDesc(User usuario);

    List<Notification> findByUsuarioAndLidaFalse(User usuario);

    long countByUsuarioAndLidaFalse(User usuario);

    void deleteByUsuario(User usuario);
}
