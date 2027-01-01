package com.tenpearls.contactmanagement.user.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearUsers() {
        userRepository.deleteAll();
    }

    @Test
    void changePasswordUpdatesLoginCredentials() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "newPassword123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Password changed"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "newPassword123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPassword() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("wrong-password", "newPassword123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isOk());
    }

    @Test
    void changePasswordRejectsReusingCurrentPassword() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("New password must be different from the current password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isOk());
    }

    @Test
    void changePasswordRejectsShortNewPassword() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.newPassword").value("New password must be at least 8 characters"));
    }

    @Test
    void changePasswordRejectsMissingFields() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.currentPassword").value("Current password is required"))
                .andExpect(jsonPath("$.data.newPassword").value("New password is required"));
    }

    @Test
    void changePasswordRejectsBlankNewPassword() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "        ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.newPassword").value("New password is required"));
    }

    @Test
    void changePasswordRejectsCurrentPasswordOver72Utf8Bytes() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");
        String currentPassword = "\u00e9".repeat(37);

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson(currentPassword, "newPassword123")
                                .getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.currentPassword")
                        .value("Current password must be at most 72 UTF-8 bytes"));
    }

    @Test
    void changePasswordRejectsPasswordOver72Utf8Bytes() throws Exception {
        String token = signupAndGetToken("jane@example.com", null, "password123");
        String newPassword = "\u00e9".repeat(37);

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", newPassword)
                                .getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.newPassword")
                        .value("New password must be at most 72 UTF-8 bytes"));
    }

    @Test
    void changePasswordOnlyAffectsAuthenticatedUser() throws Exception {
        String janeToken = signupAndGetToken("jane@example.com", null, "password123");
        signupAndGetToken("john@example.com", null, "password123");

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + janeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "newPassword123")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("john@example.com", "password123")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "newPassword123")))
                .andExpect(status().isOk());
    }

    @Test
    void changePasswordRequiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "newPassword123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void changePasswordWorksForPhoneAccount() throws Exception {
        userRepository.saveAndFlush(new User(
                "Jane",
                "Doe",
                "+15551234567",
                passwordEncoder.encode("password123")
        ));

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("+15551234567", "password123")))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginResponse = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginResponse.path("data").path("token").asText();

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordJson("password123", "newPassword123")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("+15551234567", "newPassword123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.phone").value("+15551234567"));
    }

    private String signupAndGetToken(String email, String phone, String password) throws Exception {
        String identifier = email != null ? email : phone;
        userRepository.saveAndFlush(new User(
                "Jane",
                "Doe",
                identifier,
                passwordEncoder.encode(password)
        ));

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(identifier, password)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.path("data").path("token").asText();
    }

    private String signupJson(String email, String phone, String password) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", "Jane");
        body.put("lastName", "Doe");
        if (email != null) {
            body.put("email", email);
        }
        if (phone != null) {
            body.put("phone", phone);
        }
        body.put("password", password);
        return objectMapper.writeValueAsString(body);
    }

    private String loginJson(String identifier, String password) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("identifier", identifier);
        body.put("password", password);
        return objectMapper.writeValueAsString(body);
    }

    private String changePasswordJson(String currentPassword, String newPassword) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPassword", currentPassword);
        body.put("newPassword", newPassword);
        return objectMapper.writeValueAsString(body);
    }
}
