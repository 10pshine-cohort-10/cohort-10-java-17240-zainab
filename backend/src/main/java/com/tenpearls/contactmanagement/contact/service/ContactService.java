package com.tenpearls.contactmanagement.contact.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ConflictException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.common.response.PageResponse;
import com.tenpearls.contactmanagement.contact.dto.ContactRequest;
import com.tenpearls.contactmanagement.contact.dto.ContactResponse;
import com.tenpearls.contactmanagement.contact.dto.ContactSummaryResponse;
import com.tenpearls.contactmanagement.contact.dto.LabeledEmailRequest;
import com.tenpearls.contactmanagement.contact.dto.LabeledPhoneRequest;
import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.repository.ContactRepository;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.service.UserService;

import java.util.List;
import java.util.Set;

@Service
public class ContactService {

    private static final Logger log = LoggerFactory.getLogger(ContactService.class);

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_FILTER_LENGTH = 100;
    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "firstName",
            "lastName",
            "title",
            "createdAt",
            "updatedAt"
    );

    private final ContactRepository contactRepository;
    private final UserService userService;

    public ContactService(ContactRepository contactRepository, UserService userService) {
        this.contactRepository = contactRepository;
        this.userService = userService;
    }

    @Transactional
    public ContactResponse create(String loginIdentifier, ContactRequest request) {
        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Contact contact = new Contact(
                owner,
                request.firstName(),
                request.lastName(),
                request.title()
        );

        applyEmails(contact, request.emails());
        applyPhones(contact, request.phones());

        Contact saved = contactRepository.saveAndFlush(contact);
        log.info("Created contact {} for user {}", saved.getId(), owner.getId());
        return ContactResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ContactSummaryResponse> list(String loginIdentifier,
                                                     int page,
                                                     int size,
                                                     String search,
                                                     String firstName,
                                                     String lastName,
                                                     String sortBy,
                                                     String sortDir) {
        validatePage(page, size);
        Sort sort = resolveSort(sortBy, sortDir);
        String searchFilter = normalizeFilter(search);
        String firstNameFilter = normalizeFilter(firstName);
        String lastNameFilter = normalizeFilter(lastName);

        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<Contact> contacts = contactRepository.searchByOwner(
                owner.getId(),
                searchFilter,
                firstNameFilter,
                lastNameFilter,
                pageable
        );

        return PageResponse.from(contacts, ContactSummaryResponse::from);
    }

    // Read-write so PostgreSQL accepts the shared row lock (FOR SHARE).
    @Transactional
    public ContactResponse get(String loginIdentifier, Long contactId) {
        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Contact contact = findOwnedContact(contactId, owner.getId());
        return ContactResponse.from(contact);
    }

    @Transactional
    public ContactResponse update(String loginIdentifier, Long contactId, ContactRequest request) {
        if (request.version() == null) {
            throw new BadRequestException("Contact version is required");
        }

        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Contact contact = findOwnedContactForUpdate(contactId, owner.getId());
        if (!request.version().equals(contact.getVersion())) {
            throw new ConflictException("Contact was modified by another request");
        }

        contact.updateDetails(request.firstName(), request.lastName(), request.title());
        contact.clearEmails();
        contact.clearPhones();
        applyEmails(contact, request.emails());
        applyPhones(contact, request.phones());
        contact.markModified();

        Contact saved = contactRepository.saveAndFlush(contact);
        log.info("Updated contact {} for user {}", saved.getId(), owner.getId());
        return ContactResponse.from(saved);
    }

    @Transactional
    public void delete(String loginIdentifier, Long contactId) {
        User owner = userService.getByLoginIdentifier(loginIdentifier);
        Contact contact = findOwnedContactForUpdate(contactId, owner.getId());

        contactRepository.delete(contact);
        log.info("Deleted contact {} for user {}", contactId, owner.getId());
    }

    private Contact findOwnedContact(Long contactId, Long ownerId) {
        return contactRepository.findByIdAndOwnerIdForShare(contactId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Contact not found"));
    }

    private Contact findOwnedContactForUpdate(Long contactId, Long ownerId) {
        return contactRepository.findByIdAndOwnerIdForUpdate(contactId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Contact not found"));
    }

    private void applyEmails(Contact contact, List<LabeledEmailRequest> emails) {
        for (LabeledEmailRequest email : emails) {
            contact.addEmail(email.label(), email.email());
        }
    }

    private void applyPhones(Contact contact, List<LabeledPhoneRequest> phones) {
        for (LabeledPhoneRequest phone : phones) {
            contact.addPhone(phone.label(), phone.phone());
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("Page number must be zero or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and 100");
        }

        long offset = (long) page * size;
        if (offset > Integer.MAX_VALUE) {
            throw new BadRequestException("Page offset must not exceed " + Integer.MAX_VALUE);
        }
    }

    private Sort resolveSort(String sortBy, String sortDir) {
        String field = normalizeSortField(sortBy);
        Sort.Direction direction = resolveSortDirection(sortDir);
        return Sort.by(direction, field).and(Sort.by(Sort.Direction.ASC, "id"));
    }

    private String normalizeSortField(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "lastName";
        }

        String field = sortBy.trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new BadRequestException("Invalid sort field");
        }
        return field;
    }

    private Sort.Direction resolveSortDirection(String sortDir) {
        if (sortDir == null || sortDir.isBlank()) {
            return Sort.Direction.ASC;
        }

        String direction = sortDir.trim();
        if ("asc".equalsIgnoreCase(direction)) {
            return Sort.Direction.ASC;
        }
        if ("desc".equalsIgnoreCase(direction)) {
            return Sort.Direction.DESC;
        }
        throw new BadRequestException("Sort direction must be asc or desc");
    }

    private String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_FILTER_LENGTH) {
            throw new BadRequestException("Search filter is too long");
        }
        return escapeLike(trimmed);
    }

    private String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
                .replace("[", "\\[");
    }
}
