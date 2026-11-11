package com.rajkumarpanda.agents.memory;

import java.util.List;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * One writer per conversation at a time. Without this, two requests for
 * the same conversation duplicate or lose messages: each add() reads the
 * conversation, then deletes and rewrites it.
 */
public class LockingChatMemory implements ChatMemory {

    private final ChatMemory delegate;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    public LockingChatMemory(ChatMemory delegate, JdbcClient jdbc,
            PlatformTransactionManager transactionManager) {
        this.delegate = delegate;
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        transaction.executeWithoutResult(status -> {
            // Held until the transaction ends; the read and the rewrite
            // inside delegate.add(...) join this transaction.
            jdbc.sql("SELECT pg_advisory_xact_lock(hashtext(:id))")
                    .param("id", conversationId)
                    .query()
                    .listOfRows();
            delegate.add(conversationId, messages);
        });
    }

    @Override
    public List<Message> get(String conversationId) {
        return delegate.get(conversationId);
    }

    @Override
    public void clear(String conversationId) {
        delegate.clear(conversationId);
    }
}
