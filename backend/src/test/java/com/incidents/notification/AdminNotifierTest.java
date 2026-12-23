package com.incidents.notification;

import com.incidents.incident.AdminNotificationEvent;
import com.incidents.incident.AdminNotificationEvent.Reason;
import com.incidents.incident.AdminNotificationEvent.Recipient;
import com.incidents.incident.Severity;
import com.incidents.mail.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AdminNotifierTest {

    private final EmailService emailService = mock(EmailService.class);
    private final AdminNotifier notifier = new AdminNotifier(emailService, "http://localhost:5173");

    private static final List<Recipient> ADMINS = List.of(
            new Recipient("System Administrator", "admin@incidents.local"),
            new Recipient("Second Admin", "admin2@incidents.local"));

    private AdminNotificationEvent event(Reason reason, String author) {
        return new AdminNotificationEvent(reason, 14L, "IR-000014", "Side gate padlock cut", "Trespassing",
                "Perimeter Fence", Severity.HIGH, LocalDateTime.of(2026, 12, 18, 9, 30),
                author, "Morgan Chen", ADMINS);
    }

    @Test
    void supervisorReviewEmailsEveryAdmin() {
        notifier.onAdminNotification(event(Reason.SUPERVISOR_REVIEWED, "Jamie Lopez"));

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("admin@incidents.local"), subject.capture(), body.capture());
        verify(emailService).send(eq("admin2@incidents.local"), anyString(), anyString());

        assertThat(subject.getValue()).isEqualTo("IR-000014 reviewed by Morgan Chen, ready for admin review: Side gate padlock cut");
        assertThat(body.getValue())
                .contains("Hi System Administrator,")
                .contains("Morgan Chen has reviewed a report from Jamie Lopez")
                .contains("Perimeter Fence")
                .contains("http://localhost:5173/reports/14");
    }

    @Test
    void supervisorSubmissionEmailsEveryAdmin() {
        notifier.onAdminNotification(event(Reason.SUBMITTED_BY_SUPERVISOR, "Morgan Chen"));

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("admin2@incidents.local"), subject.capture(), body.capture());

        assertThat(subject.getValue()).isEqualTo("New report IR-000014 from supervisor Morgan Chen: Side gate padlock cut");
        assertThat(body.getValue())
                .contains("Hi Second Admin,")
                .contains("Morgan Chen (supervisor) has submitted a new incident report")
                .contains("http://localhost:5173/reports/14");
    }

    @Test
    void oneFailedEmailDoesNotStopTheOthers() {
        doThrow(new RuntimeException("bad address")).when(emailService)
                .send(eq("admin@incidents.local"), anyString(), anyString());

        notifier.onAdminNotification(event(Reason.SUPERVISOR_REVIEWED, "Jamie Lopez")); // must not throw

        verify(emailService).send(eq("admin2@incidents.local"), anyString(), anyString());
    }
}
