# Notas de crédito por error material (códigos 13, 14 y 15, Anexo v4.4): fecha contable, período fiscal y diseño del módulo

Su sistema debe separar dos atributos en cada documento. El primero es la fecha contable del asiento, que corresponde a la fecha de emisión de la nota o de un período abierto. El segundo es el período fiscal de atribución, que para los códigos 13 y 14 es el mes de la factura original. Fechar el asiento de los códigos 13 y 15 en el mes original, como hace hoy, mezcla las dos dimensiones y no es la práctica óptima. Para el código 15 es además un error de lectura de la norma, porque el Anexo no le asigna atribución al período original.

## TL;DR
- **La premisa se confirma casi por completo.** Los códigos 13, 14 y 15 existen con esa numeración en la Nota 9 del Anexo v4.4 (bitácora del 22/04/2026), y su implementación es obligatoria desde el 1/11/2026. Hay una precisión: la regla de período no está en una nota al pie numerada, sino en un bloque de texto bajo la tabla. Ese texto atribuye al período del comprobante modificado solo los códigos 13 y 14. El 15 no tiene esa regla; únicamente se define como la referencia del comprobante que sustituye a uno anulado con 13.
- **La atribución al período original es una regla de declaración (IVA), no una orden de reabrir la contabilidad.** Si el mes original ya fue declarado, la vía es una declaración rectificativa de ese mes (art. 130 del Código de Normas y Procedimientos Tributarios, CNPT). Si la rectificativa resulta en más impuesto, se pagan intereses y la multa por morosidad del 1% mensual, con tope de 20% (arts. 80 y 80 bis). Si la inexactitud se subsana espontáneamente, la sanción del art. 81 se reduce 75% u 80% (art. 88).
- **Recomendación de diseño:** cada documento lleva dos campos, `fecha_contable` y `periodo_fiscal_atribucion`. Los meses cerrados no se reabren. El asiento se registra en el período abierto, enlazado al original, y el módulo de impuestos agrupa por período de atribución. Cuando el período de atribución ya fue declarado, el sistema genera una alerta de rectificativa. El código 15 se atribuye a su propia fecha de emisión.

## Hallazgos clave

### 1. Qué existe realmente en la norma (verificación de las premisas)

**Fechas de vigencia.** Hay que distinguir dos fechas:
- **Versión 4.4.** Se creó con la resolución MH-DGT-RES-0027-2024, publicada en La Gaceta el 19/11/2024.\[1\] El propio Anexo indica: "Rige a partir del 01 de setiembre del 2025, a partir de dicha fecha se deroga la Versión 4.3".\[2\]
- **Ajuste de códigos.** No es una versión nueva. Es la "Bitácora de Ajustes al 22/04/2026", cuyo punto 4 dice: "Se incluyen en la nota 9 los códigos 13, 14, 15, 16 y 17 y se ajusta el código 12 para la correcta aplicación de los efectos contables del crédito indicado".\[2\]
- **Obligatoriedad del ajuste.** El comunicado oficial de la DGT establece que "Los nuevos códigos deberán implementarse en los sistemas de emisión de comprobantes electrónicos a partir del 1.º de noviembre del presente año", con uso anticipado permitido. El mismo comunicado indica que el ajuste ya estaba disponible en los ambientes de pruebas (STAG) y de producción.\[3\]\[4\]\[5\]

En resumen, "versión 4.4 vigente desde el 1 de noviembre de 2026" es impreciso: la v4.4 rige desde el 1/09/2025, y lo que es obligatorio desde el 1/11/2026 es el ajuste de códigos.\[6\]\[7\]

**Tabla de la Nota 9 (pág. 73 del Anexo), códigos relevantes:**

| Código | Descripción literal |
|---|---|
| 01 | Anula Documento de Referencia |
| 02 | Corrige monto |
| 06 | Devolución de mercancía |
| 07 | Sustituye comprobante electrónico |
| 12 | Nota de crédito financiera por exoneración posterior a la facturación |
| 13 | Anula documento de referencia por error material |
| 14 | Corrige monto por error material |
| 15 | Sustituye comprobante electrónico por error material |
| 16 | Sustituye comprobante electrónico rechazado |
| 17 | Pago a comprobante electrónico (exclusivo del REP, nota al pie 35) |

El código 03 no existe.\[8\]

**Texto literal de la regla de período.** No es una nota al pie numerada, como suponía el usuario. Es un bloque titulado "Nota: Tratamiento de códigos para notas de crédito y débito según su efecto contable en las declaraciones autoliquidativas":

1. «Los códigos "01", "02" y "06", cuando se utilizan en las notas de crédito o débito, deben reflejar su efecto contable en el mismo período en el cual se generó la nota de crédito. En el caso del código "01", cuando sea necesario generar un nuevo comprobante electrónico deberá indicar en el apartado de referencia de este último el código "07" […]. Para este comprobante electrónico se deberá de reflejar su efecto contable en el mismo período en el cual se generó.»\[9\]
2. «Los códigos "13" y "14", cuando se utilizan en las notas de crédito o débito, deben reflejar su efecto contable en el mismo período del comprobante electrónico que se está modificando mediante la nota de crédito o débito. En el caso del código "13", cuando sea necesario generar un nuevo comprobante electrónico deberá indicar en el apartado de referencia de este último el código "15" […].»\[2\]\[10\]\[11\]
3. El código 12 refleja su efecto «en el mismo período en el cual se generó la nota de crédito».\[2\]\[10\]\[11\]

**Código 15: el Anexo no le asigna atribución al período original.** La norma solo dice que el comprobante sustituto lleva la referencia 15.\[12\] Para el 07, el sustituto del 01, sí aclara que el efecto va al período en que se genera. Para el 15 no hay frase equivalente, en ninguno de los dos sentidos.

Las fuentes secundarias se dividen:
- El Colegio de Contadores Públicos, según reprodujo El Mundo, sostuvo que el efecto va al período original cuando se usan los códigos 13 y 14 "(y en el flujo de corrección por error material con el 15)".\[4\] El Financiero lo afirma también para el 15.\[13\]
- Proveedores como Facturaencr asignan al 15 el período "del comprobante nuevo".\[14\]

**Posición:** prevalece el texto del Anexo. La factura sustituta es un comprobante nuevo, con fecha y clave del día en que se emite. El Anexo exige que la FechaEmision no sea anterior ni posterior a la fecha de generación.\[2\] Atribuirla a un mes anterior contradice su propia clave numérica y no tiene respaldo literal. Si la DGT publica un criterio distinto, conviene que sea un parámetro configurable.

**Otras reglas del Anexo útiles para validar el módulo:**
- "Toda corrección de un documento electrónico debe ser realizada vía nota de crédito o débito electrónica ya que no se permite la modificación ni la eliminación del mismo".\[2\]\[15\]
- La suma de notas de crédito no puede superar el monto del comprobante de referencia más las notas de débito que se le hayan emitido.\[2\]
- La fecha de referencia no puede tener más de 10 años de antigüedad.\[2\]
- No confunda el "código 13 de la nota 10" (tipo de documento, "Facturación mes vencido") con el 13 de la nota 9.\[2\]\[14\]

**Reglamento de Comprobantes Electrónicos (Decreto 44739-H, art. 10).** Los comprobantes válidamente emitidos no se anulan directamente; sus efectos se modifican con notas de crédito o débito y el original permanece inalterable.\[16\]\[17\]\[18\]\[19\] Si Hacienda rechaza un comprobante, este carece de validez y no se emite nota de crédito.\[20\] Se emite uno nuevo, que hoy lleva la referencia 16.\[8\]\[21\]\[22\]\[23\]

### 2. Tratamiento contable vs. tratamiento fiscal

**La norma tributaria no gobierna el libro contable.** El Anexo usa la expresión "efecto contable […] en las declaraciones autoliquidativas". Esa redacción la sitúa en el plano de la declaración: el comunicado de la DGT habla de "reflejar su efecto contable en el período que corresponda" para efectos de "cumplimiento tributario".\[3\]\[5\] La contabilidad financiera se rige por las NIIF, o por la NIIF para PYMES adoptada por el Colegio de Contadores Públicos de Costa Rica mediante la Circular 21-2018.\[24\]\[25\]

**Qué dicen las NIIF:**
- **Error en un período intermedio del mismo ejercicio, con estados aún no emitidos.** La NIC 8 indica que los errores del período corriente descubiertos en ese mismo período "se corregirán antes de que los estados financieros sean autorizados para la emisión".\[26\]\[27\] El ajuste puede registrarse en el mes en que se detecta sin que el estado anual quede mal. Si la empresa emite estados mensuales a terceros (bancos, casa matriz), deberá evaluar materialidad.
- **Error de un ejercicio ya cerrado con estados emitidos.** Si es material, se corrige por reexpresión retroactiva, no contra el resultado del período corriente. La NIC 8 dice que el efecto «no se incluirá en el resultado del periodo en el que se descubra el error».\[28\]\[29\]\[30\] Esto se hace con un asiento contra utilidades acumuladas en el período abierto y reexpresando las cifras comparativas; no se reabre el libro cerrado.
- **NIIF 15.** El ingreso corresponde al precio de la transacción efectivamente pactado. Una nota 13 o 14 corrige un dato mal documentado, no un cambio de contraprestación. Una devolución (06) o un descuento posterior (02) sí son hechos del período en que ocurren.

**Conclusión contable:** registrar la reversión con fecha de la factura original dentro de un mes cerrado no es necesario ni recomendable. Altera saldos ya reportados, rompe la integridad del cierre y contradice la NIC 8 para ejercicios cerrados, que exige reexpresión controlada y no reescritura del libro. Lo que la norma fiscal exige es que la declaración del IVA del mes original refleje la corrección. Eso se cumple con el campo de período de atribución, no con la fecha del asiento.

**Matiz sobre el Colegio de Contadores.** El Colegio advirtió que estas correcciones "deben reflejarse en el período correspondiente al comprobante original", lo que "puede tener implicaciones cuando se trata de períodos contables ya cerrados o de declaraciones tributarias previamente presentadas".\[4\] La advertencia es razonable como alerta de riesgo. No constituye un pronunciamiento técnico que obligue a reabrir libros, y no localicé una circular formal del Colegio sobre este punto.

### 3. Mes ya declarado: rectificativa en TRIBU-CR

- **Vía correcta.** Para los códigos 13 y 14 que afectan un mes ya declarado, corresponde una declaración rectificativa del formulario 150 de ese mes.\[10\]\[12\] Ajustarlo en la declaración del mes en curso contradice el punto 2 de la Nota 9.
- **Art. 130 CNPT.** Al rectificar se debe presentar «una nueva declaración en los medios que defina la Administración Tributaria, y deberán cancelar un tributo mayor cuando corresponda, junto con sus accesorios, tales como intereses fijados para el pago fuera de plazo». Toda declaración posterior se considera rectificación de la inicial o de la última.\[31\] Una vez notificado el inicio de un procedimiento fiscalizador sobre ese impuesto y período, ya no procede presentar rectificativa; solo cabe una petición sujeta a aprobación.\[32\]
- **Plazo cuando la rectificativa disminuye el impuesto.** El Reglamento de Procedimiento Tributario establece que las rectificativas que disminuyen el tributo o aumentan el saldo a favor «deberán presentarse dentro del plazo de prescripción establecido en el artículo 51» del CNPT.\[31\]\[33\] Una nota 13 o 14 de crédito sobre un mes declarado normalmente disminuye el débito y genera saldo a favor, sin recargos.
- **Rectificativa que aumenta el impuesto** (típicamente una nota de débito con código 14). Genera:
  - Intereses.
  - Multa por morosidad de los arts. 80 y 80 bis: 1% por mes o fracción, con tope de 20%.\[34\] Según la tabla de Hacienda actualizada a enero 2026, esta multa "no tiene reducción".\[35\]
  - Eventualmente, la sanción por inexactitud del art. 81. Esta admite reducción del 75%, u 80% si se autoliquida y paga, cuando se subsana espontáneamente antes de cualquier actuación de la Administración (art. 88).\[34\]\[36\] Las sanciones se autoliquidan en el formulario D-176 de TRIBU-CR.\[35\]
- **Opinión profesional.** Silvia Castro, socia de Impuestos de Despacho Carvajal, señaló que el contribuyente podría tener que revisar una declaración ya presentada y "eventualmente rectificarla". Según el resultado, habrá una diferencia por pagar con intereses o un saldo a favor.\[7\]\[10\]
- **Prellenado de TRIBU-CR: punto no resuelto.** Hay fuentes de proveedores que afirman que el formulario 150 viene prellenado con los comprobantes 4.4,\[37\]\[38\] y otras que en mayo de 2026 decían que el prellenado aún no era automático.\[37\]\[39\] **No encontré documentación oficial de Hacienda que explique cómo TRIBU-CR reasigna las notas 13 y 14 al período original, ni si genera automáticamente una rectificativa.** Su sistema no debe depender de ese comportamiento: conviene que calcule y reporte por su cuenta el efecto por período de atribución.
- **Zona gris adicional.** Si el error se detecta dentro del mismo mes de la factura, la Nota 9 no indica si debe usarse 13/14 o 01/02.\[10\] El efecto práctico es idéntico, porque el período es el mismo, pero conviene fijar una política interna.

### 4. Cierre de períodos: buenas prácticas de diseño

- **No reabrir.** Reabrir períodos para insertar asientos rompe cierres conciliados, reportes ya emitidos y la pista de auditoría. Debe ser una excepción con autorización del contador, nunca un flujo automático.
- **Dos dimensiones de fecha.** Separe:
  - `fecha_contable`: el período del libro mayor. Si la fecha de la nota cae en un período cerrado, se usa el primer período abierto.
  - `periodo_fiscal_atribucion` (AAAA-MM): lo calcula el sistema según el código de referencia.

  Es el mismo patrón que siguen los ERP con "fecha de IVA" distinta de la fecha de contabilización.
- **Libro de IVA (subledger) por período de atribución.** El reporte del formulario 150 se arma agrupando por `periodo_fiscal_atribucion`, no por fecha contable. Así el mes original muestra el monto corregido aunque el asiento esté en noviembre.
- **Estado de declaración por período.** Mantenga una tabla con el estado de cada mes: abierto, declarado o rectificado. Si entra una nota 13 o 14 con atribución a un período "declarado", el sistema genera un caso de rectificativa con el delta de débito o crédito por tarifa, una estimación de intereses y multa si el saldo es a pagar, y un flujo de aprobación.
- **Cuenta puente.** Registre el efecto fiscal en una cuenta transitoria, "IVA por rectificar período anterior", hasta que se presente la rectificativa. Así el saldo de IVA por pagar del mes en curso no queda distorsionado.
- **Ejercicios cerrados.** Si el período de atribución pertenece a un ejercicio fiscal cerrado, ofrezca la opción de imputar la contrapartida a utilidades acumuladas (NIC 8) en lugar de a ingresos del período, según decida el contador.
- **Trazabilidad.** Cada nota y cada sustituto guardan la clave de 50 dígitos del original, el motivo documentado del error material, el usuario que la emitió y el vínculo 13→15.\[40\] El sistema debe impedir que una nota 13 sin sustituto quede "huérfana" sin decisión explícita.
- **Validación del código.** Una advertencia (no un bloqueo) cuando se elige 13 o 14 sobre una factura del mismo mes, y una confirmación obligatoria cuando se elige 13 o 14 sobre un mes declarado, porque esa elección dispara una rectificativa. Elegir 02 donde corresponde 14 pasa la validación de Hacienda pero deja el efecto en el período equivocado.\[9\]\[41\]

## Recomendaciones: reglas de configuración

| Código | Documento | `fecha_contable` | `periodo_fiscal_atribucion` | Acción adicional |
|---|---|---|---|---|
| 01 Anula | NC | Fecha de la nota | Mes de emisión de la nota | Ninguna. El sustituto lleva 07 y se atribuye a su propio mes |
| 02 Corrige monto | NC/ND | Fecha de la nota | Mes de emisión de la nota | Ninguna |
| 06 Devolución | NC | Fecha de la nota | Mes de emisión de la nota | Movimiento de inventario en la fecha de la nota |
| 12 Exoneración posterior | NC financiera | Fecha de la nota | Mes de emisión de la nota | Ninguna |
| 13 Anula por error material | NC | Fecha de la nota (o primer período abierto) | **Mes de la factura original** | Si ese mes está declarado: caso de rectificativa del formulario 150. Si es de un ejercicio cerrado: contrapartida opcional a utilidades acumuladas |
| 14 Corrige monto por error material | NC/ND | Fecha de la nota (o primer período abierto) | **Mes de la factura original** | Igual que el 13. Si es una ND: estimar intereses, multa art. 80 y reducción art. 88 |
| 15 Sustituye por error material | Factura nueva | Fecha de emisión del sustituto | **Mes de emisión del sustituto** (el Anexo no establece otra cosa) | Vínculo obligatorio con la NC 13 y parámetro configurable por si la DGT emite un criterio distinto |

**Cambios concretos frente a su implementación actual:**
1. **Código 13.** Cambie la fecha del asiento a la fecha de la nota y conserve el mes original solo en `periodo_fiscal_atribucion`.
2. **Código 15.** Deje de fecharlo en el mes original, tanto contable como fiscalmente. El efecto neto para el mes original queda así: la factura original se mantiene y la nota 13 la reversa en ese mes. El sustituto entra en el mes en que se emite.

   Si el negocio necesita que el mes original muestre la venta "correcta", la vía normativamente más limpia es el código 14. Una nota de crédito o débito 14 por la diferencia corrige el monto en el período original sin anular ni sustituir.
3. **Código 14.** Impleméntelo con la misma regla que el 13, más el cálculo del delta por tarifa de IVA para alimentar la rectificativa.
4. **Fallback del 15.** Si el contador decide atribuir también el 15 al período original, siguiendo la interpretación del Colegio y de la prensa, active esa opción como parámetro y documente esa decisión. No la deje en el código fuente.

## Advertencias
- No encontré la regla de período como "nota al pie" numerada. Es un bloque de texto bajo la tabla de la Nota 9 (pág. 73). Para citarla en la documentación del sistema use: «Anexos y Estructuras v4.4, Nota 9, "Nota: Tratamiento de códigos para notas de crédito y débito según su efecto contable en las declaraciones autoliquidativas", puntos 1 a 3; Bitácora de Ajustes al 22/04/2026, punto 4».
- No localicé ninguna pregunta frecuente de TRIBU-CR, criterio institucional ni consulta de la DGT que explique cómo el formulario 150 reasigna las notas 13 y 14 ni si su prellenado las incorpora. La afirmación de algunos sitios de que "TRIBU-CR te obligará a revisar la declaración" no cita una fuente oficial.\[42\]
- La lectura de que "efecto contable" en la Nota 9 se refiere a la declaración y no al libro mayor es una interpretación razonada a partir del título del bloque y del comunicado. No es un pronunciamiento oficial. Antes de fijarla en producción, valídela con el contador de la empresa.
- Este informe tiene fines técnicos y de diseño de sistemas. No sustituye la asesoría de un contador público autorizado ni de un abogado tributario, en especial para decidir rectificativas, materialidad bajo la NIC 8 o la atribución del código 15.

## Sources

1. [Disposiciones técnicas de los comprobantes electrónicos para efectos tributarios en Costa Rica - BLP Legal](https://blplegal.com/es/disposiciones-tecnicas-de-los-comprobantes-electronicos-para-efectos-tributarios-en-costa-rica/)
2. <https://www.hacienda.go.cr/docs/ANEXOS_Y_ESTRUCTURAS_V4.4.pdf>
3. [Actualización de los Anexos y Estructuras versión 4.4 y validación de comprobantes electrónicos](https://actualidadtributaria.com/?action=news-view&id=2075)
4. [Colegio de Contadores Públicos recuerda: revise que sus sistemas estén listos para los nuevos códigos de facturación electrónica](https://elmundo.cr/economia-y-negocios/colegio-de-contadores-publicos-recuerda-revise-que-sus-sistemas-esten-listos-para-los-nuevos-codigos-de-facturacion-electronica/)
5. <https://www.hacienda.go.cr/docs/ActualizacionAnexosyEstructurasVersion4.4CEv2.pdf>
6. [Factura electrónica: qué cambia el 1 de noviembre de 2026 | Noticias AND](https://and.cr/noticias/hacienda-factura-electronica-noviembre-2026/)
7. [Nuevos códigos de facturación electrónica podrían requerir ajustes en declaraciones de meses anteriores](https://delfino.cr/2026/08/nuevos-codigos-de-facturacion-electronica-podrian-requerir-ajustes-en-declaraciones-de-meses-anteriores)
8. [Anexo v4.4: cambios del 1 de noviembre 2026 · Facturaencr](https://facturaencr.com/blog/actualizacion-anexo-v44-noviembre-2026)
9. [Versión 4.4 desde noviembre de 2026: qué cambia](https://www.billingcr.com/recursos/facturacion-electronica-version-4-4-noviembre-2026)
10. [Nuevos códigos de notas de crédito: Cambios en Costa Rica para noviembre 2026](https://www.facturele.com/2026/10/22/codigos-de-notas-de-credito-cr/)
11. [Cambios recientes en comprobantes electrónicos y plazos tributarios](https://kpmg.com/cr/es/insights/2026/05/newsflash-may-8.html)
12. [Cambios en la factura electrónica desde el 1 de noviembre de 2026: códigos 13, 14 y 15](https://balanzo.cr/blog/cambios-factura-electronica-noviembre-2026-codigos-13-14-15)
13. [Nuevos códigos de facturación electrónica entran a regir este 1 de noviembre](https://www.elfinancierocr.com/finanzas/nuevos-codigos-de-facturacion-electronica-entran-a/F5MCQ4VHWRCOXFGPBHH22G6BAU/story/)
14. [Documentación de la API: endpoints y ejemplos · Facturaencr](https://facturaencr.com/docs)
15. [¿Cómo se corrige una factura electrónica de compra en Costa Rica?](https://siemprealdia.co/costa-rica/impuestos/factura-electronica-de-compra/)
16. [Cómo anular una factura electrónica en CR · Facturaencr](https://facturaencr.com/blog/como-anular-una-factura-electronica)
17. [Nuevo reglamento de comprobantes electrónicos en Costa Rica](https://blog.officiumlegal.com/es/derecho-tributario/nuevo-reglamento-de-comprobantes-electronicos-en-costa-rica)
18. [Ayuda: Reglamento de Comprobantes Electrónicos - FactuPOS](https://soportereal.com/factupos/ayuda/hacienda_reglamento/ayuda_hacienda_reglamento.php)
19. [Nº 44739-H](https://www.hacienda.go.cr/docs/REGLAMENTO_DE_COMPROBANTES_ELECTRONICOS.pdf)
20. [DIRECCIÓN GENERAL DE TRIBUTACIÓN MH-DGT-RES-000-2024.- “Resolución General](https://www.hacienda.go.cr/docs/DGT-R-000-2024DisposicionesTecnicasDeComprobantesElectronicosCP.pdf)
21. [Se Publica el Decreto Ejecutivo N°44739-H: Nuevo Reglamento de Comprobantes Electrónicos Para Efectos Tributarios.](https://gosocket.net/centro-de-recursos/se-publica-el-decreto-ejecutivo-n44739-h-nuevo-reglamento-de-comprobantes-electronicos-para-efectos-tributarios/)
22. [Factura electrónica rechazada: qué hacer y corregirla (2026)](https://blog.alegra.com/costa-rica/que-pasa-si-se-rechaza-una-factura-electronica/)
23. [Guía de cumplimiento Decreto 44739-H: reglamento de comprobantes electrónicos para efectos tributarios](https://blog.alegra.com/costa-rica/reglamento-de-comprobantes-electronicos-para-efectos-tributarios/)
24. [Adopta Norma Internacional de Información Financiera ...](http://www.pgrweb.go.cr/scij/Busqueda/Normativa/Normas/nrm_texto_completo.aspx?param1=NRTC&param2=1&nValor1=1&nValor2=87423&nValor3=113904&strTipM=TC&lResultado=6&nValor4=1&strSelect=sel)
25. [NIIF para PYMES en Costa Rica: Guía Práctica 2026](https://consultoresjimenez.com/niif-para-pymes-costa-rica/)
26. [NIC 8 © IFRS Foundation 1 Norma Internacional de Contabilidad 8](https://www.mef.gob.pe/contenidos/conta_publ/con_nor_co/vigentes/nic/SpanishRedBV2019_NIC08_GVT.pdf)
27. [NIC 8 © IFRS Foundation 1 Norma Internacional de Contabilidad 8](https://www.mef.gob.pe/contenidos/conta_publ/con_nor_co/niif/NIC_8_BV2023_GVT.pdf)
28. [NIC 8 Norma Internacional de Contabilidad 8](https://www.mef.gob.pe/contenidos/conta_publ/con_nor_co/vigentes/nic/NIC_08_BV2009.pdf)
29. [NIC 8 © IFRS Foundation 1 Norma Internacional de Contabilidad 8](https://www.mef.gob.pe/contenidos/conta_publ/con_nor_co/vigentes/nic/NIC_008_2014.pdf)
30. [Gábilos -NIC 8: Políticas contables, cambios en las estimaciones contables y errores](https://www.gabilos.com/webcontable/n_int_prov/nic/nic8.htm)
31. [Cómo corregir retenciones en TRIBU-CR paso a paso](https://siemprealdia.co/costa-rica/impuestos/corregir-retenciones-en-tribu-cr/)
32. [LEY DE FORTALECIMIENTO DE LA GESTIÓN TRIBUTARIA](http://calidadacademica.conare.ac.cr/infofiscal/images/docs/leyes/Ley_9069_Ley_de_Fortalecimiento_de_la_Gestion_Tributaria.pdf)
33. [Sistema Costarricense de Información Jurídica](https://pgrweb.go.cr/SCIJ/Busqueda/Normativa/Normas/nrm_articulo.aspx?param1=NRA&nValor1=1&nValor2=45865&nValor3=73166&nValor5=36)
34. [Codigo de Normas y Procedimientos Tributarios. ...](https://www.geologia.go.cr/quienes_somos/normativa/Codigo%20de%20Normas%20y%20Procedimientos%20Tributarios.pdf)
35. <https://www.hacienda.go.cr/docs/InfraccionesYSancionesAdministrativasMasRelevantes.pdf>
36. [Sanciones por retenciones en Costa Rica](https://siemprealdia.co/costa-rica/impuestos/sanciones-por-retenciones-costa-rica/)
37. [TRIBU-CR: declaración de IVA formulario 150 - HDC Billing CR](https://www.billingcr.com/recursos/tribu-cr-declaracion-iva-formulario-150)
38. [Tribu-CR: El Innovador Sistema Tributario de Costa Rica 2025](https://www.facturele.com/2025/09/29/tribu-cr-guia-practica-2025/)
39. [¿Cómo usar IA para revisar la declaración de IVA D-150?](https://siemprealdia.co/costa-rica/impuestos/ia-para-revisar-la-declaracion-de-iva-d150/)
40. [¿Cómo emitir notas de crédito electrónicas en Costa Rica?](https://siemprealdia.co/costa-rica/impuestos/notas-de-credito-electronicas/)
41. [Nota de débito electrónica Costa Rica: guía DGT 2026](https://siemprealdia.co/costa-rica/impuestos/nota-de-debito-electronica/)
42. [Evitá multas al corregir facturas viejas con los nuevos códigos de Hacienda](https://jrc.cr/post/nuevos-codigos-facturacion-electronica-tribu)
