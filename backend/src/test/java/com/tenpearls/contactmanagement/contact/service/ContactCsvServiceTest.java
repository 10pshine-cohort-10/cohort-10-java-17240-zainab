package com.tenpearls.contactmanagement.contact.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.entity.ContactEmail;
import com.tenpearls.contactmanagement.contact.entity.ContactPhone;
import com.tenpearls.contactmanagement.contact.repository.ContactRepository;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.service.UserService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactCsvServiceTest {

    private static final String LOGIN = "jane@example.com";
    private static final Long OWNER_ID = 1L;

    @Mock
    private ContactRepository contactRepository;

    @Mock
    private UserService userService;

    @Captor
    private ArgumentCaptor<Iterable<Contact>> contactsCaptor;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private ContactCsvService contactCsvService;

    @BeforeEach
    void setUp() {
        contactCsvService = new ContactCsvService(
                contactRepository,
                userService,
                objectMapper,
                validator
        );
    }

    @Test
    void exportsContactsWithCsvHeadersAndJsonContactDetails() throws Exception {
        User owner = owner();
        Contact contact = contactWithId(10L, owner, "Jane", "Doe", "Manager");
        contact.addEmail("work", "jane.doe@example.com");
        contact.addPhone("mobile", "+15551234567");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(OWNER_ID))
                .thenReturn(List.of(contact));
        when(contactRepository.findEmailsByOwnerId(OWNER_ID)).thenReturn(contact.getEmails());
        when(contactRepository.findPhonesByOwnerId(OWNER_ID)).thenReturn(contact.getPhones());

        String csv = contactCsvService.exportCsv(LOGIN);

        verify(contactRepository).findEmailsByOwnerId(OWNER_ID);
        verify(contactRepository).findPhonesByOwnerId(OWNER_ID);
        try (CSVParser parser = CSVParser.parse(csv, CSVFormat.DEFAULT.withFirstRecordAsHeader())) {
            List<CSVRecord> records = parser.getRecords();
            assertThat(records).hasSize(1);
            CSVRecord row = records.get(0);
            assertThat(row.get("firstName")).isEqualTo("Jane");
            assertThat(row.get("lastName")).isEqualTo("Doe");
            assertThat(row.get("title")).isEqualTo("Manager");

            JsonNode emails = objectMapper.readTree(row.get("emails"));
            assertThat(emails).hasSize(1);
            assertThat(emails.get(0).path("label").asText()).isEqualTo("work");
            assertThat(emails.get(0).path("email").asText()).isEqualTo("jane.doe@example.com");

            JsonNode phones = objectMapper.readTree(row.get("phones"));
            assertThat(phones).hasSize(1);
            assertThat(phones.get(0).path("label").asText()).isEqualTo("mobile");
            assertThat(phones.get(0).path("phone").asText()).isEqualTo("+15551234567");
        }
    }

    @Test
    void exportLoadsCollectionsForAllContactsInFixedQueries() throws Exception {
        User owner = owner();
        Contact jane = contactWithId(10L, owner, "Jane", "Doe", "Manager");
        jane.addEmail("work", "jane@example.com");
        jane.addPhone("mobile", "+15551234567");
        Contact alice = contactWithId(20L, owner, "Alice", "Smith", "Engineer");
        alice.addEmail("home", "alice@example.com");
        alice.addPhone("work", "+15557654321");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(OWNER_ID))
                .thenReturn(List.of(jane, alice));
        when(contactRepository.findEmailsByOwnerId(OWNER_ID))
                .thenReturn(List.of(jane.getEmails().get(0), alice.getEmails().get(0)));
        when(contactRepository.findPhonesByOwnerId(OWNER_ID))
                .thenReturn(List.of(jane.getPhones().get(0), alice.getPhones().get(0)));

        String csv = contactCsvService.exportCsv(LOGIN);

        verify(contactRepository).findEmailsByOwnerId(OWNER_ID);
        verify(contactRepository).findPhonesByOwnerId(OWNER_ID);
        try (CSVParser parser = CSVParser.parse(csv, CSVFormat.DEFAULT.withFirstRecordAsHeader())) {
            List<CSVRecord> records = parser.getRecords();
            assertThat(records).hasSize(2);
            assertThat(objectMapper.readTree(records.get(0).get("emails"))
                    .get(0).path("email").asText()).isEqualTo("jane@example.com");
            assertThat(objectMapper.readTree(records.get(0).get("phones"))
                    .get(0).path("phone").asText()).isEqualTo("+15551234567");
            assertThat(objectMapper.readTree(records.get(1).get("emails"))
                    .get(0).path("email").asText()).isEqualTo("alice@example.com");
            assertThat(objectMapper.readTree(records.get(1).get("phones"))
                    .get(0).path("phone").asText()).isEqualTo("+15557654321");
        }
    }

    @Test
    void exportsFormulaLeadingTextWithPrefixAndLeavesContactDetailsUntouched() throws Exception {
        User owner = owner();
        Contact contact = contactWithId(10L, owner, "=SUM(A1)", "+cmd", "-1+1");
        contact.addEmail("@work", "jane@example.com");
        contact.addPhone("+mobile", "+15551234567");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(OWNER_ID))
                .thenReturn(List.of(contact));
        when(contactRepository.findEmailsByOwnerId(OWNER_ID)).thenReturn(contact.getEmails());
        when(contactRepository.findPhonesByOwnerId(OWNER_ID)).thenReturn(contact.getPhones());

        String csv = contactCsvService.exportCsv(LOGIN);

        try (CSVParser parser = CSVParser.parse(csv, CSVFormat.DEFAULT.withFirstRecordAsHeader())) {
            CSVRecord row = parser.getRecords().get(0);
            assertThat(row.get("firstName")).isEqualTo("'=SUM(A1)");
            assertThat(row.get("lastName")).isEqualTo("'+cmd");
            assertThat(row.get("title")).isEqualTo("'-1+1");
            JsonNode emails = objectMapper.readTree(row.get("emails"));
            assertThat(emails.get(0).path("label").asText()).isEqualTo("@work");
            JsonNode phones = objectMapper.readTree(row.get("phones"));
            assertThat(phones.get(0).path("label").asText()).isEqualTo("+mobile");
        }
    }

    @Test
    void importsValidCsvRowsAndNormalizesContactDetails() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,"[{""label"":""work"",""email"":""JANE@EXAMPLE.COM""}]","[{""label"":""mobile"",""phone"":""+1 (555) 123-4567""}]"
                Alice,Smith,,,
                """;

        int imported = contactCsvService.importCsv(LOGIN, csvFile(csv));

        assertThat(imported).isEqualTo(2);
        verify(contactRepository).saveAll(contactsCaptor.capture());
        List<Contact> saved = new ArrayList<>();
        contactsCaptor.getValue().forEach(saved::add);
        assertThat(saved).hasSize(2);
        assertThat(saved)
                .extracting(Contact::getFirstName, Contact::getLastName, Contact::getTitle)
                .containsExactly(
                        tuple("Jane", "Doe", "Manager"),
                        tuple("Alice", "Smith", null)
                );
        Contact jane = saved.get(0);
        assertThat(jane.getEmails())
                .extracting(ContactEmail::getLabel, ContactEmail::getEmail)
                .containsExactly(tuple("work", "jane@example.com"));
        assertThat(jane.getPhones())
                .extracting(ContactPhone::getLabel, ContactPhone::getPhone)
                .containsExactly(tuple("mobile", "+15551234567"));
    }

    @Test
    void rejectsInvalidRowWithoutSavingAnyContacts() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,"[{""label"":""work"",""email"":""jane@example.com""}]","[]"
                Alice,Smith,Manager,"[{""label"":""work"",""email"":""not-an-email""}]","[]"
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Row 3")
                .hasMessageContaining("Enter a valid email");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsMalformedEmailJson() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,,not-json,
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Row 2: emails must be a JSON array");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsEmailsWithTrailingJsonTokens() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,"[{""label"":""work"",""email"":""jane@example.com""}] extra",[]
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Row 2: emails must be a JSON array");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsPhonesWithTrailingJsonTokens() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,,"[{""label"":""mobile"",""phone"":""+15551234567""}] extra"
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Row 2: phones must be a JSON array");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsCsvMissingRequiredHeaders() {
        String csv = """
                firstName,title
                Jane,Manager
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV must include firstName and lastName columns");
    }

    @Test
    void rejectsEmptyFileAndHeaderOnlyFile() {
        assertThatThrownBy(() -> contactCsvService.importCsv(
                LOGIN,
                new MockMultipartFile("file", "contacts.csv", "text/csv", new byte[0])
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV file is required");

        String headerOnly = "firstName,lastName,title,emails,phones\n";
        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(headerOnly)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV file contains no contacts");
    }

    @Test
    void rejectsTooManyCsvRows() {
        StringBuilder csv = new StringBuilder("firstName,lastName,title,emails,phones\n");
        for (int i = 0; i < 1001; i++) {
            csv.append("Jane,Doe,,,\n");
        }

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv.toString())))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV file can contain at most 1000 contacts");
    }

    @Test
    void rejectsUnterminatedQuotedField() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = "firstName,lastName,title,emails,phones\n\"Jane,Doe";

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid CSV file");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsBlankHeaders() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = "firstName,,title,emails,phones\nJane,Doe,Manager,,\n";

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid CSV file");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsDuplicateCsvHeaders() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = "firstName,lastName,firstName\nJane,Doe,Jane\n";

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV headers must not contain duplicates");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsOverWideCsvRowWithRowNumber() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                Jane,Doe,Manager,,
                Alice,Smith,Engineer,,,extra
                """;

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, csvFile(csv)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Row 3: too many columns");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void rejectsInvalidUtf8File() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "contacts.csv",
                "text/csv",
                new byte[]{(byte) 0xC3, (byte) 0x28}
        );

        assertThatThrownBy(() -> contactCsvService.importCsv(LOGIN, file))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV file must be valid UTF-8");

        verify(contactRepository, never()).saveAll(any());
    }

    @Test
    void formulaLeadingApostropheValuesRoundTrip() throws Exception {
        User owner = owner();
        Contact equalsValue = contactWithId(10L, owner, "=literal", "Doe", null);
        Contact apostropheEqualsValue = contactWithId(20L, owner, "'=literal", "Doe", null);
        Contact doubleApostropheEqualsValue = contactWithId(30L, owner, "''=literal", "Doe", null);
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(OWNER_ID))
                .thenReturn(List.of(equalsValue, apostropheEqualsValue, doubleApostropheEqualsValue));
        when(contactRepository.findEmailsByOwnerId(OWNER_ID)).thenReturn(List.of());
        when(contactRepository.findPhonesByOwnerId(OWNER_ID)).thenReturn(List.of());

        String csv = contactCsvService.exportCsv(LOGIN);

        try (CSVParser parser = CSVParser.parse(csv, CSVFormat.DEFAULT.withFirstRecordAsHeader())) {
            List<CSVRecord> records = parser.getRecords();
            assertThat(records).extracting(row -> row.get("firstName"))
                    .containsExactly("'=literal", "''=literal", "'''=literal");
        }

        int imported = contactCsvService.importCsv(LOGIN, csvFile(csv));

        assertThat(imported).isEqualTo(3);
        verify(contactRepository).saveAll(contactsCaptor.capture());
        List<Contact> saved = new ArrayList<>();
        contactsCaptor.getValue().forEach(saved::add);
        assertThat(saved)
                .extracting(Contact::getFirstName)
                .containsExactly("=literal", "'=literal", "''=literal");
    }

    @Test
    void importRestoresFormulaEscapedTextFields() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        String csv = """
                firstName,lastName,title,emails,phones
                '=SUM(A1),'+cmd,'-1+1,,
                """;

        int imported = contactCsvService.importCsv(LOGIN, csvFile(csv));

        assertThat(imported).isEqualTo(1);
        verify(contactRepository).saveAll(contactsCaptor.capture());
        Contact saved = contactsCaptor.getValue().iterator().next();
        assertThat(saved.getFirstName()).isEqualTo("=SUM(A1)");
        assertThat(saved.getLastName()).isEqualTo("+cmd");
        assertThat(saved.getTitle()).isEqualTo("-1+1");
    }

    private Contact contactWithId(Long id, User owner, String firstName, String lastName, String title) {
        Contact contact = new Contact(owner, firstName, lastName, title);
        ReflectionTestUtils.setField(contact, "id", id);
        return contact;
    }

    private MockMultipartFile csvFile(String csv) {
        return new MockMultipartFile(
                "file",
                "contacts.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)
        );
    }

    private User owner() {
        User owner = mock(User.class);
        lenient().when(owner.getId()).thenReturn(OWNER_ID);
        return owner;
    }
}
