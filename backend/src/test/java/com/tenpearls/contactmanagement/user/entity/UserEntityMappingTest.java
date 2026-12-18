package com.tenpearls.contactmanagement.user.entity;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.tenpearls.contactmanagement.user.entity.User;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class UserEntityMappingTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void unicodeFieldsUseNvarchar() {
        SessionFactoryImplementor sessionFactory = entityManagerFactory.unwrap(SessionFactoryImplementor.class);
        EntityPersister user = sessionFactory.getMappingMetamodel().getEntityDescriptor(User.class);

        assertNvarchar(user, "firstName");
        assertNvarchar(user, "lastName");
        assertNvarchar(user, "loginIdentifier");
        assertNvarchar(user, "createdBy");
        assertNvarchar(user, "updatedBy");
    }

    private void assertNvarchar(EntityPersister user, String fieldName) {
        AttributeMapping mapping = user.findAttributeMapping(fieldName);
        assertThat(mapping.getSingleJdbcMapping().getJdbcType().getJdbcTypeCode())
                .isEqualTo(SqlTypes.NVARCHAR);
    }
}
