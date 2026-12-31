package com.offerdeman.repository;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import com.offerdeman.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByConversationOrderByTimestampAsc(Conversation conversation);

    void deleteByConversation(Conversation conversation);

    void deleteBySender(User sender);

    long countByConversation(Conversation conversation);

    Optional<Message> findFirstByConversationOrderByTimestampDesc(Conversation conversation);

    long countByAlertaIsNotNull();
}
