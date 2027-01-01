package com.tenpearls.contactmanagement.auth.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class EmailServiceTest {

    @Test
    void sendsVerificationLinkWhenMailIsConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailService emailService = new EmailService(mailSender, "sender@example.com", "http://localhost:5173");

        emailService.sendVerificationEmail("jane@example.com", "token-123");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly("jane@example.com");
        assertThat(message.getValue().getFrom()).isEqualTo("sender@example.com");
        assertThat(message.getValue().getText()).contains("http://localhost:5173/verify-email?token=token-123");
    }

    @Test
    void rejectsSendingWhenMailIsNotConfigured() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        EmailService emailService = new EmailService(mailSender, "", "http://localhost:5173");

        assertThatThrownBy(() -> emailService.sendVerificationEmail("jane@example.com", "token-123"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Mail is not configured");

        verifyNoInteractions(mailSender);
    }
}
