package com.tenpearls.contactmanagement.contact.repository;

import com.tenpearls.contactmanagement.contact.entity.Contact;
import com.tenpearls.contactmanagement.contact.entity.ContactEmail;
import com.tenpearls.contactmanagement.contact.entity.ContactPhone;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    Optional<Contact> findByIdAndOwnerId(Long id, Long ownerId);

    List<Contact> findAllByOwnerIdOrderByLastNameAscFirstNameAscIdAsc(Long ownerId);

    @Query("""
            select e from ContactEmail e
            where e.contact.owner.id = :ownerId
            order by e.id asc
            """)
    List<ContactEmail> findEmailsByOwnerId(@Param("ownerId") Long ownerId);

    @Query("""
            select p from ContactPhone p
            where p.contact.owner.id = :ownerId
            order by p.id asc
            """)
    List<ContactPhone> findPhonesByOwnerId(@Param("ownerId") Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from Contact c where c.id = :id and c.owner.id = :ownerId")
    Optional<Contact> findByIdAndOwnerIdForShare(@Param("id") Long id,
                                                 @Param("ownerId") Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contact c where c.id = :id and c.owner.id = :ownerId")
    Optional<Contact> findByIdAndOwnerIdForUpdate(@Param("id") Long id,
                                                  @Param("ownerId") Long ownerId);

    @Query("""
            select c from Contact c
            where c.owner.id = :ownerId
              and (:search is null
                   or lower(c.firstName) like lower(concat('%', :search, '%')) escape '\\'
                   or lower(c.lastName) like lower(concat('%', :search, '%')) escape '\\')
              and (:firstName is null
                   or lower(c.firstName) like lower(concat('%', :firstName, '%')) escape '\\')
              and (:lastName is null
                   or lower(c.lastName) like lower(concat('%', :lastName, '%')) escape '\\')
            """)
    Page<Contact> searchByOwner(
            @Param("ownerId") Long ownerId,
            @Param("search") String search,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            Pageable pageable
    );
}
