package com.incidents.user;

import com.incidents.mail.EmailService;
import com.incidents.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Disabling accounts, changing roles, reset links, changing passwords and the first-login password change. */
class AccountManagementIntegrationTest extends IntegrationTestSupport {

    @MockitoBean private EmailService emailService;

    // --- enable / disable ---

    @Test
    void disabledUsersCannotSignInOrUseExistingLogins() throws Exception {
        String off2Token = bearer("off2");

        perform(put("/api/users/" + off2.getId() + "/active"), "admin", Map.of("active", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "off2", "password", PASSWORD))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", off2Token))
                .andExpect(status().isUnauthorized());

        perform(put("/api/users/" + off2.getId() + "/active"), "admin", Map.of("active", true))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void adminCannotDisableThemselvesOrTheLastAdmin() throws Exception {
        Long adminId = userRepository.findByUsername("admin").orElseThrow().getId();
        perform(put("/api/users/" + adminId + "/active"), "admin", Map.of("active", false))
                .andExpect(status().isConflict());

        // a second admin also can't disable the only *other* active admin once it's the last one
        User admin2 = user("admin2", Role.ADMIN);
        perform(put("/api/users/" + adminId + "/active"), "admin2", Map.of("active", false))
                .andExpect(status().isOk());
        perform(put("/api/users/" + admin2.getId() + "/active"), "admin2", Map.of("active", false))
                .andExpect(status().isConflict()); // can't disable self anyway
    }

    @Test
    void supervisorWithOfficersCannotBeDisabledOrDemoted() throws Exception {
        perform(put("/api/users/" + sup1.getId() + "/active"), "admin", Map.of("active", false))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("supervises 2 officers")));
        perform(put("/api/users/" + sup1.getId() + "/role"), "admin", Map.of("role", "OFFICER"))
                .andExpect(status().isConflict());

        // once the officers are moved, it's allowed
        perform(put("/api/users/" + off1.getId() + "/supervisor"), "admin", mapOf("supervisorId", null)).andExpect(status().isOk());
        perform(put("/api/users/" + off2.getId() + "/supervisor"), "admin", mapOf("supervisorId", null)).andExpect(status().isOk());
        perform(put("/api/users/" + sup1.getId() + "/active"), "admin", Map.of("active", false))
                .andExpect(status().isOk());
    }

    // --- roles ---

    @Test
    void promotingAnOfficerClearsTheirSupervisor() throws Exception {
        perform(put("/api/users/" + off1.getId() + "/role"), "admin", Map.of("role", "SUPERVISOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SUPERVISOR"))
                .andExpect(jsonPath("$.supervisor").isEmpty());
    }

    @Test
    void adminsCannotChangeTheirOwnRole() throws Exception {
        Long adminId = userRepository.findByUsername("admin").orElseThrow().getId();
        perform(put("/api/users/" + adminId + "/role"), "admin", Map.of("role", "OFFICER"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsManageAccounts() throws Exception {
        perform(put("/api/users/" + off1.getId() + "/active"), "sup1", Map.of("active", false))
                .andExpect(status().isForbidden());
        perform(put("/api/users/" + off1.getId() + "/role"), "sup1", Map.of("role", "ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    void supervisorsCanListAssignableUsers() throws Exception {
        off2.setActive(false);
        userRepository.save(off2);
        perform(get("/api/users/assignable"), "sup1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username=='off1')]").exists())
                .andExpect(jsonPath("$[?(@.username=='off2')]").doesNotExist());
        perform(get("/api/users/assignable"), "off1").andExpect(status().isForbidden());
    }

    // --- reset links ---

    @Test
    void adminCanEmailAResetLink() throws Exception {
        perform(post("/api/users/" + off1.getId() + "/password-reset"), "admin")
                .andExpect(status().isAccepted());
        verify(emailService).send(eq("off1@incidents.local"), anyString(), anyString());
    }

    @Test
    void resetLinkFailureIsReportedToTheAdmin() throws Exception {
        doThrow(new MailSendException("down")).when(emailService).send(anyString(), anyString(), anyString());
        perform(post("/api/users/" + off1.getId() + "/password-reset"), "admin")
                .andExpect(status().isConflict());
    }

    // --- changing passwords ---

    @Test
    void usersChangeTheirOwnPassword() throws Exception {
        perform(post("/api/auth/change-password"), "off1", Map.of("currentPassword", "wrong", "newPassword", "a-new-password-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        perform(post("/api/auth/change-password"), "off1", Map.of("currentPassword", PASSWORD, "newPassword", PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());
        perform(post("/api/auth/change-password"), "off1", Map.of("currentPassword", PASSWORD, "newPassword", "a-new-password-1"))
                .andExpect(status().isOk());

        bearer("off1", "a-new-password-1"); // signs in with the new one
    }

    @Test
    void newAccountsMustChangeTheTemporaryPasswordFirst() throws Exception {
        perform(post("/api/auth/register"), "admin", mapOf("username", "newbie", "email", "newbie@incidents.local",
                "password", "temporary-123", "fullName", "New Person", "role", "OFFICER", "supervisorId", sup1.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        String token = bearer("newbie", "temporary-123");
        mockMvc.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));
        mockMvc.perform(get("/api/incidents/mine").header("Authorization", token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        mockMvc.perform(post("/api/auth/change-password").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "temporary-123", "newPassword", "my-own-password-9"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        // the same token works everywhere now (the flag is checked on every request)
        mockMvc.perform(get("/api/incidents/mine").header("Authorization", token))
                .andExpect(status().isOk());
    }
}
