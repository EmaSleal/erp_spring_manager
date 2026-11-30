-- ============================================
-- WHATSAPP INTEGRATION (Sprint 3): mensaje_whatsapp y plantilla_whatsapp
-- ============================================
-- SOLO REFERENCIA. Flyway (src/main/resources/db/migration) es la fuente de verdad del esquema;
-- este script no se ejecuta en el despliegue. Corregido en T-067 (P-071): la versión original usaba
-- columnas inexistentes (fecha_creacion/fecha_actualizacion) y omitía id_usuario, nombre_plantilla,
-- metadata y las columnas de auditoría. El DDL de abajo es el de las entidades MensajeWhatsApp y
-- PlantillaWhatsApp tal como lo genera Hibernate (verificado contra el volcado de 2026-11-18).
-- Requiere MySQL 8.0+ (JSON) y las tablas usuario.
-- ============================================

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS `mensaje_whatsapp`;
DROP TABLE IF EXISTS `plantilla_whatsapp`;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE `mensaje_whatsapp` (
  `id_mensaje` bigint NOT NULL AUTO_INCREMENT,
  `create_by` int DEFAULT NULL,
  `create_date` datetime(6) DEFAULT NULL,
  `error` text,
  `estado` enum('ENTREGADO','ENVIADO','FALLIDO','LEIDO','PENDIENTE') NOT NULL,
  `fecha_entrega` datetime(6) DEFAULT NULL,
  `fecha_envio` datetime(6) NOT NULL,
  `fecha_lectura` datetime(6) DEFAULT NULL,
  `id_mensaje_whatsapp` varchar(255) DEFAULT NULL,
  `id_usuario` int DEFAULT NULL,
  `mensaje` text,
  `metadata` json DEFAULT NULL,
  `nombre_plantilla` varchar(50) DEFAULT NULL,
  `telefono` varchar(20) NOT NULL,
  `tipo` enum('ENVIADO','RECIBIDO') NOT NULL,
  `update_by` int DEFAULT NULL,
  `update_date` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id_mensaje`),
  KEY `idx_telefono_fecha` (`telefono`,`fecha_envio`),
  KEY `idx_usuario` (`id_usuario`),
  KEY `idx_estado` (`estado`),
  KEY `idx_tipo` (`tipo`),
  KEY `idx_mensaje_whatsapp` (`id_mensaje_whatsapp`),
  KEY `idx_fecha_envio` (`fecha_envio`),
  CONSTRAINT `FKlcp0wji8r3n2xf9q09lbwjc0c` FOREIGN KEY (`id_usuario`) REFERENCES `usuario` (`id_usuario`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `plantilla_whatsapp` (
  `id_plantilla` int NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `categoria` enum('AUTHENTICATION','MARKETING','UTILITY') NOT NULL,
  `codigo_meta` varchar(50) NOT NULL,
  `contenido` text NOT NULL,
  `create_by` int DEFAULT NULL,
  `create_date` datetime(6) DEFAULT NULL,
  `estado_meta` enum('APPROVED','PENDING','REJECTED') NOT NULL,
  `fecha_aprobacion` datetime(6) DEFAULT NULL,
  `idioma` varchar(10) NOT NULL,
  `nombre` varchar(50) NOT NULL,
  `parametros` json DEFAULT NULL,
  `template_id` varchar(50) DEFAULT NULL,
  `update_by` int DEFAULT NULL,
  `update_date` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id_plantilla`),
  UNIQUE KEY `UK3upe4eu1mo2p6q8ckfow7y5h8` (`nombre`),
  KEY `idx_nombre` (`nombre`),
  KEY `idx_codigo_meta` (`codigo_meta`),
  KEY `idx_estado` (`estado_meta`),
  KEY `idx_activo` (`activo`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Plantillas aprobadas por Meta (Fase 0, 26 oct 2025)
INSERT INTO `plantilla_whatsapp` (`id_plantilla`,`activo`,`categoria`,`codigo_meta`,`contenido`,`create_by`,`create_date`,`estado_meta`,`fecha_aprobacion`,`idioma`,`nombre`,`parametros`,`template_id`,`update_by`,`update_date`) VALUES (1,_binary '','UTILITY','factura_generada','Hola {{1}}, tu factura #{{2}} por {{3}} ha sido generada.\n\n📅 Fecha de vencimiento: {{4}}\n🔗 Ver detalles: {{5}}\n\nGracias por tu preferencia.',NULL,NULL,'APPROVED','2025-10-27 01:08:57.000000','es_CRI','factura_generada','[\"nombre_cliente\", \"numero_factura\", \"monto\", \"fecha_vencimiento\", \"url_detalle\"]',NULL,NULL,NULL),(2,_binary '','UTILITY','recordatorio_pago','Hola {{1}},\n\n🔔 Recordatorio amistoso:\nTu factura #{{2}} por {{3}} vence {{4}}.\n\n💳 Puedes realizar el pago en:\n{{5}}\n\n¿Tienes alguna pregunta? Responde a este mensaje.',NULL,NULL,'APPROVED','2025-10-27 01:08:57.000000','es_CRI','recordatorio_pago','[\"nombre_cliente\", \"numero_factura\", \"monto\", \"fecha_vencimiento\", \"metodos_pago\"]',NULL,NULL,NULL),(3,_binary '','UTILITY','pago_recibido','✅ ¡Pago confirmado!\n\nHola {{1}}, hemos recibido tu pago de {{2}} por la factura #{{3}}.\n\n📅 Fecha de pago: {{4}}\n💳 Método: {{5}}\n\nGracias por tu puntualidad.',NULL,NULL,'APPROVED','2025-10-27 01:08:57.000000','es_CRI','pago_recibido','[\"nombre_cliente\", \"monto\", \"numero_factura\", \"fecha_pago\", \"metodo_pago\"]',NULL,NULL,NULL),(4,_binary '','UTILITY','factura_vencida','⚠️ Factura vencida\n\nHola {{1}},\n\nLa factura #{{2}} por {{3}} venció el {{4}}.\n\nPor favor, realiza el pago a la brevedad para evitar cargos adicionales.\n\n📞 ¿Necesitas ayuda? Contáctanos respondiendo este mensaje.',NULL,NULL,'APPROVED','2025-10-27 01:08:57.000000','es_CRI','factura_vencida','[\"nombre_cliente\", \"numero_factura\", \"monto\", \"fecha_vencimiento\"]',NULL,NULL,NULL),(5,_binary '','MARKETING','bienvenida_cliente','¡Bienvenido/a {{1}}! 👋\n\nGracias por confiar en nosotros. A partir de ahora recibirás notificaciones de tus facturas y pedidos por WhatsApp.\n\n✨ Beneficios:\n• Alertas de facturas\n• Recordatorios de pago\n• Atención personalizada\n\nResponde \"AYUDA\" para ver opciones disponibles.',NULL,NULL,'APPROVED','2025-10-27 01:08:57.000000','es_CRI','bienvenida_cliente','[\"nombre_cliente\"]',NULL,NULL,NULL);
