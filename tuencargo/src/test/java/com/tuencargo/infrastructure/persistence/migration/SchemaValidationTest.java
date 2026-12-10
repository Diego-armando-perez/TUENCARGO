package com.tuencargo.infrastructure.persistence.migration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Arranca Flyway sobre una base vacía y deja que Hibernate valide el esquema
 * con ddl-auto=validate, como ocurre en producción.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tuencargo-schema;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
class SchemaValidationTest {

    @Test
    void elEsquemaMigradoCoincideConLasEntidades() {
    }
}
