# Anexo 1 - Control histórico de cambios

> Páginas 3–14 del PDF original.

#### **ANEXO 1. “** ESPECIFICACIONES TÉCNICAS Y FORMATO DE LAS ESTRUCTURAS DE LOS COMPROBANTES ELECTRÓNICOS **”** 

###### **<u>Control Histórico de Cambios</u>** 

###### **VERSIÓN 4.4.** 

**Rige a partir del 01 de setiembre del 2025, a partir de dicha fecha se deroga la Versión 4.3, esta y versiones anteriores, únicamente se podrán utilizar para generar notas de crédito y débito que ajusten comprobantes emitidos durante su vigencia.** 

###### **<u>Bitácora de Ajustes al 22/04/2026.</u>** 

**Encabezado** y **Detalle de la mercancía o servicio prestado** 

**1.** Se ajusta la descripción de los campos relacionados con el número de Identificación, con el fin de aclarar que se permite el uso de caracteres alfanuméricos para personas jurídicas, en concordancia con las disposiciones del Registro Nacional. 

**2.** Se incluye excepción en el campo teléfono para números telefónicos especiales, por ejemplo: 911 

**Resumen del comprobante /Total de comprobante:** 

**3.** Se agrega mayor detalle a la descripción del campo IVA Devuelto para el uso correcto del mismo. 

**Información de Referencia** 

**4.** Se incluyen en la nota 9 los códigos 13, 14, 15, 16 y 17 y se ajusta el código 12 para la correcta aplicación de los efectos contables del crédito indicado. 

**5.** Se incluyen en la nota 10 los códigos 19 y 20 

Página **3** de **99** 


<!-- página 4 -->

###### **<u>Bitácora 4.4.0</u>** 

**1.** Se ajusta la nota 2 incorporando el XML Schema, para los comprobantes “ _Factura Electrónica de Compra_ ”, “ _Factura Electrónica de Exportación_ ” y “ _Recibo Electrónico de Pago_ ”. 

###### **Encabezado** 

**2.** Se ajusta la descripción del campo “ _Clave_ ” incluyendo la referencia a la nota 3. 

**3.** Se incluye el campo de “ _Proveedor de Sistemas_ ” para identificar los sistemas de emisión de comprobantes electrónicos. 

**4.** Se incluye en la nota 3, la codificación correspondiente a los campos de “ _Clave_ ” y “ _Consecutivo_ ”. 

**5.** Se incluye en la nota 3, el código 10 correspondiente al tipo de comprobante “ _Recibo Electronico de Pago_ ”. 

**6.** Se incluye el campo de “ _Código de actividad económica del receptor_ ”. Se incluye nota al pie sobre la comunicación oportuna para el uso obligatorio de este campo. 

**7.** Se ajusta en el campo “ _Tipo de identificación del emisor_ ” la descripción de los tipos de identificación, incluyendo el tipo “ _Extranjero No Domiciliado_ ” para usar únicamente en la factura de compra. 

**8.** Se ajusta en el campo “ _Tipo de identificación del emisor_ ” la descripción de los tipos de identificación, incluyendo el tipo “ _No Contribuyente_ ” para usar únicamente en la factura de compra. 

**9.** Se incluye en la nota 4 el código 05 para el tipo de identificación “ _Extranjero No Domiciliado_ ”, junto con nota explicativa al pie de página. 

**10.** Se incluye en la nota 4 el código 06 para el tipo de identificación “ _No Contribuyente_ ”, junto con nota explicativa al pie de página. 

**11.** Se ajusta la descripción y se amplía el tamaño del campo “ _Número de cédula física/ jurídica/NITE/DIMEX/Extranjero No domiciliado/No contribuyente, del emisor_ ” a 20 caracteres cuando se use el código 05 de la nota 4. 

**12.** Se incluye el campo de “ _Registro fiscal de bebidas Alcohólicas Ley 8707_ ”. 

**13.** Se ajusta la condición del campo “ _Nombre Comercial Emisor_ ” a Opcional. 

**14.** Se convierte el nodo de “ _Ubicación_ ” para el emisor en condicional para la Factura Electrónica de Compra cuando en el campo “ _Tipo de identificación del emisor_ ” se esté utilizando el código 05 y 06 de la nota 4, donde no será obligatorio. 

**15.** Se ajusta la condicionalidad del campo “ _Barrio_ ” de condicional a opcional y se habilita la escritura. 

**16.** Se incluye el campo “ _Otras Señas Extranjero_ ” de uso exclusivo en la Factura Electrónica de Compra para cuando en el campo “ _Tipo de identificación del emisor_ ” se este utilizando el código 05 de la nota 4. 

**17.** Se ajustan descripciones del campo “ _Número de Teléfono_ ” en el nodo “ _Teléfono_ ” tanto para el emisor como para el receptor, estableciéndose un mínimo de 8 dígitos y un máximo de 20. 

**18.** Se elimina el nodo de “ _Fax_ ”, tanto para el nodo del emisor como para el nodo del receptor. 

**19.** Se amplía el número de repeticiones del campo “ _Dirección de correo electrónico del emisor_ ” a cuatro y se ajusta la condición del campo a condicional en factura de compra. 

**20.** Se incluye en la nota 5 de “ _Condiciones de la Venta_ ”, el código 12 para “ _Venta de Mercancía No Nacionalizada_ ” para el comprobante de factura electrónica, junto con nota explicativa al pie de página. 

Página **4** de **99** 


<!-- página 5 -->

**21.** Se incluye en la nota 5 de “ _Condiciones de la Venta_ ”, el código 13 para “ _Venta Bienes Usados No Contribuyente_ ” para el comprobante de factura electrónica, junto con nota explicativa al pie de página. 

**22.** Se incluye en la nota 5 de “ _Condiciones de la Venta_ ”, el código 14 para “ _Arrendamiento Operativo_ ”, junto con nota explicativa al pie de página. 

**23.** Se incluye en la nota 5 de “ _Condiciones de la Venta_ ”, el código 15 para “ _Arrendamiento Financiero_ ”, junto con nota explicativa al pie de página. 

**24.** Se ajusta en la nota 5 la descripción del pie de página del código 09 “ _Pago de servicios prestado al Estado_ ”. 

**25.** Se ajusta en la nota 5 la descripción del pie de página del código 11 “ _Pago de venta a crédito en IVA hasta 90 días (Artículo 27, LIVA_ )”. 

**26.** Se ajusta la condición del nodo “ _Identificación del Receptor_ ” en factura electrónica de exportación a obligatorio. 

**27.** Se ajusta la descripción del campo “ _Tipo de identificación del receptor_ ” aclarando cuando usar el tipo de identificación “ _Extranjero No Domiciliado_ ” en cada comprobante; cuando se use el código 05 de la nota 4. 

**28.** Se ajusta la descripción y se amplía el tamaño del campo “ _Número de cédula física/ jurídica/NITE/DIMEX/Extranjero No domiciliado, del receptor_ ” a 20 caracteres 

**29.** Se elimina el campo “ _Número de identificación en caso que el Receptor sea Extranjero_ ”. 

**30.** Se ajusta condición del campo “ _Nombre Comercial Receptor_ ” a opcional. 

**31.** Se amplía descripción de la condición del nodo “ _Ubicación_ ” para el receptor, deshabilitando su uso para el tipo de identificación “ _Extranjero No Domiciliado_ ” y se pasa a opcional en caso de Tiquete Electrónico. 

**32.** Se ajusta la condición del campo “ _Otras señas Extranjero_ ” a condicional en el comprobante Factura Electrónica, cuando el tipo de identificación es “ _Extranjero No Domiciliado_ ” e inexistente para el comprobante Factura Electrónica de Compra. 

**33.** Se ajusta descripción del campo “ _Condiciones de la Venta_ ” especificando el uso exclusivo del código 12 de la nota 5, en el comprobante Factura Electrónica. 

**34.** Se incluye el campo “ _Detalle Condición de la Venta OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de “ _Otros_ ” de la nota 5. 

**35.** Se modifica el campo “ _Plazo de crédito_ ” a un campo “ _Interger_ ” de 5 posiciones, debiendo expresarse en días. 

**36.** Se traslada el nodo de “ _Medio de Pago_ ” al Apartado “ _Resumen del Comprobante/Total del Comprobante_ ” el nodo de “ _Medio de Pago_ ”. 

###### **Detalle de la mercancía o servicio prestado** 

**37.** Se ajusta la descripción del nodo “ _Detalle del Servicio, Mercancía u otro_ ” aclarando la condicionalidad de su uso obligatorio en el comprobante Factura Electrónica, excepto cuando se use se seleccione el código 04, 08, 09 y 10 de la nota 16 en el campo “Tipo de documento otros cargos” y no cuente con una línea de servicio o producto. 

**38.** Se ajusta la descripción del campo “ _Partida Arancelaria_ ” aclarando su condición obligatoria cuando se utilice un código CAByS de mercancías, en la factura de exportación 

**39.** Se ajusta la etiqueta y descripción del campo “ _Código de Producto/Servicio_ ”, aclarando la condición obligatoria de este campo en las notas de crédito y débito, así como sus excepciones 

**40.** Se ajusta la descripción y la condición del nodo “ _Código Comercial_ ”, a condicional cuando se utilicen códigos CAByS de combos/surtidos/paquetes. 

**41.** Se ajusta la descripción del campo “ _Tipo de Código de producto/servicio_ ” del nodo “ _Código Comercial_ ” para cuando se utilicen códigos CAByS de combos/surtidos/paquetes. 

**42.** Se ajusta la descripción del campo “ _Código_ ” del Nodo “ _Código Comercial_ ” para cuando se utilicen códigos CAByS de combos/surtidos/paquetes 

**43.** Se ajusta la nota 15, con las unidades de medida para servicios y mercancías. 

**44.** Se incluyen en la nota 15, las siguientes unidades de medida: Acv, Fa, Cc, Cu y Qq. 

Página **5** de **99** 


<!-- página 6 -->

**45.** Se incluye el campo “ _Tipo de transacción_ ” de condición condicional, para el caso de transacciones con tratamientos tributarios específicos según la necesidad de las partes. 

**46.** Se incluye la nota 22 para Tipo de Transacción. 

**47.** Se ajusta la condición del campo “ _Detalle de la mercancía transferida o servicio prestado_ ” a obligatorio en todos los comprobantes. 

**48.** Se incluye el campo de “ _Número de VIN o Serie”_ de los vehículos de transporte y se incluye notas explicativas al pie de página. 

**49.** Se incluye el Nodo de “ _Detalle de Productos del Surtido_ ” que será de condición obligatoria para cuando se utilicen códigos CAByS de combos/surtidos/paquetes, junto con nota explicativa al pie de página. Cuenta con la posibilidad de tener hasta 20 repeticiones. 

**50.** Se ajusta la descripción de campo “ _Monto de descuentos concedidos_ ”, y la condición del campo a obligatorio. 

**51.** Se incluye la nota 20 para los tipos de descuentos a utilizar en el campo de “ _Código del Descuento_ ”. 

**52.** Se incluye el campo “ _Código del descuento_ ” de condición obligatoria para la identificación de los descuentos detallados en la nota 20. 

**53.** Se incluye el campo “ _Código del descuento OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de “ _Otros Descuentos_ ” de la nota 20. 

**54.** Se ajusta la descripción del campo “ _Naturaleza del Descuento_ ” de uso obligatorio cuando se utilice el código 99 de la nota 20 

**55.** Se incluye el campo denominado “ _IVA cobrado a nivel de fábrica_ ”. 

**56.** Se incluye la nota 21 para el “ _IVA cobrado a nivel de fábrica_ ” 

**57.** Se ajusta el nombre del campo “ _Base Imponible Especial_ ” a “ _Base Imponible”._ 

**58.** Se ajusta la condición del campo “ _Base Imponible”_ a obligatorio y se amplía la descripción para su uso. 

**59.** Se ajusta el número de repeticiones del campo “Impuesto” a {1,1000}, se hace campo obligatorio y se amplía su descripción. 

**60.** Se ajusta la descripción “Código de Impuesto” indicando para el caso de las Regalías y Bonificaciones los campos a usar para el cálculo del IVA. 

**61.** Se incluye el campo “ _Código de impuesto OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de “ _Otros_ ” de la nota 8. 

**62.** Se ajusta la etiqueta “ _Código Tarifa_ ” por “ _Código Tarifa IVA_ ” y el nombre del Campo “ _Código de la Tarifa del impuesto_ ” por “ _Código de la tarifa del Impuesto al Valor Agregado_ ”. 

**63.** Se incluye en la nota 8, nota explicativa al pie de página, para el uso del código de impuesto 07 “ _IVA cálculo especial_ ” 

**64.** Se ajusta la descripción del campo “ _Código de la tarifa del Impuesto al Valor Agregado_ ”. 

**65.** Se modifica en la nota 8.1 el nombre del código 01 de “ _Tarifa 0% (Exento)_ ” por “ _Tarifa 0% (Artículo 32, num 1, RLIVA)_ ” junto con nota explicativa al pie de página. 

**66.** Se incluye para la nota 8.1 notas explicativas para el uso exclusivo del código 05 de “ _Transitorio 0%_ ” y del código 06 de “ _Transitorio 4%_ ” en notas de crédito y débito 

**67.** Se modifica en la nota 8.1 el nombre del código 07 de “ _Transitorio 8%_ ” por tarifa transitoria 8%. (Código Inhabilitado) 

**68.** Se incluye en la nota 8.1 el código 09 de “Tarifa reducida 0.5%”. 

**69.** Se incluye en la nota 8.1 el código 10 de “ _Tarifa Exenta_ ” y se incluye notas explicativas al pie de página para el uso exclusivo del código 10. 

**70.** Se incluye en la nota 8.1 el código 11 de “Tarifa 0% sin derecho a crédito” y se incluye nota explicativa al pie de página. 

**71.** Se amplía la descripción del campo “ _Tarifa del Impuesto_ ” para efectos del uso y condición del campo de acuerdo con cada código de impuesto de la nota 8 que utilice tarifa para su cálculo. 

**72.** Se modifica el nombre del campo “ _Factor del impuesto_ ” por “ _Factor  Cálculo IVA_ ” y se amplía la descripción sobre el formato de uso decimal. 

Página **6** de **99** 


<!-- página 7 -->

**73.** Se incluye el nodo “ _Datos para Impuestos Específicos_ ” de condición obligatoria, cuando se utilicen los códigos de impuesto 03, 04, 05, 06 de la nota 8 y agrupará los campos requeridos para el cálculo de estos impuestos. 

**74.** Se ajusta la descripción del campo “ _Monto del Impuesto_ ” explicando el cálculo correspondiente para cada código de impuesto de la nota 8. 

**75.** Se modifica en la nota 10.1 el nombre del código 01 de “ _Compras autorizadas por la Dirección General de Tributación”._ (Código Inhabilitado). 

**76.** Se modifica en la nota 10.1 el nombre del código 04 de “Exenciones Dirección General de Hacienda” por “ _Exenciones Dirección General de Hacienda Autorización Local Genérica_ ”. 

**77.** Se modifica en la nota 10.1 el nombre del código 05 de “ _Transitorio V_ ” por “ _Exenciones Dirección General de Hacienda Transitorio V (servicios de ingeniería, arquitectura, topografía obra civil)_ ”. (Código Inhabilitado) 

**78.** Se modifica en la nota 10.1 el nombre del código 06 de “ _Transitorio IX_ ” por “ _Servicios turísticos inscritos ante el Instituto Costarricense de Turismo (ICT)_ ”. (Código Inhabilitado) 

**79.** Se modifica en la nota 10.1 el nombre del código 07 de “ _Transitorio XVII_ ” por “ _Transitorio XVII (Recolección, Clasificación, almacenamiento de Reciclaje y reutilizable)_ ”. (Código Inhabilitado) 

**80.** Se incluye en la nota 10.1 el código 08 de “ _Exoneración a Zona Franca_ ”. 

**81.** Se incluye en la nota 10.1 el código 09 de “ _Exoneración de servicios complementarios para la exportación según articulo 11 RLIVA_ ”. 

**82.** Se incluye en la nota 10.1 el código 10 de “ _Órgano de las corporaciones municipales_ ”. 

**83.** Se incluye para la nota 10.1 el código 11 de “ _Exenciones Dirección General de Hacienda Autorización de Impuesto Local Concreta_ ” y se incluye notas explicativas al pie de página para el uso exclusivo del código 11. 

**84.** Se ajusta la etiqueta del campo “ _TipoDocumento_ ” a “ _TipoDocumentoEX_ ”. 

**85.** Se incluye el campo “ _Tipo de documento de exoneración o de autorización OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de “ _Otros_ ” de la nota 10.1. 

**86.** Se incluye el campo “ _Número de artículo que establece la exoneración o autorización_ ” que será de condición obligatoria cuando se usen los códigos 02, 03 o 08 de la nota 10.1. 

**87.** Se incluye el campo “ _Número de inciso que establece la exoneración o autorización_ ” que será de condición obligatoria cuando se use el campo “ _Número de artículo que establece la exoneración o autorización_ ”. 

**88.** Se ajusta la descripción del campo “ _Nombre de Institución o dependencia que emitió la exoneración_ ” para aplicar la codificación de la nota 23. 

**89.** Se incluye la nota 23 para el campo “ _Nombre de Institución o dependencia que emitió la exoneración_ ”. 

**90.** Se incluye el campo “ _Nombre Institución Otros_ ” que será de condición obligatoria en el caso de utilizar el código 99 de _“OTRO”_ de la nota 23. 

**91.** Se ajusta la etiqueta del campo “ _FechaEmision_ ” a _FechaEmisionEX_ . 

**92.** Se ajusta en la descripción del campo “ _Monto del Impuesto Exonerado_ ” el cálculo al establecido en la bitácora del 21 de mayo del 2020. 

**93.** Se incluye el campo “ _Impuestos Asumidos por el Emisor o cobrado a Nivel de Fábrica_ ”. 

**94.** Se ajusta la descripción sobre el cálculo del campo “ _Impuesto Neto_ ” incorporando la resta del monto del campo “ _Impuestos Asumidos por el Emisor o cobrado a Nivel de Fábrica_ ”. 

**95.** Se ajusta la descripción sobre el cálculo del campo “ _Total por Línea de Detalle_ ” considerando únicamente la sumatoria entre el “Subtotal” y el “Impuesto Neto” en las reglas de cálculo 

Página **7** de **99** 


<!-- página 8 -->

**96.** Se ajusta la etiqueta del campo “ _TipoDocumento”_ a “ _TipoDocumentoOC_ ”. 

**97.** Se ajusta el nombre del campo a “ _Tipo de documento otros cargos_ ”. 

**98.** Se incluye el campo “ _Tipo de documento OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de “ _Otros_ ” de la nota 16. 

**99.** Se crea anidamiento para la identificación del tercero e incluye el campo denominado “ _Tipo de identificación del Tercero_ ” al nodo de “ _Otros Cargos_ ”. 

**100.** Se ajusta la etiqueta del campo “ _Porcentaje_ ” a “ _PorcentajeOC_ ”. 

**101.** Se ajusta el nombre del campo “ _Porcentaje otros cargos_ ”. 

**102.** Se incluye en la nota 16 el código 08 de “ _Depósitos de Garantía_ ” 

**103.** Se incluye en la nota 16 el código 09 de “ _Multas o Penalizaciones_ ” 

**104.** Se incluye en la nota 16 el código 10 de “ _Intereses Moratorios_ ” 

**Resumen del comprobante /Total de comprobante:** 

**105.** Se ajusta la condicionalidad del nodo “ _Código y Tipo de Moneda_ ” a obligatorio en todos los comprobantes. 

**106.** Se ajusta el texto de la nota 13. 

**107.** Se ajusta texto en la nota 13.1 actualizando la versión del documento donde se encuentran los códigos de moneda “ _Codigodemoneda_V4.4_ ”. 

**108.** Se ajusta condicionalidad del campo “ _Código de la Moneda_ ” a obligatoria en los comprobantes “ _Nota de Crédito Electrónica_ ” y “ _Nota de Débito Electrónica_ ”. 

**109.** Se ajusta la descripción y condición del campo “ _Tipo de Cambio_ ” a obligatorio en los comprobantes “ _Nota de Crédito Electrónica_ ” y _Nota de Débito Electrónica_ ”. 

**110.** Se ajusta descripción del campo “ _Total servicios gravados con IVA_ ” ampliando la explicación sobre el cálculo del campo. 

**111.** Se ajusta descripción del campo “ _Total servicios exentos de IVA_ ” ampliando la explicación sobre el cálculo del campo. 

**112.** Se incluye el campo “ _Total servicios No Sujetos de IVA_ ” con la explicación sobre el cálculo del campo. 

**113.** Se aclara el cálculo del campo “ _Total mercancías gravadas con IVA_ ” ampliando la explicación sobre el cálculo de campo. 

**114.** Se ajusta descripción del campo “ _Total mercancías exentas de IVA_ ” ampliando la explicación sobre el cálculo del campo. 

**115.** Se ajusta descripción del campo “ _Total mercancías exoneradas de IVA_ ” ampliando la explicación sobre el cálculo del campo. 

**116.** Se incluye el campo “ _Total mercancías No Sujetas de IVA_ ” con la explicación sobre el cálculo del campo. 

**117.** Se incluye el campo “ _Total No Sujeto_ ” con la explicación sobre el cálculo del campo. 

**118.** Se ajusta la descripción del campo “ _Total Venta_ ” ampliando la explicación sobre el cálculo del campo. 

**119.** Se ajusta la descripción del campo “ _Total de Impuesto_ ” ampliando la explicación sobre el cálculo del campo. 

**120.** Se incluye el nodo “ _Total Desglose por Impuesto Cobrado_ ” con la explicación sobre el cálculo del campo. 

**121.** Se ajusta el campo “ _Total de Impuestos Asumidos por el Emisor o cobrado a Nivel de Fábrica_ ” con la explicación sobre el cálculo del campo. 

**122.** Se incluye en la nota 6 de medios de pago el código 6 “ _SINPE MOVIL_ ”, el código 07 “ _Plataforma Digital_ ”. 

**123.** Se incluye el nodo de “ _Medio de Pago_ ” con la explicación sobre el cálculo del campo. 

**124.** Se amplía la descripción del campo “ _Total del Comprobante_ ” ajustando la regla del campo para que el resultado del cálculo coincida con la sumatoria de los montos por “ _Medio de Pago_ ”. 

Página **8** de **99** 


<!-- página 9 -->

###### **Información de Referencia** 

**125.** Se amplía la descripción y se ajusta la condicionalidad del apartado de Información de Referencia, en “Factura Electrónica” cuando se utilicé el código 11 de la nota 10.1 en el campo ““Tipo de documento de autorización o exoneración, así como en “ _Factura Electrónica de Compra_ ”. 

**126.** Se ajusta la etiqueta del campo “ _TipoDoc_ ” a “ _TipoDocIR”._ 

**127.** Se incluye el campo “ _Tipo de documento de referencia OTRO”_ de uso obligatorio en caso de utilizar el código 99 de “Otros” de la nota 10. 

**128.** Se ajusta la etiqueta del campo “ _FechaEmision”_ a “ _FechaEmisionIR_ ”. 

**129.** Se incluye en la nota 9 el código 06 “Devolución de mercancía” 

**130.** Se incluye en la nota 9 el código 07 “ _Sustituye Comprobante electrónico_ ”. 

**131.** Se incluye en la nota 9 el código 08 “ _Factura Endosada_ ”. 

**132.** Se incluye en la nota 9 el código 09 “ _Nota de crédito financiera_ ”. 

**133.** Se incluye en la nota 9 el código 10 “ _Nota de débito financiera_ ”. 

**134.** Se incluye en la nota 9 el código 11 “ _Proveedor No Domiciliado_ ”. 

**135.** Se incluye en la nota 9 el código 12 “ _Crédito por exoneración posterior a la facturación_ ” 

**136.** Se incluye el campo “ _Código de referencia OTRO_ ” de uso obligatorio en caso de utilizar el código 99 de la nota 9. 

**137.** Se inhabilita en la nota 10 el código “Devolución mercadería” y se incluye notas explicativas al pie de página. 

**138.** Se ajusta en la nota 10 el nombre del código 10 “Sustituye factura rechazada por el Ministerio de Hacienda” por “Comprobante electrónico rechazado por el Ministerio de Hacienda”. 

**139.** Se ajusta en la nota 10 el nombre del código 14 “ _Comprobante aportado por contribuyente del Régimen de Tributación Simplificado_ ” por “ _Comprobante aportado por contribuyente de Régimen Especial_ ”. 

**140.** Se incluye en la nota 10 el código 16 “ _Comprobante de Proveedor No Domiciliado_ ”. 

**141.** Se incluye en la nota 10 el código 17 “ _Nota de Crédito a Factura Electrónica de Compra_ ”. 

**142.** Se incluye en la nota 10 el código 18 “ _Nota de Débito a Factura Electrónica de Compra”_ 

###### **Otros ( Uso comercial, no tributario.)** 

**143.** Se ajusta el tamaño del campo “Otro Texto” a 500 caracteres. 

**144.** Se ajusta el tipo y tamaño del campo “Otro Contenido” a String y 500 caracteres. 

###### **Mecanismo de Seguridad** 

**145.** Se ajusta la descripción del nodo de firma actual, ampliando el uso del estándar actual permitiendo la inclusión de la firma de receptor en comprobantes a crédito y las firmas para endoso. 

###### **Fin de ajustes versión 4.4** 

Página **9** de **99** 


<!-- página 10 -->

###### **Modificada al 12 de noviembre del 2024 (Aplicación a partir del 01/01/2025)** 

1. Se incluye el campo de “Registro de medicamento” para incluir el respectivo número de registro del Ministerio de Salud. 

2. Se incluye el campo “forma farmacéutica” para agregar código de la presentación del medicamento. 

3. Se incluye la nota 19 para “Forma Farmacéutica” 

###### **Modificada al 12 de junio del 2023 (Aplicación a partir del 12/09/2023)** 

1. Se agrega a la nota 5 de condición de la venta el campo “ _Venta a crédito en IVA hasta 90 días (Artículo 27, LIVA)_ ” código 10, con su respectiva nota al pie explicativa. 

2. Se agrega a la nota 5 de condición de la venta el campo “ _Pago de venta a crédito en IVA hasta 90 días (Artículo 27, LIVA)_ ” código 11, con su respectiva nota pie explicativa. 

3. Se agrega a la nota 8.1 de tarifa impuesto Valor Agregado el campo “ _Tarifa reducida 0.5%”_ código 09. 

4. Se modifica el nombre del campo “Porcentaje de la Exoneración” por “ _Tarifa exonerada_ ”; asimismo, se ajusta el tipo de campo a “ _Decimal”_ y el tamaño a 4,2 (cuatro comas dos) caracteres. 

###### **Modificada al 21 de mayo del 2020** 

1. Se modifica la entrada en vigencia de la obligatoriedad del campo “ _Código de Producto/servicio_ ” a partir del 01 de diciembre del 2020. 

2. Se modifica la fórmula de cálculo del campo denominado “ _Monto de Impuesto exonerado_ ” a partir del 01 de julio del 2020. La misma se modifica de la siguiente manera se obtiene de la multiplicación del campo “ _porcentaje de la exoneración_ ” por el campo “ _Subtotal_ ”. 

###### **Modificada al 19 de agosto del 2019** 

1. Incluye códigos en la nota 10, para sustituir la factura electrónica de compra (FEC) 

**Cambio 22/03/2019 versión 4.3** , **<u>Rige a partir del 1 de julio del 2019 a partir de dicha fecha se deroga la Versión 4.2.y únicamente se podrá utilizar la versión 4.3.</u>** 

**Condición de Campos** 

Página **10** de **99** 


<!-- página 11 -->

1. Se Incluye en condición de los Campos el código “ _04 = Inexistente_ ”. 

2. Se incluye las abreviaturas para los tipos de comprobante “Factura Electrónica de Exportación” y “ _Factura Electrónica de Compra_ ” 

###### **Datos de encabezado** 

3. Se agrega el campo “ _Código de la actividad económica_ ”. 

4. Se amplía el tamaño de los caracteres del nombre tanto para el emisor como para el receptor. 

5. Se amplía el tamaño de los caracteres del campo “ _Otras señas_ ”. 

6. Se incluye el campo “ _Otras señas Extranjero_ ”. 

###### **Detalle de la mercancía o servicio prestado** 

7. Se modifica el nombre del campo “ _Detalle de servicio_ ”. 

8. Se agrega el campo de “ _Partida Arancelaria_ ”, para la Factura de Exportación. 

9. Se agrega el campo “ _Código de Producto/servicio_ “y se incluye la Nota 17 relacionada a dicho campo. 

10. Se amplía el tamaño del campo “ _Detalle_ ”. 

11. Se amplía el campo “ _Descuentos_ ” con el fin de permitir un máximo de 5 repeticiones de descuentos. 

12. Se agrega el campo “ _Base Imponible_ ”, para contribuyentes con cálculos especiales. 

13. Se modifica el contenido de la nota 8 y se eliminan las exenciones de la tabla. 

14. Se convierte en obligatorio el campo de código de impuesto y se incluye la nota 8.1 de “ _Tarifas y Códigos_ ”. 

15. Se incluye el campo denominado “ _Factor del impuesto_ ” para aquellos productos que posean un factor para el cálculo del impuesto. 

16. Se amplía la descripción del campo “ _Monto_ ”, para explicar el cálculo del mismo. 

17. Se agrega el campo “ _Monto de impuesto de exportación_ ”. 

18. Se amplían los tamaños de los campos “ _Número de documento_ ” y “ _Nombre de la Institución_ ” para el nodo de exoneraciones. 

19. Se modifica el cálculo del campo denominado “ _Monto del Impuesto Exonerado_ ”. 

20. Se agrega el campo “ _Impuesto Neto_ ” para el apartado de exoneración, así como su respectivo cálculo. 

21. Se agrega el nodo de “ _Otros Cargos_ ” y se incluye la Nota 16 relacionada a dicho campo. 

###### **Resumen de la factura/Total de la Factura** 

22. Se convierte el campo “ _Código de la moneda_ ” y “ _Tipo de cambio_ ” en un campo complejo denominado “ _Código y tipo de moneda_ ”. 

23. Se incluye el campo “ _Total de servicios exonerados de IVA_ ”. 

24. Se incluye el campo “ _Total de mercancías exoneradas de IVA_ ”. 

25. Se incluye el campo “ _Total servicios exonerados del IVA_ .” 

26. Se incluye el campo “ _Total IVA Devuelto_ ”. 

27. Se incluye el campo “ _Total Otros cargos_ ”. 

Página **11** de **99** 


<!-- página 12 -->

###### **Mensaje del Obligado Tributario para la confirmación** . 

28. Se agrega el formato de las cédulas. 

29. Se incluye el campo “ _Código de la actividad económica_ ”. 

30. Se incluye el campo “ _Condición del IVA_ ”, así como la nota 18”. 

31. se incluye el campo “ _Monto del impuesto acreditar_ ”. 

32. se incluye el campo “ _Monto total del gasto a aplicar_ ”. 

###### **Otros cambios** 

33. Se modifica el contenido de las siguientes notas: Nota 5, Nota 8, Nota 10, Nota 10.1, Nota 15. 

34. Se agregan las notas: Nota 8.1, Nota 16, Nota 17, Nota 18. 

NOTA: Así mismo, se modifica el artículo 4º de la resolución Nº DGT-R-48-2016 de las 08:00 horas del día 7 de octubre de 2016, inciso “c” y se incluyen los siguientes códigos: 

|Factura electrónica de compra|08|
|---|---|
|Factura electrónica de exportación|09|



###### **Cambio 17/07/2017 versión 4.2** **<u>(Rige a partir del 1 de octubre del 2017)</u>** 

1. Se modifica el catálogo de impuestos incluyendo el Impuesto Específico al Cemento. 

2. se incluye el uso de caracteres especiales para el correo electrónico. 

###### **Se realizan los siguientes ajustes.** 

- Se incorpora márgenes de error en los decimales, para que aquellos contribuyentes cuyos sistemas funcionan con dos decimales puedan seguir trabajando sin ningún problema aplicando el método de redondeo a dos decimales, tanto para la versión 4.1 como 4.2. 

- se permite para la facturación de bonificaciones ingresar en el campo “ _Subtotal_ ” el valor “0”, con el fin de no cobrar el producto al cliente, pero si facturar el impuesto de ventas, tanto para la versión 4.1 como 4.2 y en adelante cualquier otra versión. 

###### **Cambios 20/02/2017 (Resolución DGT-R-13-2017) versión 4.1** 

1. Se modifica el campo de cantidad a 3 decimales. 

2. Se ajusta la versión del XAdES EPES a v1.3.2 o superior. 

3. Se corrige la cardinalidad del dato tarifa en el ImpuestoType para que sea 1 a 1. 

4. Se agrega aclaración para interpretar el anidamiento en las tablas, caracteres >. 

Página **12** de **99** 


<!-- página 13 -->

###### **Cambios 07/10/2016 (Resolución DGT-R-48-2016) versión 4.0** 

1. Se unifica en una única tabla las estructuras de los comprobantes electrónicos (Factura, Tiquete, Nota de crédito y Nota de débito). 

2. Se amplía las líneas de detalle en el apartado “ _detalle de la mercancía o servicio prestado_ ” de la factura electrónica a un máximo de 1000 líneas. 

3. Se agrega el nodo de clave numérica de 50 dígitos. 

4. Se incluye la lista de los códigos de impuesto. 

5. Se modifica la estructura del consecutivo de la numeración, a veinte dígitos alfanuméricos. 

6. En documentos de referencia se incluye el comprobante emitido en contingencia. 

7. Se incluye un nodo para Exoneraciones o Compras Autorizadas. 

8. Se incluye la estructura de mensajes de aceptación o rechazo. 

9. Se elimina las estructuras XML de la información electrónica de compras y ventas. 

10. Se incorpora el nodo de provincia, cantón, distrito y barrio. Se adjunta tabla de la división territorial. 

11. Se incorpora la tabla de unidades de medida. 

12. Se agrega la columna denominada “ _Descripción_ ” en la estructura, para una mayor claridad. 

13. Se agrega el nodo de plazo del crédito y la nota para dichos plazos. 

14. Se agrega el nodo de tipo de identificación. 

###### **Cambios 22/07/2011** 

1. Se introduce el tiquete electrónico para que opere en los puntos de venta. 

2. Se limita las líneas de detalle en la factura electrónica a un máximo de 60 líneas y en el tiquete electrónico a un máximo de 1000 líneas de detalle. 

3. Se incluye la sección de “ _firma digital_ ” para hacer obligatorio el uso de la firma digital en la factura electrónica, tiquete electrónico, aceptación y rechazo, información electrónica de ventas, compras y ventas/compras. 

4. Se incluye en la sección del receptor el campo opcional de identificación del extranjero en la factura electrónica, tiquete electrónico y en la información electrónica de ventas. 

5. Se crea el anexo 3. 

Página **13** de **99** 


<!-- página 14 -->
