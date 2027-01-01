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
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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

    @MockBean
    private JavaMailSender mailSender;

    @BeforeEach
    void clearUsers() {
        userRepository.deleteAll();
    }

    @Test
    void signupWithPhoneReturnsToken() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, "+1 (555) 123-4567", "password123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.phone").value("+15551234567"))
                .andExpect(jsonPath("$.data.user.email").doesNotExist());
    }

    @Test
    void signupRejectsBothEmailAndPhone() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", "+1 (555) 123-4567", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Provide either an email or a phone number, not both"));
    }

    @Test
    void signupRejectsMissingEmailAndPhone() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, null, "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email or phone number is required"));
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
    void signupRejectsInvalidPhone() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, "not-a-phone", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.phone").value("Enter a valid phone number"));
    }

    @Test
    void signupRejectsDuplicateEmail() throws Exception {
        signupRequest("jane@example.com", null, "password123");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password456")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Email is already registered"));
    }

    @Test
    void signupRejectsDuplicatePhone() throws Exception {
        signupRequest(null, "+1 (555) 123-4567", "password123");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(null, "+15551234567", "password456")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Phone number is already registered"));
    }

    @Test
    void emailSignupRequiresVerificationBeforeLogin() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());

        User saved = userRepository.findByLoginIdentifier("jane@example.com").orElseThrow();
        assertThat(saved.isEmailVerified()).isFalse();
        assertThat(saved.getVerificationToken()).isNotBlank();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Email is not verified"));

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyEmailJson(saved.getVerificationToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified"));

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyEmailJson(saved.getVerificationToken())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid verification token"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("jane@example.com", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void resendVerificationReplacesToken() throws Exception {
        signupRequest("jane@example.com", null, "password123");
        String oldToken = userRepository.findByLoginIdentifier("jane@example.com")
                .orElseThrow()
                .getVerificationToken();

        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendVerificationJson("jane@example.com")))
                .andExpect(status().isOk());

        User refreshed = userRepository.findByLoginIdentifier("jane@example.com").orElseThrow();
        assertThat(refreshed.getVerificationToken()).isNotBlank().isNotEqualTo(oldToken);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyEmailJson(refreshed.getVerificationToken())))
                .andExpect(status().isOk());
    }

    @Test
    void emailSignupRollsBackWhenVerificationEmailFails() throws Exception {
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("jane@example.com", null, "password123")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong"));

        assertThat(userRepository.findByLoginIdentifier("jane@example.com")).isEmpty();
    }

    @Test
    void resendVerificationKeepsPreviousTokenWhenEmailFails() throws Exception {
        signupRequest("jane@example.com", null, "password123");
        String oldToken = userRepository.findByLoginIdentifier("jane@example.com")
                .orElseThrow()
                .getVerificationToken();

        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendVerificationJson("jane@example.com")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong"));

        User reloaded = userRepository.findByLoginIdentifier("jane@example.com").orElseThrow();
        assertThat(reloaded.getVerificationToken()).isEqualTo(oldToken);
    }

    @Test
    void verifyEmailRejectsExpiredToken() throws Exception {
        User user = new User("Jane", "Doe", "jane@example.com", passwordEncoder.encode("password123"), false);
        user.startEmailVerification("expired-token", java.time.Instant.now().minusSeconds(60));
        userRepository.saveAndFlush(user);

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyEmailJson("expired-token")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Verification token has expired"));
    }

    @Test
    void logoutRevokesExistingTokens() throws Exception {
        String token = signupPhoneAndGetToken("+15551234567", "password123");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out"));

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());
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
        saveVerifiedEmailUser("jane@example.com", "password123");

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
        saveVerifiedEmailUser("jane@example.com", "password123");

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
        saveVerifiedEmailUser("jane@example.com", "password123");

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
        saveVerifiedEmailUser("jane@example.com", "password123");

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
        saveVerifiedEmailUser("jane@example.com", "password123");
        String token = loginAndGetToken("jane@example.com", "password123");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("jane@example.com"));
    }

    @Test
    void protectedEndpointAcceptsLowercaseBearerScheme() throws Exception {
        saveVerifiedEmailUser("jane@example.com", "password123");
        String token = loginAndGetToken("jane@example.com", "password123");

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("jane@example.com"));
    }

    private void saveLegacyUser(String loginIdentifier, String password) {
        userRepository.save(new User("Jane", "Doe", loginIdentifier, passwordEncoder.encode(password)));
    }

    private void saveVerifiedEmailUser(String email, String password) {
        userRepository.saveAndFlush(new User(
                "Jane",
                "Doe",
                email,
                passwordEncoder.encode(password)
        ));
    }

    private String loginAndGetToken(String identifier, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(identifier, password)))
                .andExpect(status().isOk())
                .andReturn();
        return extractToken(result);
    }

    private MvcResult signupRequest(String email, String phone, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(email, phone, password)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private String signupPhoneAndGetToken(String phone, String password) throws Exception {
        return extractToken(signupRequest(null, phone, password));
    }

    private String extractToken(MvcResult result) throws Exception {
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

    private String verifyEmailJson(String token) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", token);
        return objectMapper.writeValueAsString(body);
    }

    private String resendVerificationJson(String email) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", email);
        return objectMapper.writeValueAsString(body);
    }
}
