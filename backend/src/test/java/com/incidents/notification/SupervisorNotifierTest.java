package com.incidents.notification;

import com.incidents.incident.IncidentSubmittedEvent;
import com.incidents.incident.Severity;
import com.incidents.mail.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SupervisorNotifierTest {

    private final EmailService emailService = mock(EmailService.class);
    private final SupervisorNotifier notifier = new SupervisorNotifier(emailService, "http://localhost:5173/");

    private final IncidentSubmittedEvent event = new IncidentSubmittedEvent(14L, "IR-000014", "Side gate padlock cut",
            "Trespassing", "Perimeter Fence", Severity.HIGH, LocalDateTime.of(2026, 12, 18, 9, 30),
            "Jamie Lopez", "Morgan Chen", "mchen@incidents.local");

    @Test
    void emailsTheSupervisorWithASummaryAndALink() {
        notifier.onIncidentSubmitted(event);

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(org.mockito.ArgumentMatchers.eq("mchen@incidents.local"), subject.capture(), body.capture());

        assertThat(subject.getValue()).isEqualTo("New report IR-000014 from Jamie Lopez: Side gate padlock cut");
        assertThat(body.getValue())
                .contains("Hi Morgan Chen,")
                .contains("Jamie Lopez has submitted")
                .contains("Trespassing")
                .contains("Perimeter Fence")
                .contains("High")
                .contains("Dec 18, 2026 at 9:30 AM")
                .contains("http://localhost:5173/reports/14");
    }

    @Test
    void mailFailureIsLoggedNotThrown() {
        doThrow(new RuntimeException("SMTP down")).when(emailService).send(anyString(), anyString(), anyString());

        notifier.onIncidentSubmitted(event); // must not throw
    }
}
