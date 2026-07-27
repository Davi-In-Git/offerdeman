package com.offerdeman.repository;

import com.offerdeman.model.Conversation;
import com.offerdeman.model.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByConversationOrderByTimestampAsc(Conversation conversation);

    void deleteByConversation(Conversation conversation);
}
