package api.astro.whats_orders_manager.config.testguard;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Metamodel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.aspectj.AnnotationBeanConfigurerAspect;
import org.springframework.beans.factory.config.ObjectFactoryCreatingFactoryBean;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.auditing.AuditingHandler;
import org.springframework.data.jpa.domain.support.AuditingBeanFactoryPostProcessor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.data.jpa.repository.config.JpaMetamodelMappingContextFactoryBean;
import org.springframework.test.context.ContextCustomizerFactory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-079 (P-141) — Prueba la causa raíz de la dependencia del orden en la suite: {@link AuditingEntityListener}
 * tejido con AspectJ no debe retener el {@code BeanFactory} de otro contexto ya expulsado/cerrado, independientemente
 * del tamaño de la caché de contextos de Spring.
 */
@DisplayName("T-079 (P-141) — aislamiento de AuditingEntityListener entre contextos de prueba")
class TestJpaAuditingIsolationTest {

    static class EntidadAuditada {
        @CreatedDate
        LocalDateTime createdAt;

        @LastModifiedDate
        LocalDateTime updatedAt;
    }

    @AfterEach
    void limpiarSingletonAspectJ() {
        TestJpaAuditingIsolation.clearGlobalConfigurerAspect();
    }

    private static AnnotationConfigApplicationContext nuevoContextoConAuditoria(boolean conAislamiento) {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        if (conAislamiento) {
            TestJpaAuditingIsolation.install(ctx);
        }

        // Replica exactamente los beans de infraestructura que registra JpaAuditingRegistrar (@EnableJpaAuditing)
        RootBeanDefinition aspectDef = new RootBeanDefinition();
        aspectDef.setBeanClassName(AnnotationBeanConfigurerAspect.class.getName());
        aspectDef.setFactoryMethodName("aspectOf");
        ctx.registerBeanDefinition(AuditingBeanFactoryPostProcessor.BEAN_CONFIGURER_ASPECT_BEAN_NAME, aspectDef);

        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        Metamodel metamodel = mock(Metamodel.class);
        when(metamodel.getManagedTypes()).thenReturn(Set.of());
        when(emf.getMetamodel()).thenReturn(metamodel);
        ctx.registerBean("entityManagerFactory", EntityManagerFactory.class, () -> emf);

        ctx.registerBeanDefinition("jpaMappingContext",
                new RootBeanDefinition(JpaMetamodelMappingContextFactoryBean.class));

        BeanDefinitionBuilder handlerBuilder = BeanDefinitionBuilder
                .rootBeanDefinition(AuditingHandler.class)
                .setFactoryMethod("from")
                .addConstructorArgReference("jpaMappingContext");
        ctx.registerBeanDefinition(TestJpaAuditingIsolation.JPA_AUDITING_HANDLER_BEAN_NAME,
                handlerBuilder.getBeanDefinition());

        BeanDefinitionBuilder objectFactoryBuilder = BeanDefinitionBuilder
                .rootBeanDefinition(ObjectFactoryCreatingFactoryBean.class)
                .addPropertyValue("targetBeanName", TestJpaAuditingIsolation.JPA_AUDITING_HANDLER_BEAN_NAME);

        BeanDefinitionBuilder listenerBuilder = BeanDefinitionBuilder
                .rootBeanDefinition(AuditingEntityListener.class)
                .addPropertyValue("auditingHandler", objectFactoryBuilder.getBeanDefinition());
        ctx.registerBeanDefinition(AuditingEntityListener.class.getName(), listenerBuilder.getBeanDefinition());

        ctx.refresh();
        return ctx;
    }

    @Test
    @DisplayName("Cerrar un contexto con @EnableJpaAuditing no rompe un contexto sin auditoría aislado")
    void cerrarContextoConAuditoria_noRompeContextoSinAuditoriaAislado() {
        AnnotationConfigApplicationContext contextoAuditoria = nuevoContextoConAuditoria(false);
        AnnotationConfigApplicationContext contextoSinAuditoria = new AnnotationConfigApplicationContext();
        try {
            // 1. Reproducción de la causa raíz SIN aislamiento: el constructor tejido captura el BeanFactory ajeno.
            AuditingEntityListener listenerSinAislamiento = new AuditingEntityListener();

            // 2. Contexto tipo @DataJpaTest (sin auditoría) con nuestro aislamiento instalado.
            TestJpaAuditingIsolation.install(contextoSinAuditoria);
            contextoSinAuditoria.refresh();

            // Incluso si el singleton global volviera a apuntar al contexto de auditoría antes de createBean(),
            // el BeanPostProcessor del contexto sin auditoría debe sobrescribir la referencia ajena.
            AnnotationBeanConfigurerAspect.aspectOf().setBeanFactory(contextoAuditoria.getBeanFactory());
            AuditingEntityListener listenerAislado = contextoSinAuditoria.getBeanFactory()
                    .createBean(AuditingEntityListener.class);

            // 3. Simula expulsión LRU de la caché de Spring: se cierra el contexto de auditoría.
            contextoAuditoria.close();

            // Sin aislamiento, tocar la entidad falla exactamente porque el contexto ajeno ya está cerrado.
            EntidadAuditada entidadSinAislamiento = new EntidadAuditada();
            assertThatThrownBy(() -> listenerSinAislamiento.touchForCreate(entidadSinAislamiento))
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("closed");

            // Con aislamiento, el contexto sin auditoría nunca retuvo el BeanFactory expulsado.
            EntidadAuditada entidadAislada = new EntidadAuditada();
            assertThatCode(() -> {
                listenerAislado.touchForCreate(entidadAislada);
                listenerAislado.touchForUpdate(entidadAislada);
            }).doesNotThrowAnyException();
            assertThat(entidadAislada.createdAt).isNull();
            assertThat(entidadAislada.updatedAt).isNull();
        } finally {
            if (contextoSinAuditoria.isActive()) {
                contextoSinAuditoria.close();
            }
            if (contextoAuditoria.isActive()) {
                contextoAuditoria.close();
            }
        }
    }

    @Test
    @DisplayName("Al refrescar un contexto con auditoría, el singleton global de AspectJ queda limpio")
    void trasRefresh_singletonGlobalQuedaDesvinculado() {
        AnnotationConfigApplicationContext contextoAuditoria = nuevoContextoConAuditoria(true);
        try {
            // Incluso fuera de cualquier BeanPostProcessor, un listener instanciado después del refresh
            // no debe heredar el BeanFactory del contexto ya refrescado.
            AuditingEntityListener listenerExterno = new AuditingEntityListener();
            contextoAuditoria.close();

            EntidadAuditada entidad = new EntidadAuditada();
            assertThatCode(() -> listenerExterno.touchForCreate(entidad)).doesNotThrowAnyException();
            assertThat(entidad.createdAt).isNull();
        } finally {
            if (contextoAuditoria.isActive()) {
                contextoAuditoria.close();
            }
        }
    }

    @Test
    @DisplayName("Un contexto con @EnableJpaAuditing sigue auditando createdAt/updatedAt aunque otro contexto cierre")
    void contextoConAuditoria_sigueAuditandoTrasCierreDeOtroContexto() {
        AnnotationConfigApplicationContext contextoA = nuevoContextoConAuditoria(true);
        AnnotationConfigApplicationContext contextoB = nuevoContextoConAuditoria(true);
        try {
            AuditingEntityListener listenerAntesDeCierre = contextoA.getBeanFactory()
                    .createBean(AuditingEntityListener.class);

            // Se cierra contextoB (invoca destroy() sobre el singleton global AnnotationBeanConfigurerAspect).
            contextoB.close();

            // Tanto un listener ya creado como uno creado después en contextoA deben auditar usando contextoA.
            AuditingEntityListener listenerDespuesDeCierre = contextoA.getBeanFactory()
                    .createBean(AuditingEntityListener.class);

            EntidadAuditada entidad1 = new EntidadAuditada();
            listenerAntesDeCierre.touchForCreate(entidad1);
            listenerAntesDeCierre.touchForUpdate(entidad1);
            assertThat(entidad1.createdAt).isNotNull();
            assertThat(entidad1.updatedAt).isNotNull();

            EntidadAuditada entidad2 = new EntidadAuditada();
            listenerDespuesDeCierre.touchForCreate(entidad2);
            listenerDespuesDeCierre.touchForUpdate(entidad2);
            assertThat(entidad2.createdAt).isNotNull();
            assertThat(entidad2.updatedAt).isNotNull();
        } finally {
            if (contextoB.isActive()) {
                contextoB.close();
            }
            if (contextoA.isActive()) {
                contextoA.close();
            }
        }
    }

    @Test
    @DisplayName("La fábrica está registrada en META-INF/spring.factories y produce customizers iguales")
    void fabricaRegistradaYCustomizersIguales() {
        List<ContextCustomizerFactory> factories = SpringFactoriesLoader.loadFactories(
                ContextCustomizerFactory.class, getClass().getClassLoader());
        assertThat(factories)
                .anyMatch(TestDataSourceGuardContextCustomizerFactory.class::isInstance)
                .anyMatch(TestJpaAuditingIsolationContextCustomizerFactory.class::isInstance);

        var factory = new TestJpaAuditingIsolationContextCustomizerFactory();
        var c1 = factory.createContextCustomizer(Object.class, List.of());
        var c2 = factory.createContextCustomizer(String.class, List.of());
        assertThat(c1).isEqualTo(c2);
        assertThat(c1.hashCode()).isEqualTo(c2.hashCode());
    }
}
