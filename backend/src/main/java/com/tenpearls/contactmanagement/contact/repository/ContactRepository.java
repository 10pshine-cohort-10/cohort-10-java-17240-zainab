package com.tenpearls.contactmanagement.contact.repository;

import com.tenpearls.contactmanagement.contact.entity.Contact;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    Optional<Contact> findByIdAndOwnerId(Long id, Long ownerId);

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
