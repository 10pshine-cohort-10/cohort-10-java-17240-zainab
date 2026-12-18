package com.tenpearls.contactmanagement.contact.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ConflictException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.contact.dto.ContactRequest;
import com.tenpearls.contactmanagement.contact.dto.ContactResponse;
import com.tenpearls.contactmanagement.contact.dto.LabeledEmailRequest;
import com.tenpearls.contactmanagement.contact.dto.LabeledPhoneRequest;
import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.entity.ContactEmail;
import com.tenpearls.contactmanagement.contact.entity.ContactPhone;
import com.tenpearls.contactmanagement.contact.repository.ContactRepository;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.service.UserService;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    private static final String LOGIN = "jane@example.com";
    private static final Long OWNER_ID = 1L;
    private static final Long CONTACT_ID = 10L;

    @Mock
    private ContactRepository contactRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private ContactService contactService;

    @Test
    void createSavesContactWithOwnerAndChildren() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.saveAndFlush(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ContactResponse response = contactService.create(
                LOGIN,
                request("Jane", "Doe", "Engineering Manager",
                        "work", "jane@example.com",
                        "mobile", "+1 (555) 123-4567")
        );

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).saveAndFlush(captor.capture());
        Contact saved = captor.getValue();

        assertThat(saved.getOwner()).isSameAs(owner);
        assertThat(saved.getFirstName()).isEqualTo("Jane");
        assertThat(saved.getLastName()).isEqualTo("Doe");
        assertThat(saved.getTitle()).isEqualTo("Engineering Manager");
        assertThat(saved.getEmails())
                .extracting(ContactEmail::getLabel, ContactEmail::getEmail)
                .containsExactly(tuple("work", "jane@example.com"));
        assertThat(saved.getPhones())
                .extracting(ContactPhone::getLabel, ContactPhone::getPhone)
                .containsExactly(tuple("mobile", "+15551234567"));

        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.lastName()).isEqualTo("Doe");
        assertThat(response.version()).isZero();
        assertThat(response.emails()).hasSize(1);
        assertThat(response.phones()).hasSize(1);
    }

    @Test
    void createTrimsAndNormalizesInput() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.saveAndFlush(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        contactService.create(
                LOGIN,
                request("  Jane  ", "  Doe  ", "  Manager  ",
                        "  work  ", "  JANE@EXAMPLE.COM  ",
                        "  mobile  ", " +1 (555) 123-4567 ")
        );

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).saveAndFlush(captor.capture());
        Contact saved = captor.getValue();

        assertThat(saved.getFirstName()).isEqualTo("Jane");
        assertThat(saved.getLastName()).isEqualTo("Doe");
        assertThat(saved.getTitle()).isEqualTo("Manager");
        assertThat(saved.getEmails().get(0).getLabel()).isEqualTo("work");
        assertThat(saved.getEmails().get(0).getEmail()).isEqualTo("jane@example.com");
        assertThat(saved.getPhones().get(0).getLabel()).isEqualTo("mobile");
        assertThat(saved.getPhones().get(0).getPhone()).isEqualTo("+15551234567");
    }

    @Test
    void getReturnsOwnedContact() {
        User owner = owner();
        Contact contact = contactWithDetails("Jane", "Doe");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForShare(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.of(contact));

        ContactResponse response = contactService.get(LOGIN, CONTACT_ID);

        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.emails()).hasSize(1);
        assertThat(response.emails().get(0).email()).isEqualTo("jane@example.com");
    }

    @Test
    void getRejectsContactOwnedByAnotherUser() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForShare(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.get(LOGIN, CONTACT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Contact not found");
    }

    @Test
    void updateReplacesChildren() {
        User owner = owner();
        Contact contact = contactWithDetails("Jane", "Doe");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.of(contact));
        when(contactRepository.saveAndFlush(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ContactResponse response = contactService.update(
                LOGIN,
                CONTACT_ID,
                request("Janet", "Smith", "Director",
                        "personal", "janet@example.com",
                        "home", "+15557654321",
                        contact.getVersion())
        );

        assertThat(contact.getFirstName()).isEqualTo("Janet");
        assertThat(contact.getLastName()).isEqualTo("Smith");
        assertThat(contact.getTitle()).isEqualTo("Director");
        assertThat(contact.getEmails())
                .extracting(ContactEmail::getLabel, ContactEmail::getEmail)
                .containsExactly(tuple("personal", "janet@example.com"));
        assertThat(contact.getPhones())
                .extracting(ContactPhone::getLabel, ContactPhone::getPhone)
                .containsExactly(tuple("home", "+15557654321"));
        assertThat(response.emails().get(0).email()).isEqualTo("janet@example.com");
    }

    @Test
    void updateMarksContactModifiedWhenOnlyChildrenChange() {
        User owner = owner();
        Contact contact = contactWithDetails("Jane", "Doe");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.of(contact));
        when(contactRepository.saveAndFlush(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(contact.getUpdatedAt()).isNull();

        contactService.update(
                LOGIN,
                CONTACT_ID,
                request("Jane", "Doe", "Title",
                        "personal", "new@example.com",
                        "mobile", "+15551234567",
                        contact.getVersion())
        );

        assertThat(contact.getUpdatedAt()).isNotNull();
    }

    @Test
    void updateRejectsStaleVersionWithoutChangingContact() {
        User owner = owner();
        Contact contact = contactWithDetails("Jane", "Doe");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.of(contact));

        assertThatThrownBy(() -> contactService.update(
                LOGIN,
                CONTACT_ID,
                request("Janet", "Smith", "Director",
                        "personal", "janet@example.com",
                        "home", "+15557654321",
                        contact.getVersion() + 1)
        ))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Contact was modified by another request");

        assertThat(contact.getFirstName()).isEqualTo("Jane");
        assertThat(contact.getLastName()).isEqualTo("Doe");
        assertThat(contact.getTitle()).isEqualTo("Title");
        assertThat(contact.getEmails())
                .extracting(ContactEmail::getEmail)
                .containsExactly("jane@example.com");
        verify(contactRepository, never()).saveAndFlush(any(Contact.class));
    }

    @Test
    void updateRejectsMissingVersion() {
        assertThatThrownBy(() -> contactService.update(
                LOGIN,
                CONTACT_ID,
                request("Janet", "Smith", "Director",
                        "personal", "janet@example.com",
                        "home", "+15557654321",
                        null)
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Contact version is required");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void updateRejectsContactOwnedByAnotherUser() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.update(
                LOGIN,
                CONTACT_ID,
                request("Janet", "Smith", "Director",
                        "personal", "janet@example.com",
                        "home", "+15557654321",
                        0L)
        ))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Contact not found");

        verify(contactRepository, never()).saveAndFlush(any(Contact.class));
    }

    @Test
    void deleteRemovesOwnedContact() {
        User owner = owner();
        Contact contact = contactWithDetails("Jane", "Doe");
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.of(contact));

        contactService.delete(LOGIN, CONTACT_ID);

        verify(contactRepository).delete(contact);
    }

    @Test
    void deleteRejectsContactOwnedByAnotherUser() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.findByIdAndOwnerIdForUpdate(CONTACT_ID, OWNER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> contactService.delete(LOGIN, CONTACT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Contact not found");

        verify(contactRepository, never()).delete(any(Contact.class));
    }

    @Test
    void listNormalizesBlankFiltersAndUsesDefaultSort() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.searchByOwner(
                eq(OWNER_ID), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.<Contact>empty());

        contactService.list(LOGIN, 0, 20, "  ", " ", "", " ", " ");

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(contactRepository).searchByOwner(
                eq(OWNER_ID), isNull(), isNull(), isNull(), pageableCaptor.capture());

        Pageable pageable = pageableCaptor.getValue();
        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(20);
        assertThat(pageable.getSort().getOrderFor("lastName"))
                .isNotNull()
                .extracting(Sort.Order::getDirection)
                .isEqualTo(Sort.Direction.ASC);
        assertThat(pageable.getSort().getOrderFor("id"))
                .isNotNull()
                .extracting(Sort.Order::getDirection)
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void listRejectsNegativePage() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, -1, 20, null, null, null, "lastName", "asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Page number must be zero or greater");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void listRejectsPageSizeAboveMaximum() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, 0, 101, null, null, null, "lastName", "asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Page size must be between 1 and 100");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void listRejectsPageOffsetAboveJpaLimit() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, 21474837, 100, null, null, null, "lastName", "asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Page offset must not exceed 2147483647");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void listEscapesLikeWildcardsInFilters() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.searchByOwner(
                eq(OWNER_ID), any(String.class), any(String.class), any(String.class), any(Pageable.class)))
                .thenReturn(Page.<Contact>empty());

        contactService.list(LOGIN, 0, 20, "A_B%C\\D", "A_B", "C%D", "lastName", "asc");

        verify(contactRepository).searchByOwner(
                eq(OWNER_ID),
                eq("A\\_B\\%C\\\\D"),
                eq("A\\_B"),
                eq("C\\%D"),
                any(Pageable.class)
        );
    }

    @Test
    void listEscapesSqlServerBracketPatternsInFilters() {
        User owner = owner();
        when(userService.getByLoginIdentifier(LOGIN)).thenReturn(owner);
        when(contactRepository.searchByOwner(
                eq(OWNER_ID), any(String.class), any(String.class), any(String.class), any(Pageable.class)))
                .thenReturn(Page.<Contact>empty());

        contactService.list(LOGIN, 0, 20, "A[BC]D", "A[BC]D", "A[BC]D", "lastName", "asc");

        verify(contactRepository).searchByOwner(
                eq(OWNER_ID),
                eq("A\\[BC]D"),
                eq("A\\[BC]D"),
                eq("A\\[BC]D"),
                any(Pageable.class)
        );
    }

    @Test
    void listRejectsInvalidSortField() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, 0, 20, null, null, null, "owner", "asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid sort field");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void listRejectsInvalidSortDirection() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, 0, 20, null, null, null, "lastName", "sideways"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sort direction must be asc or desc");

        verifyNoInteractions(userService, contactRepository);
    }

    @Test
    void listRejectsOverlyLongFilter() {
        assertThatThrownBy(() -> contactService.list(
                LOGIN, 0, 20, "a".repeat(101), null, null, "lastName", "asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Search filter is too long");

        verifyNoInteractions(userService, contactRepository);
    }

    private User owner() {
        User owner = mock(User.class);
        when(owner.getId()).thenReturn(OWNER_ID);
        return owner;
    }

    private Contact contactWithDetails(String firstName, String lastName) {
        Contact contact = new Contact(mock(User.class), firstName, lastName, "Title");
        contact.addEmail("work", firstName.toLowerCase(Locale.ROOT) + "@example.com");
        contact.addPhone("mobile", "+15551234567");
        return contact;
    }

    private ContactRequest request(String firstName,
                                   String lastName,
                                   String title,
                                   String emailLabel,
                                   String email,
                                   String phoneLabel,
                                   String phone) {
        return request(firstName, lastName, title, emailLabel, email, phoneLabel, phone, null);
    }

    private ContactRequest request(String firstName,
                                   String lastName,
                                   String title,
                                   String emailLabel,
                                   String email,
                                   String phoneLabel,
                                   String phone,
                                   Long version) {
        return new ContactRequest(
                firstName,
                lastName,
                title,
                List.of(new LabeledEmailRequest(emailLabel, email)),
                List.of(new LabeledPhoneRequest(phoneLabel, phone)),
                version
        );
    }
}
