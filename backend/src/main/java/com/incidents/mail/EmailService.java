package com.incidents.mail;

/** Sends plain-text emails. An interface so tests can swap in a fake and check what was "sent". */
public interface EmailService {

    void send(String to, String subject, String body);
}
