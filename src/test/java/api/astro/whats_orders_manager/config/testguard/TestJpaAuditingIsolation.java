package api.astro.whats_orders_manager.config.testguard;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.beans.factory.aspectj.AnnotationBeanConfigurerAspect;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.data.auditing.AuditingHandler;
import org.springframework.data.jpa.domain.support.AuditingBeanFactoryPostProcessor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * T-079 (P-141) — Aísla {@link AuditingEntityListener} por contexto de prueba.
 *
 * <p>Causa raíz: {@link AuditingEntityListener} está anotado con {@code @Configurable} (tejido por AspectJ), por lo que
 * su constructor invoca al singleton global de JVM {@link AnnotationBeanConfigurerAspect#aspectOf()}. Cualquier
 * contexto de prueba con {@code @EnableJpaAuditing} enlaza su {@code BeanFactory} a ese singleton. Si después arranca
 * un {@code @DataJpaTest} sin auditoría mientras ese contexto sigue abierto, Hibernate crea su
 * {@link AuditingEntityListener} vía {@code SpringBeanContainer}, el constructor tejido le inyecta el
 * {@code ObjectFactory<AuditingHandler>} del contexto ajeno y Hibernate lo cachea. Cuando el contexto ajeno es
 * expulsado de la caché de contextos de Spring y cerrado, el siguiente {@code @PrePersist}/{@code @PreUpdate} del
 * {@code @DataJpaTest} falla con {@code IllegalStateException: BeanFactory not initialized or already closed}.</p>
 *
 * <p>Este aislamiento evita el acoplamiento cruzado independientemente del tamaño de la caché o del orden de
 * ejecución:</p>
 * <ol>
 *   <li>Al procesar cualquier {@link AuditingEntityListener} creado por el {@code BeanFactory} del contexto, reenlaza
 *       su {@code auditingHandler} al {@link AuditingHandler} propio si el contexto tiene auditoría habilitada, o a un
 *       {@code ObjectFactory} sin efecto ({@code () -> null}) si no la tiene, sobrescribiendo cualquier referencia
 *       inyectada por el singleton global.</li>
 *   <li>En contextos sin {@code @EnableJpaAuditing}, limpia {@link AnnotationBeanConfigurerAspect} antes de instanciar
 *       singletons y el {@code EntityManagerFactory}, para que el constructor tejido no consulte un {@code BeanFactory}
 *       ajeno.</li>
 *   <li>Al completarse {@link ContextRefreshedEvent} o cerrarse {@link ContextClosedEvent} el contexto, desvincula su
 *       {@code BeanFactory} del singleton global {@link AnnotationBeanConfigurerAspect}.</li>
 * </ol>
 */
public final class TestJpaAuditingIsolation implements BeanPostProcessor {

    static final String JPA_AUDITING_HANDLER_BEAN_NAME = "jpaAuditingHandler";
    private static final ObjectFactory<AuditingHandler> NO_OP_HANDLER = () -> null;

    private final ConfigurableListableBeanFactory beanFactory;

    TestJpaAuditingIsolation(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    static void install(ConfigurableApplicationContext context) {
        ConfigurableListableBeanFactory beanFactory = context.getBeanFactory();
        beanFactory.addBeanPostProcessor(new TestJpaAuditingIsolation(beanFactory));
        context.addBeanFactoryPostProcessor(bf -> {
            if (!bf.containsBeanDefinition(AuditingBeanFactoryPostProcessor.BEAN_CONFIGURER_ASPECT_BEAN_NAME)) {
                clearGlobalConfigurerAspect();
            }
        });
        context.addApplicationListener(event -> {
            if ((event instanceof ContextRefreshedEvent refreshed && refreshed.getApplicationContext() == context)
                    || (event instanceof ContextClosedEvent closed && closed.getApplicationContext() == context)) {
                clearGlobalConfigurerAspect();
            }
        });
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof AuditingEntityListener listener) {
            rebindToOwnBeanFactory(listener);
        }
        return bean;
    }

    private void rebindToOwnBeanFactory(AuditingEntityListener listener) {
        String handlerBeanName = resolveOwnAuditingHandlerBeanName();
        if (handlerBeanName != null) {
            listener.setAuditingHandler(() -> beanFactory.getBean(handlerBeanName, AuditingHandler.class));
        } else {
            listener.setAuditingHandler(NO_OP_HANDLER);
        }
    }

    private String resolveOwnAuditingHandlerBeanName() {
        if (beanFactory.containsBean(JPA_AUDITING_HANDLER_BEAN_NAME)) {
            return JPA_AUDITING_HANDLER_BEAN_NAME;
        }
        String[] names = BeanFactoryUtils.beanNamesForTypeIncludingAncestors(
                beanFactory, AuditingHandler.class, true, false);
        return names.length > 0 ? names[0] : null;
    }

    static void clearGlobalConfigurerAspect() {
        if (AnnotationBeanConfigurerAspect.hasAspect()) {
            AnnotationBeanConfigurerAspect.aspectOf().destroy();
        }
    }
}
