package com.tenpearls.contactmanagement.contact.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.tenpearls.contactmanagement.common.audit.AuditingConfig;
import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.entity.ContactEmail;
import com.tenpearls.contactmanagement.contact.entity.ContactPhone;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Import(AuditingConfig.class)
class ContactRepositoryTest {

    @Autowired
    private ContactRepository contactRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void savesContactWithLabeledEmailsAndPhones() {
        User owner = saveUser("owner@example.com");
        Contact contact = new Contact(owner, "Jane", "Doe", "Engineering Manager");
        contact.addEmail("work", "jane@example.com");
        contact.addPhone("mobile", "+15551234567");

        Contact saved = contactRepository.saveAndFlush(contact);
        entityManager.clear();

        Contact found = contactRepository.findById(saved.getId()).orElseThrow();
        assertThat(found.getEmails())
                .extracting(ContactEmail::getLabel, ContactEmail::getEmail)
                .containsExactly(tuple("work", "jane@example.com"));
        assertThat(found.getPhones())
                .extracting(ContactPhone::getLabel, ContactPhone::getPhone)
                .containsExactly(tuple("mobile", "+15551234567"));
    }

    @Test
    void incrementsVersionWhenContactChanges() {
        User owner = saveUser("owner@example.com");
        Contact contact = saveContact(owner, "Jane", "Doe");
        assertThat(contact.getVersion()).isZero();

        contact.updateDetails("Janet", "Smith", "Director");
        contactRepository.saveAndFlush(contact);
        long contactId = contact.getId();
        entityManager.clear();

        Contact reloaded = contactRepository.findById(contactId).orElseThrow();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
        assertThat(reloaded.getFirstName()).isEqualTo("Janet");
    }

    @Test
    void findsContactByOwner() {
        User owner = saveUser("owner@example.com");
        User other = saveUser("other@example.com");
        Contact contact = saveContact(owner, "Jane", "Doe");

        Optional<Contact> found = contactRepository.findByIdAndOwnerId(contact.getId(), owner.getId());

        assertThat(found).isPresent();
        assertThat(contactRepository.findByIdAndOwnerId(contact.getId(), other.getId())).isEmpty();
    }

    @Test
    void findsContactByOwnerWithPessimisticLock() {
        User owner = saveUser("owner@example.com");
        User other = saveUser("other@example.com");
        Contact contact = saveContact(owner, "Jane", "Doe");

        Optional<Contact> found =
                contactRepository.findByIdAndOwnerIdForUpdate(contact.getId(), owner.getId());

        assertThat(found).isPresent();
        assertThat(contactRepository.findByIdAndOwnerIdForUpdate(contact.getId(), other.getId()))
                .isEmpty();
    }

    @Test
    void readsContactByOwnerWithSharedLock() {
        User owner = saveUser("owner@example.com");
        User other = saveUser("other@example.com");
        Contact contact = saveContact(owner, "Jane", "Doe");

        Optional<Contact> found =
                contactRepository.findByIdAndOwnerIdForShare(contact.getId(), owner.getId());

        assertThat(found).isPresent();
        assertThat(contactRepository.findByIdAndOwnerIdForShare(contact.getId(), other.getId()))
                .isEmpty();
    }

    @Test
    void searchMatchesFirstNameOrLastNameCaseInsensitively() {
        User owner = saveUser("owner@example.com");
        saveContact(owner, "Alice", "Smith");
        saveContact(owner, "Bob", "Jones");
        saveContact(owner, "Carol", "Smithson");

        Page<Contact> result = contactRepository.searchByOwner(
                owner.getId(),
                "SMI",
                null,
                null,
                PageRequest.of(0, 10, Sort.by("lastName"))
        );

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent())
                .extracting(Contact::getFirstName, Contact::getLastName)
                .containsExactly(
                        tuple("Alice", "Smith"),
                        tuple("Carol", "Smithson")
                );
    }

    @Test
    void filtersByFirstNameAndLastName() {
        User owner = saveUser("owner@example.com");
        saveContact(owner, "Alice", "Smith");
        saveContact(owner, "Alicia", "Jones");
        saveContact(owner, "Bob", "Smith");

        Page<Contact> byFirstName = contactRepository.searchByOwner(
                owner.getId(),
                null,
                "ali",
                null,
                PageRequest.of(0, 10, Sort.by("firstName"))
        );
        Page<Contact> byLastName = contactRepository.searchByOwner(
                owner.getId(),
                null,
                null,
                "smith",
                PageRequest.of(0, 10, Sort.by("firstName"))
        );
        Page<Contact> byBoth = contactRepository.searchByOwner(
                owner.getId(),
                "ali",
                "ali",
                "smith",
                PageRequest.of(0, 10, Sort.by("firstName"))
        );

        assertThat(byFirstName.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("Alice", "Alicia");
        assertThat(byLastName.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("Alice", "Bob");
        assertThat(byBoth.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("Alice");
    }

    @Test
    void treatsEscapedLikeWildcardsAsLiteralCharacters() {
        User owner = saveUser("owner@example.com");
        saveContact(owner, "A_B", "Tester");
        saveContact(owner, "AxB", "Tester");
        saveContact(owner, "A%B", "Tester");

        Page<Contact> underscore = contactRepository.searchByOwner(
                owner.getId(),
                "A\\_B",
                null,
                null,
                PageRequest.of(0, 10, Sort.by("firstName"))
        );
        Page<Contact> percent = contactRepository.searchByOwner(
                owner.getId(),
                "A\\%B",
                null,
                null,
                PageRequest.of(0, 10, Sort.by("firstName"))
        );

        assertThat(underscore.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("A_B");
        assertThat(percent.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("A%B");
    }

    @Test
    void treatsEscapedBracketsAsLiteralCharacters() {
        User owner = saveUser("owner@example.com");
        saveContact(owner, "A[BC]D", "Tester");
        saveContact(owner, "ABD", "Tester");
        saveContact(owner, "ACD", "Tester");

        Page<Contact> result = contactRepository.searchByOwner(
                owner.getId(),
                "A\\[BC]D",
                null,
                null,
                PageRequest.of(0, 10, Sort.by("firstName"))
        );

        assertThat(result.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("A[BC]D");
    }

    @Test
    void paginatesAndSortsContacts() {
        User owner = saveUser("owner@example.com");
        saveContact(owner, "Carol", "Smith");
        saveContact(owner, "Alice", "Smith");
        saveContact(owner, "Bob", "Smith");

        Page<Contact> firstPage = contactRepository.searchByOwner(
                owner.getId(),
                null,
                null,
                null,
                PageRequest.of(0, 2, Sort.by("firstName"))
        );

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("Alice", "Bob");
    }

    @Test
    void searchByOwnerDoesNotReturnOtherUsersContacts() {
        User owner = saveUser("owner@example.com");
        User other = saveUser("other@example.com");
        saveContact(owner, "Alice", "Smith");
        saveContact(other, "Bob", "Smith");

        Page<Contact> result = contactRepository.searchByOwner(
                owner.getId(),
                null,
                null,
                null,
                PageRequest.of(0, 10, Sort.by("firstName"))
        );

        assertThat(result.getContent())
                .extracting(Contact::getFirstName)
                .containsExactly("Alice");
    }

    @Test
    void cascadeDeleteRemovesEmailsAndPhones() {
        User owner = saveUser("owner@example.com");
        Contact contact = saveContact(owner, "Jane", "Doe");

        contactRepository.delete(contact);
        contactRepository.flush();
        entityManager.clear();

        assertThat(contactRepository.findById(contact.getId())).isEmpty();
        assertThat(entityManager.getEntityManager()
                .createQuery("select count(e) from ContactEmail e", Long.class)
                .getSingleResult()).isZero();
        assertThat(entityManager.getEntityManager()
                .createQuery("select count(p) from ContactPhone p", Long.class)
                .getSingleResult()).isZero();
    }

    private User saveUser(String email) {
        return userRepository.saveAndFlush(new User("Owner", "User", email, "hash"));
    }

    private Contact saveContact(User owner, String firstName, String lastName) {
        Contact contact = new Contact(owner, firstName, lastName, "Title");
        contact.addEmail("work", firstName.toLowerCase(Locale.ROOT) + "@example.com");
        contact.addPhone("mobile", "+15551234567");
        return contactRepository.saveAndFlush(contact);
    }
}
