package com.reuseloop.service;

import com.reuseloop.model.EmailOutboxMessage;

/** Boundary for a transactional e-mail provider. */
public interface TransactionalEmailSender {

    boolean isConfigured();

    void send(EmailOutboxMessage message);
}
