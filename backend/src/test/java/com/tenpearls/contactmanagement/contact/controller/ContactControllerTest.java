package com.tenpearls.contactmanagement.contact.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenpearls.contactmanagement.contact.repository.ContactRepository;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ContactControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ContactRepository contactRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabaseBeforeTest() {
        cleanDatabase();
    }

    @AfterEach
    void cleanDatabaseAfterTest() {
        cleanDatabase();
    }

    @Test
    void createContactReturnsCreatedContact() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                "Engineering Manager",
                                List.of(email("work", "jane.doe@example.com")),
                                List.of(phone("mobile", "+1 (555) 123-4567"))
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.version").value(0))
                .andExpect(jsonPath("$.data.firstName").value("Jane"))
                .andExpect(jsonPath("$.data.lastName").value("Doe"))
                .andExpect(jsonPath("$.data.title").value("Engineering Manager"))
                .andExpect(jsonPath("$.data.emails[0].label").value("work"))
                .andExpect(jsonPath("$.data.emails[0].email").value("jane.doe@example.com"))
                .andExpect(jsonPath("$.data.phones[0].label").value("mobile"))
                .andExpect(jsonPath("$.data.phones[0].phone").value("+15551234567"));
    }

    @Test
    void createContactRejectsMissingFirstName() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                " ",
                                "Doe",
                                null,
                                List.of(),
                                List.of()
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.firstName").value("First name is required"));
    }

    @Test
    void createContactRejectsInvalidEmail() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                null,
                                List.of(email("work", "not-an-email")),
                                List.of()
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data['emails[0].email']").value("Enter a valid email"));
    }

    @Test
    void createContactRejectsInvalidPhone() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                null,
                                List.of(),
                                List.of(phone("mobile", "12345"))
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data['phones[0].phone']")
                        .value("Enter a valid phone number"));
    }

    @Test
    void createContactRejectsNullListEntries() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Jane\",\"lastName\":\"Doe\","
                                + "\"emails\":[null],\"phones\":[null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));
    }

    @Test
    void listContactsReturnsPaginatedResults() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        createContact(token, "Alice", "Smith", "Manager");
        createContact(token, "Bob", "Jones", "Engineer");
        createContact(token, "Carol", "Brown", "Designer");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("page", "0")
                        .param("size", "2")
                        .param("sortBy", "lastName")
                        .param("sortDir", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(false))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].lastName").value("Brown"))
                .andExpect(jsonPath("$.data.content[1].lastName").value("Jones"));
    }

    @Test
    void listContactsSearchesByFirstOrLastName() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        createContact(token, "Alice", "Smith", null);
        createContact(token, "Bob", "Jones", null);
        createContact(token, "Carol", "Smithson", null);

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("search", "smi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].lastName").value("Smith"))
                .andExpect(jsonPath("$.data.content[1].lastName").value("Smithson"));

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("firstName", "ali"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].firstName").value("Alice"));

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("lastName", "jones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].firstName").value("Bob"));
    }

    @Test
    void listTreatsNameFilterWildcardsAsLiteral() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        createContact(token, "A_B", "Tester", null);
        createContact(token, "AxB", "Tester", null);
        createContact(token, "A%B", "Tester", null);

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("search", "A_B"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].firstName").value("A_B"));

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("firstName", "A%B"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].firstName").value("A%B"));
    }

    @Test
    void listTreatsBracketedNameFiltersAsLiteral() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        createContact(token, "A[BC]D", "Tester", null);
        createContact(token, "ABD", "Tester", null);
        createContact(token, "ACD", "Tester", null);

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("search", "A[BC]D"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].firstName").value("A[BC]D"));
    }

    @Test
    void getContactReturnsFullProfile() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        Long contactId = createContactWithDetails(token);

        mockMvc.perform(get("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Jane"))
                .andExpect(jsonPath("$.data.lastName").value("Doe"))
                .andExpect(jsonPath("$.data.title").value("Engineering Manager"))
                .andExpect(jsonPath("$.data.emails[0].label").value("work"))
                .andExpect(jsonPath("$.data.emails[0].email").value("jane.doe@example.com"))
                .andExpect(jsonPath("$.data.phones[0].label").value("mobile"))
                .andExpect(jsonPath("$.data.phones[0].phone").value("+15551234567"));
    }

    @Test
    void updateContactReplacesLabels() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        Long contactId = createContactWithDetails(token);

        mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Janet",
                                "Smith",
                                "Director",
                                List.of(email("personal", "janet@example.com")),
                                List.of(phone("home", "+1 (555) 765-4321")),
                                0L
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.firstName").value("Janet"))
                .andExpect(jsonPath("$.data.lastName").value("Smith"))
                .andExpect(jsonPath("$.data.title").value("Director"))
                .andExpect(jsonPath("$.data.emails.length()").value(1))
                .andExpect(jsonPath("$.data.emails[0].label").value("personal"))
                .andExpect(jsonPath("$.data.emails[0].email").value("janet@example.com"))
                .andExpect(jsonPath("$.data.phones.length()").value(1))
                .andExpect(jsonPath("$.data.phones[0].label").value("home"))
                .andExpect(jsonPath("$.data.phones[0].phone").value("+15557654321"));
    }

    @Test
    void updateContactAdvancesUpdatedAtWhenOnlyChildrenChange() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        MvcResult created = mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                "Engineering Manager",
                                List.of(email("work", "jane.doe@example.com")),
                                List.of(phone("mobile", "+1 (555) 123-4567"))
                        )))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode createdData = objectMapper.readTree(
                created.getResponse().getContentAsString(StandardCharsets.UTF_8)
        ).path("data");
        Long contactId = createdData.path("id").asLong();
        String createdAt = createdData.path("updatedAt").asText();
        long createdVersion = createdData.path("version").asLong();

        Thread.sleep(20);

        MvcResult updated = mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                "Engineering Manager",
                                List.of(email("personal", "jane.personal@example.com")),
                                List.of(phone("mobile", "+1 (555) 123-4567")),
                                createdVersion
                        )))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode updatedData = objectMapper.readTree(
                updated.getResponse().getContentAsString(StandardCharsets.UTF_8)
        ).path("data");

        assertThat(updatedData.path("updatedAt").asText()).isNotEqualTo(createdAt);
        assertThat(updatedData.path("version").asLong()).isEqualTo(createdVersion + 1);
    }

    @Test
    void updateContactRejectsStaleVersion() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        MvcResult created = mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                "Engineering Manager",
                                List.of(email("work", "jane.doe@example.com")),
                                List.of(phone("mobile", "+1 (555) 123-4567"))
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.version").value(0))
                .andReturn();
        Long contactId = contactId(created);

        String updatedBody = contactJson(
                "Janet",
                "Smith",
                "Director",
                List.of(email("personal", "janet@example.com")),
                List.of(phone("home", "+1 (555) 765-4321")),
                0L
        );
        mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.firstName").value("Janet"));

        mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Contact was modified by another request"));

        mockMvc.perform(get("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Janet"))
                .andExpect(jsonPath("$.data.version").value(1));
    }

    @Test
    void updateContactRequiresVersion() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        Long contactId = createContactWithDetails(token);

        mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Janet",
                                "Smith",
                                null,
                                List.of(),
                                List.of()
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Contact version is required"));
    }

    @Test
    void deleteContactReturnsNoContent() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        Long contactId = createContactWithDetails(token);

        mockMvc.perform(delete("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Contact not found"));
    }

    @Test
    void userCannotAccessAnotherUsersContact() throws Exception {
        String ownerToken = signupAndGetToken("owner@example.com");
        String otherToken = signupAndGetToken("other@example.com");
        Long contactId = createContactWithDetails(ownerToken);

        mockMvc.perform(get("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Contact not found"));

        mockMvc.perform(put("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Janet",
                                "Smith",
                                null,
                                List.of(),
                                List.of(),
                                0L
                        )))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Contact not found"));

        mockMvc.perform(delete("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Contact not found"));

        mockMvc.perform(get("/api/contacts/{id}", contactId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Jane"));
    }

    @Test
    void listRejectsNonNumericPaginationValues() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for 'page'"));

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for 'size'"));
    }

    @Test
    void contactIdMustBeNumeric() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts/abc")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for 'id'"));

        mockMvc.perform(put("/api/contacts/abc")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                null,
                                List.of(),
                                List.of(),
                                0L
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for 'id'"));

        mockMvc.perform(delete("/api/contacts/abc")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for 'id'"));
    }

    @Test
    void listRejectsInvalidSortField() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("sortBy", "owner"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort field"));
    }

    @Test
    void listRejectsInvalidSortDirection() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("sortDir", "sideways"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Sort direction must be asc or desc"));
    }

    @Test
    void listRejectsPageSizeAboveMaximum() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Page size must be between 1 and 100"));
    }

    @Test
    void listRejectsPageOffsetAboveJpaLimit() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token))
                        .param("page", "21474837")
                        .param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Page offset must not exceed 2147483647"));
    }

    @Test
    void getMissingContactReturnsNotFound() throws Exception {
        String token = signupAndGetToken("jane@example.com");

        mockMvc.perform(get("/api/contacts/{id}", 9999L)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Contact not found"));
    }

    @Test
    void exportReturnsCurrentUsersContactsAsCsv() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        String otherToken = signupAndGetToken("other@example.com");
        createContactWithDetails(token);
        createContact(token, "Alice", "Smith", "Manager");
        createContact(otherToken, "Other", "Person", "None");

        MvcResult result = mockMvc.perform(get("/api/contacts/export")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"contacts.csv\""))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();

        String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<CSVRecord> records;
        try (CSVParser parser = CSVParser.parse(csv, CSVFormat.DEFAULT.withFirstRecordAsHeader())) {
            records = parser.getRecords();
        }

        assertThat(records).hasSize(2);
        assertThat(records.get(0).get("lastName")).isEqualTo("Doe");
        assertThat(records.get(0).get("firstName")).isEqualTo("Jane");
        assertThat(records.get(0).get("title")).isEqualTo("Engineering Manager");
        assertThat(records.get(0).get("emails"))
                .contains("\"label\":\"work\"", "\"email\":\"jane.doe@example.com\"");
        assertThat(records.get(0).get("phones")).contains("+15551234567");
        assertThat(records.get(1).get("lastName")).isEqualTo("Smith");
        assertThat(records.get(1).get("emails")).isEqualTo("[]");
    }

    @Test
    void importCreatesContactsForCurrentUser() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,"[{""label"":""work"",""email"":""JANE@EXAMPLE.COM""}]","[{""label"":""mobile"",""phone"":""+1 (555) 123-4567""}]"
                Alice,Smith,,,
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "contacts.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/contacts/import")
                        .file(file)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Contacts imported"))
                .andExpect(jsonPath("$.data.imported").value(2));

        assertThat(contactRepository.count()).isEqualTo(2);
        MvcResult listResult = mockMvc.perform(get("/api/contacts")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andReturn();
        JsonNode contacts = objectMapper.readTree(
                listResult.getResponse().getContentAsString(StandardCharsets.UTF_8)
        ).path("data").path("content");
        long janeId = 0;
        for (JsonNode contact : contacts) {
            if ("Doe".equals(contact.path("lastName").asText())) {
                janeId = contact.path("id").asLong();
            }
        }
        assertThat(janeId).isPositive();

        mockMvc.perform(get("/api/contacts/{id}", janeId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Manager"))
                .andExpect(jsonPath("$.data.emails[0].label").value("work"))
                .andExpect(jsonPath("$.data.emails[0].email").value("jane@example.com"))
                .andExpect(jsonPath("$.data.phones[0].label").value("mobile"))
                .andExpect(jsonPath("$.data.phones[0].phone").value("+15551234567"));
    }

    @Test
    void importRejectsInvalidRowWithoutSavingAnyContacts() throws Exception {
        String token = signupAndGetToken("jane@example.com");
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,"[{""label"":""work"",""email"":""jane@example.com""}]","[]"
                Alice,Smith,Manager,"[{""label"":""work"",""email"":""not-an-email""}]","[]"
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "contacts.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/contacts/import")
                        .file(file)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Row 3")))
                .andExpect(jsonPath("$.message").value(containsString("Enter a valid email")));

        assertThat(contactRepository.count()).isZero();
    }

    @Test
    void importAndExportRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/contacts/export"))
                .andExpect(status().isUnauthorized());

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "contacts.csv",
                "text/csv",
                "firstName,lastName\nJane,Doe\n".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/contacts/import").file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contactsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/contacts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    private Long createContactWithDetails(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(
                                "Jane",
                                "Doe",
                                "Engineering Manager",
                                List.of(email("work", "jane.doe@example.com")),
                                List.of(phone("mobile", "+1 (555) 123-4567"))
                        )))
                .andExpect(status().isCreated())
                .andReturn();
        return contactId(result);
    }

    private Long createContact(String token, String firstName, String lastName, String title)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/contacts")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(contactJson(firstName, lastName, title, List.of(), List.of())))
                .andExpect(status().isCreated())
                .andReturn();
        return contactId(result);
    }

    private Long contactId(MvcResult result) throws Exception {
        JsonNode response = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8)
        );
        return response.path("data").path("id").asLong();
    }

    private String signupAndGetToken(String email) throws Exception {
        userRepository.saveAndFlush(new User(
                "Jane",
                "Doe",
                email,
                passwordEncoder.encode("password123")
        ));

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, "password123")))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode response = objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8)
        );
        return response.path("data").path("token").asText();
    }

    private String loginJson(String email, String password) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("identifier", email);
        body.put("password", password);
        return objectMapper.writeValueAsString(body);
    }

    private String contactJson(String firstName,
                               String lastName,
                               String title,
                               List<Map<String, Object>> emails,
                               List<Map<String, Object>> phones) throws JsonProcessingException {
        return contactJson(firstName, lastName, title, emails, phones, null);
    }

    private String contactJson(String firstName,
                               String lastName,
                               String title,
                               List<Map<String, Object>> emails,
                               List<Map<String, Object>> phones,
                               Long version) throws JsonProcessingException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", firstName);
        body.put("lastName", lastName);
        if (title != null) {
            body.put("title", title);
        }
        body.put("emails", emails);
        body.put("phones", phones);
        if (version != null) {
            body.put("version", version);
        }
        return objectMapper.writeValueAsString(body);
    }

    private Map<String, Object> email(String label, String value) {
        Map<String, Object> email = new LinkedHashMap<>();
        email.put("label", label);
        email.put("email", value);
        return email;
    }

    private Map<String, Object> phone(String label, String value) {
        Map<String, Object> phone = new LinkedHashMap<>();
        phone.put("label", label);
        phone.put("phone", value);
        return phone;
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void cleanDatabase() {
        contactRepository.deleteAll();
        userRepository.deleteAll();
    }
}
