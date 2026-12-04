package testsupport.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.ducami.auth.common.persistence.BaseEntity;
import com.ducami.auth.infra.jpa.JpaAuditingConfig;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.Transactional;

@SpringJUnitConfig(BaseEntityTest.FixtureConfig.class)
@TestPropertySource(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:auditing",
            "spring.jpa.hibernate.ddl-auto=create-drop"
        })
@Transactional
class BaseEntityTest {

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration({
        DataSourceAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class
    })
    @Import(JpaAuditingConfig.class)
    @EntityScan(basePackageClasses = AuditProbeEntity.class)
    static class FixtureConfig {}

    @Entity(name = "AuditProbe")
    static class AuditProbeEntity extends BaseEntity {
        @Id private Long id;
        private String label;

        protected AuditProbeEntity() {}
    }

    @PersistenceContext private EntityManager entityManager;
    @MockitoBean private Clock clock;

    @Test
    void timestamps_insertThenUpdate_preserveCreationTime() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        Instant modified = created.plusSeconds(60);
        when(clock.instant()).thenReturn(created);
        var probe = new AuditProbeEntity();
        probe.id = 1L;
        probe.label = "first";
        entityManager.persist(probe);
        entityManager.flush();
        entityManager.clear();

        var stored = entityManager.find(AuditProbeEntity.class, 1L);
        assertThat(stored.getCreatedAt()).isEqualTo(created);
        assertThat(stored.getUpdatedAt()).isEqualTo(created);

        when(clock.instant()).thenReturn(modified);
        stored.label = "second";
        entityManager.flush();
        entityManager.clear();

        var updated = entityManager.find(AuditProbeEntity.class, 1L);
        assertThat(updated.getCreatedAt()).isEqualTo(created);
        assertThat(updated.getUpdatedAt()).isEqualTo(modified);
    }
}
