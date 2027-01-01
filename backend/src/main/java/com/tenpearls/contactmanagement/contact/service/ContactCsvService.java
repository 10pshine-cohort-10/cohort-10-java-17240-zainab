package com.tenpearls.contactmanagement.contact.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.contact.dto.ContactRequest;
import com.tenpearls.contactmanagement.contact.dto.LabeledEmailRequest;
import com.tenpearls.contactmanagement.contact.dto.LabeledPhoneRequest;
import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.entity.ContactEmail;
import com.tenpearls.contactmanagement.contact.entity.ContactPhone;
import com.tenpearls.contactmanagement.contact.repository.ContactRepository;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.service.UserService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ContactCsvService {

    private static final Logger log = LoggerFactory.getLogger(ContactCsvService.class);
    private static final int MAX_IMPORT_ROWS = 1000;
    private static final String[] HEADERS = {"firstName", "lastName", "title", "emails", "phones"};
    private static final String FORMULA_PREFIX_CHARS = "=+-@\t\r";

    private final ContactRepository contactRepository;
    private final UserService userService;
    private final ObjectMapper objectMapper;
    private final ObjectReader emailListReader;
    private final ObjectReader phoneListReader;
    private final Validator validator;

    public ContactCsvService(ContactRepository contactRepository,
                             UserService userService,
                             ObjectMapper objectMapper,
                             Validator validator) {
        this.contactRepository = contactRepository;
        this.userService = userService;
        this.objectMapper = objectMapper;
        this.emailListReader = objectMapper
                .readerFor(new TypeReference<List<LabeledEmailRequest>>() { })
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.phoneListReader = objectMapper
                .readerFor(new TypeReference<List<LabeledPhoneRequest>>() { })
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public String exportCsv(String loginIdentifier) {
        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Long ownerId = owner.getId();
        List<Contact> contacts = contactRepository
                .findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(ownerId);

        Map<Long, List<CsvEmail>> emailsByContact = new HashMap<>();
        for (ContactEmail email : contactRepository.findEmailsByOwnerId(ownerId)) {
            emailsByContact.computeIfAbsent(email.getContact().getId(), id -> new ArrayList<>())
                    .add(new CsvEmail(email.getLabel(), email.getEmail()));
        }
        Map<Long, List<CsvPhone>> phonesByContact = new HashMap<>();
        for (ContactPhone phone : contactRepository.findPhonesByOwnerId(ownerId)) {
            phonesByContact.computeIfAbsent(phone.getContact().getId(), id -> new ArrayList<>())
                    .add(new CsvPhone(phone.getLabel(), phone.getPhone()));
        }

        StringWriter writer = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.withHeader(HEADERS))) {
            for (Contact contact : contacts) {
                printer.printRecord(
                        neutralizeFormula(contact.getFirstName()),
                        neutralizeFormula(contact.getLastName()),
                        neutralizeFormula(contact.getTitle()),
                        objectMapper.writeValueAsString(
                                emailsByContact.getOrDefault(contact.getId(), List.of())),
                        objectMapper.writeValueAsString(
                                phonesByContact.getOrDefault(contact.getId(), List.of()))
                );
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to export contacts", ex);
        }
        log.info("Exported {} contacts for user {}", contacts.size(), ownerId);
        return writer.toString();
    }

    @Transactional
    public int importCsv(String loginIdentifier, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("CSV file is required");
        }

        User owner = userService.getByLoginIdentifier(loginIdentifier);
        String content = readFile(file);
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        if (content.isBlank()) {
            throw new BadRequestException("CSV file is empty");
        }

        List<Contact> contacts = parseContacts(owner, content);
        contactRepository.saveAll(contacts);
        log.info("Imported {} contacts for user {}", contacts.size(), owner.getId());
        return contacts.size();
    }

    private String readFile(MultipartFile file) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return decoder.decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException ex) {
            throw new BadRequestException("CSV file must be valid UTF-8");
        } catch (IOException ex) {
            throw new BadRequestException("Could not read CSV file");
        }
    }

    private List<Contact> parseContacts(User owner, String content) {
        CSVFormat format = CSVFormat.DEFAULT
                .withFirstRecordAsHeader()
                .withIgnoreEmptyLines()
                .withTrim();
        List<Contact> contacts = new ArrayList<>();
        int rowNumber = 1;

        try (CSVParser parser = format.parse(new StringReader(content))) {
            Map<String, Integer> headers = parser.getHeaderMap();
            if (headers.isEmpty()
                    || headers.keySet().stream().anyMatch(name -> name == null || name.isBlank())) {
                throw new BadRequestException("CSV headers must not be blank");
            }
            if (parser.getHeaderNames().size() != headers.size()) {
                throw new BadRequestException("CSV headers must not contain duplicates");
            }
            if (!headers.containsKey("firstName") || !headers.containsKey("lastName")) {
                throw new BadRequestException("CSV must include firstName and lastName columns");
            }

            for (CSVRecord record : parser) {
                rowNumber++;
                if (record.size() > headers.size()) {
                    throw new BadRequestException("Row " + rowNumber + ": too many columns");
                }
                if (contacts.size() >= MAX_IMPORT_ROWS) {
                    throw new BadRequestException(
                            "CSV file can contain at most " + MAX_IMPORT_ROWS + " contacts");
                }

                ContactRequest request = toContactRequest(record, rowNumber);
                validateRow(request, rowNumber);
                contacts.add(toContact(owner, request));
            }
        } catch (UncheckedIOException | IOException | IllegalArgumentException ex) {
            throw new BadRequestException("Invalid CSV file");
        }

        if (contacts.isEmpty()) {
            throw new BadRequestException("CSV file contains no contacts");
        }
        return contacts;
    }

    private ContactRequest toContactRequest(CSVRecord record, int rowNumber) {
        return new ContactRequest(
                restoreFormulaPrefix(value(record, "firstName")),
                restoreFormulaPrefix(value(record, "lastName")),
                restoreFormulaPrefix(value(record, "title")),
                parseEmails(value(record, "emails"), rowNumber),
                parsePhones(value(record, "phones"), rowNumber),
                null
        );
    }

    private String value(CSVRecord record, String column) {
        if (!record.isMapped(column) || !record.isSet(column)) {
            return null;
        }
        return record.get(column);
    }

    private List<LabeledEmailRequest> parseEmails(String value, int rowNumber) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        try {
            List<LabeledEmailRequest> parsed = emailListReader.readValue(value);
            return parsed == null ? List.of() : parsed;
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Row " + rowNumber + ": emails must be a JSON array");
        }
    }

    private List<LabeledPhoneRequest> parsePhones(String value, int rowNumber) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        try {
            List<LabeledPhoneRequest> parsed = phoneListReader.readValue(value);
            return parsed == null ? List.of() : parsed;
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Row " + rowNumber + ": phones must be a JSON array");
        }
    }

    private void validateRow(ContactRequest request, int rowNumber) {
        Set<ConstraintViolation<ContactRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new BadRequestException("Row " + rowNumber + ": " + message);
        }
    }

    private Contact toContact(User owner, ContactRequest request) {
        Contact contact = new Contact(
                owner,
                request.firstName(),
                request.lastName(),
                request.title()
        );
        for (LabeledEmailRequest email : request.emails()) {
            contact.addEmail(email.label(), email.email());
        }
        for (LabeledPhoneRequest phone : request.phones()) {
            contact.addPhone(phone.label(), phone.phone());
        }
        return contact;
    }

    private String neutralizeFormula(String value) {
        if (value == null) {
            return "";
        }
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first == '\'' || FORMULA_PREFIX_CHARS.indexOf(first) >= 0) {
            return "'" + value;
        }
        return value;
    }

    private String restoreFormulaPrefix(String value) {
        if (value != null && value.length() > 1 && value.charAt(0) == '\''
                && (value.charAt(1) == '\'' || FORMULA_PREFIX_CHARS.indexOf(value.charAt(1)) >= 0)) {
            return value.substring(1);
        }
        return value;
    }

    private record CsvEmail(String label, String email) {
    }

    private record CsvPhone(String label, String phone) {
    }
}
