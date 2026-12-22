package com.tenpearls.contactmanagement.contact.entity;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ContactEntityMappingTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void unicodeFieldsUseNvarchar() {
        SessionFactoryImplementor sessionFactory =
                entityManagerFactory.unwrap(SessionFactoryImplementor.class);

        EntityPersister contact = sessionFactory.getMappingMetamodel()
                .getEntityDescriptor(Contact.class);
        assertNvarchar(contact, "firstName");
        assertNvarchar(contact, "lastName");
        assertNvarchar(contact, "title");
        assertNvarchar(contact, "createdBy");
        assertNvarchar(contact, "updatedBy");

        EntityPersister contactEmail = sessionFactory.getMappingMetamodel()
                .getEntityDescriptor(ContactEmail.class);
        assertNvarchar(contactEmail, "label");
        assertNvarchar(contactEmail, "email");

        EntityPersister contactPhone = sessionFactory.getMappingMetamodel()
                .getEntityDescriptor(ContactPhone.class);
        assertNvarchar(contactPhone, "label");
        assertNvarchar(contactPhone, "phone");
    }

    private void assertNvarchar(EntityPersister entity, String fieldName) {
        AttributeMapping mapping = entity.findAttributeMapping(fieldName);
        assertThat(mapping.getSingleJdbcMapping().getJdbcType().getJdbcTypeCode())
                .isEqualTo(SqlTypes.NVARCHAR);
    }
}
