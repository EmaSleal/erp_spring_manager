package api.astro.whats_orders_manager.config.testguard;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import java.util.List;

/**
 * T-079 (P-141) — Instala {@link TestJpaAuditingIsolation} en todos los contextos de prueba de Spring
 * ({@code @SpringBootTest}, {@code @DataJpaTest}, {@code @WebMvcTest}...). Registrada en
 * {@code src/test/resources/META-INF/spring.factories}.
 */
public class TestJpaAuditingIsolationContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass,
                                                     List<ContextConfigurationAttributes> configAttributes) {
        return new AuditingIsolationCustomizer();
    }

    /** Sin estado: todas las instancias son iguales para no fragmentar la caché de contextos de Spring. */
    static final class AuditingIsolationCustomizer implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration config) {
            TestJpaAuditingIsolation.install(context);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof AuditingIsolationCustomizer;
        }

        @Override
        public int hashCode() {
            return AuditingIsolationCustomizer.class.hashCode();
        }
    }
}
