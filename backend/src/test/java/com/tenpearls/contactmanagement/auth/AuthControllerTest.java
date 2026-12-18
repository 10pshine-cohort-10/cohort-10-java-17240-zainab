package com.tenpearls.contactmanagement.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenpearls.contactmanagement.security.JwtService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @BeforeEach
    void clearUsers() {
        userRepository.deleteAll();
    }

    @Test
    void signupReturnsToken() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value("jane@example.com"))
                .andExpect(jsonPath("$.data.user.phone").doesNotExist());
    }

    @Test
    void signupRejectsPhoneOnly() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, "+1 (555) 123-4567", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").value("Email is required"));
    }

    @Test
    void signupRejectsMissingEmail() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, null, "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").value("Email is required"));
    }

    @Test
    void signupRejectsInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("not-an-email", null, "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").value("Enter a valid email"));
    }

    @Test
    void signupRejectsDuplicateEmail() throws Exception {
        signup("jane@example.com", null, "password123");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password456")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void signupAcceptsPasswordAt72Utf8Bytes() throws Exception {
        String password = "\u00e9".repeat(36);

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, password).getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isCreated());
    }

    @Test
    void signupRejectsPasswordOver72Utf8Bytes() throws Exception {
        String password = "\u00e9".repeat(37);

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, password).getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.password").value("Password must be at most 72 UTF-8 bytes"));
    }

    @Test
    void loginRejectsPasswordOver72Utf8Bytes() throws Exception {
        String password = "\u00e9".repeat(37);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", password).getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.password").value("Password must be at most 72 UTF-8 bytes"));
    }

    @Test
    void loginRejectsInvalidIdentifier() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("not-an-email-or-phone", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.phoneIdentifier").value("Enter a valid email or phone number"));
    }

    @Test
    void loginRejectsInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example..com", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.emailIdentifier").value("Enter a valid email or phone number"));
    }

    @Test
    void loginReturnsToken() throws Exception {
        signup("jane@example.com", null, "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));
    }

    @Test
    void loginWithLegacyPhoneAccountReturnsToken() throws Exception {
        saveLegacyUser("+15551234567", "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("+1 (555) 123-4567", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.phone").value("+15551234567"));
    }

    @Test
    void loginWithUnnormalizedLegacyPhoneAccountReturnsToken() throws Exception {
        saveLegacyUser("+1 (555) 123-4567", "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("+15551234567", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.phone").value("+15551234567"));
    }

    @Test
    void loginWithEmailIsCaseInsensitive() throws Exception {
        signup("Jane@Example.com", null, "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("JANE@EXAMPLE.COM", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("jane@example.com"));
    }

    @Test
    void loginWithLegacyUppercaseEmailUsesStoredIdentifierInToken() throws Exception {
        saveLegacyUser("Jane@Example.COM", "password123");

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("Jane@Example.COM"))
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = response.path("data").path("token").asText();
        assertThat(jwtService.extractUsername(token)).isEqualTo("Jane@Example.COM");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("Jane@Example.COM"));
    }

    @Test
    void loginRejectsAmbiguousLegacyPhoneAccount() throws Exception {
        saveLegacyUser("+1 (555) 123-4567", "password123");
        saveLegacyUser("+1.555.123.4567", "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("+15551234567", "password123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void bearerTokenForExactLegacyPhoneWorksWithNormalizedDuplicate() throws Exception {
        saveLegacyUser("+1 (555) 123-4567", "password123");
        saveLegacyUser("+1.555.123.4567", "password456");
        String token = jwtService.generateToken("+1 (555) 123-4567");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phone").value("+15551234567"));
    }

    @Test
    void signupRejectsDuplicateLegacyEmailIgnoringCase() throws Exception {
        saveLegacyUser("Jane@Example.COM", "password123");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password456")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void loginAcceptsLegacyEmailField() throws Exception {
        signup("jane@example.com", null, "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJsonWithField("email", "jane@example.com", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void loginAcceptsLegacyPhoneField() throws Exception {
        saveLegacyUser("+15551234567", "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJsonWithField("phone", "+15551234567", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        signup("jane@example.com", null, "password123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void signupRejectsEmailOver255CharactersAfterLowercasing() throws Exception {
        String email = "\u0130".repeat(30) + "a".repeat(4) + "@"
                + "b".repeat(63) + "."
                + "c".repeat(63) + "."
                + "d".repeat(63) + "."
                + "e".repeat(28);

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(email, null, "password123").getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.email").value("Email is too long"));
    }

    @Test
    void loginRejectsIdentifierOver255Characters() throws Exception {
        String identifier = "a".repeat(64) + "@"
                + "b".repeat(63) + "."
                + "c".repeat(63) + "."
                + "d".repeat(63);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(identifier, "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.identifier").value("Email or phone number is too long"));
    }

    @Test
    void protectedEndpointRequiresToken() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void protectedEndpointReturnsCurrentUser() throws Exception {
        String token = signup("jane@example.com", null, "password123");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("jane@example.com"));
    }

    @Test
    void protectedEndpointAcceptsLowercaseBearerScheme() throws Exception {
        String token = signup("jane@example.com", null, "password123");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("jane@example.com"));
    }

    private void saveLegacyUser(String loginIdentifier, String password) {
        userRepository.save(new User("Jane", "Doe", loginIdentifier, passwordEncoder.encode(password)));
    }

    private String signup(String email, String phone, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(email, phone, password)))
                .andExpect(status().isCreated())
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
        return loginJsonWithField("identifier", identifier, password);
    }

    private String loginJsonWithField(String field, String value, String password) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(field, value);
        body.put("password", password);
        return objectMapper.writeValueAsString(body);
    }
}
