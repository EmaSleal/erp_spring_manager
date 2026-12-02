# IV. Notas y codificaciones

> Páginas 65–84 del PDF original.

###### **IV. Notas sobre el Anexo 1** 

**Nota 1/** En la representación gráfica los campos “Tipo de documento electrónico”, “Clave del comprobante” y “numeración consecutiva” del comprobante deben quedar juntos. 

**Nota 2/** Cada tipo de comprobante electrónico tiene su etiqueta y XML Schema. 

|**T**<br>**Do**|**ipo de**<br>**cumento**|**Etiqueta**|**XML Schema**|
|---|---|---|---|
|Factura|electrónica|Factura Electrónica|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/facturaElectronica|
|Nota<br>electrón|de<br>débito<br>ica|Nota Debito Electrónica|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/notaDebitoElectronica|
|Nota<br>electrón|de<br>crédito<br>ica|Nota Crédito Electrónica|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/notaCreditoElectronica|
|Tiquete|Electrónico|Tiquete Electrónico|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/tiqueteElectronico|
|Factura<br>de Com|Electrónica<br>pra|Factura Electrónica Compra|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/facturaElectronicaCompra|
|Factura<br>de Exp|Electrónica<br>ortación|Factura Electrónica Exportación|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/facturaElectronicaExportacion|
|Recibo<br>de Pag|Electrónico<br>o|Recibo Electrónico Pago|https://cdn.comprobanteselectronicos.go.cr/xml-schemas/v4.4/reciboElectronicoPago|



**Nota 3/** La numeración de los comprobantes electrónicos y documentos asociados iniciará en 1, en aquellos casos donde el obligado tributario se traslade a utilizar comprobantes electrónicos por primera vez o se encuentre emitiendo los mismos conforme lo estipulado en la resolución Nº DGT-02-09, el sistema lo asignará automáticamente en el momento de la generación. 

Para aquellos casos donde el obligado tributario ya se encuentra utilizando comprobantes electrónicos conforme a la resolución vigente, y decida cambiar de plataforma de emisión deberá mantener la numeración consecutiva. 

Para generar la numeración consecutiva y la clave numérica del comprobante electrónico, definidas en la resolución vigente de comprobantes electrónicos que regula dicho consecutivo, se debe basar en la siguiente codificación: 

Página **65** de **99** 


<!-- página 66 -->

###### **_<u>Numeración consecutiva de los comprobantes electrónicos</u>_** 

Se conformará de la siguiente manera: 

- **a)** Los tres primeros dígitos identifican el local o establecimiento en el que se emitió el comprobante electrónico o documento asociado. El número 001 corresponde a la oficina central, casa matriz o establecimiento principal y los números 002 y subsiguientes identifican cada una de las sucursales. 

- **b)** Del cuarto al octavo dígito identificará la terminal o punto de venta de emisión del comprobante electrónico o documento asociado; en los casos que sólo se cuente con una terminal o se posea un servidor centralizado deberá visualizarse de la siguiente manera "00001". 

- **c)** Del noveno al décimo espacio corresponderá al tipo de comprobante electrónico o documento asociado; se deben utilizar los siguientes códigos: 

|**Tipo de comprobante o documento asociado**|**Código**|
|---|---|
|Factura electrónica|01|
|Nota de débito electrónica|02|
|Nota de crédito electrónica|03|
|Tiquete electrónico|04|
|Confirmación de aceptación del comprobante electrónico|05|
|Confirmación de aceptación parcial del comprobante electrónico|06|
|Confirmación de rechazo del comprobante electrónico|07|
|Factura electrónica de compras|08|
|Factura electrónica de exportación|09|
|Recibo Electrónico de Pago|10|



- **d)** Del undécimo al vigésimo dígito le corresponderá al consecutivo de los comprobantes electrónicos o documento asociado iniciando en el número 1, para cada sucursal o terminal según sea el caso. 

En caso de que se llegue al tope del uso de la numeración consecutiva, se podrá volver a empezar desde el número 1. 

Dicho consecutivo deberá visualizarse de la siguiente manera: 

Página **66** de **99** 


<!-- página 67 -->



<!-- Start of picture text -->
L413 BAS CD DAL)<br>TT 1 TPf pepe]<br><!-- End of picture text -->

###### **A: Casa matriz, sucursales** 

- **B: Terminal o punto de venta** 

- **C: Tipo de comprobante de documento asociado** 

- **D: Numeración del comprobante electrónico** 

###### **_<u>Clave Numérica de los comprobantes electrónicos</u>_** 

Se conformará de la siguiente manera: 

- **a)** Los primeros tres dígitos corresponden al código del país (506). 

- **b)** Del cuarto al quinto dígito, corresponde al día en que se genere el comprobante electrónico. 

- **c)** Del sexto al séptimo dígito, corresponde al mes en que se genere el comprobante electrónico. 

- **d)** Del octavo al noveno dígito, corresponde al año en que se genere el comprobante electrónico. 

- **e)** Del décimo al vigésimo primero caracter, corresponde al número de cédula del emisor. 

- **f)** Del vigésimo segundo al cuadragésimo primero dígito, corresponde a la numeración consecutiva del comprobante electrónico. 

- **g)** El cuadragésimo segundo le corresponde a la situación del comprobante electrónico para el cual se debe de utilizar la siguiente codificación: 

Página **67** de **99** 


<!-- página 68 -->

|**Código**|**Situación del**<br>**comprobante**<br>**electrónico**|**Descripción**|
|---|---|---|
|1|Normal|Corresponde a aquellos comprobantes electrónicos que son generados y<br>transmitidos en el mismo acto de compraventa y prestación del servicio al<br>sistema de validación de comprobantes electrónicos de la Dirección General de<br>Tributación, conforme con lo establecido en la norma vigente.|
|2|Contingencia|Corresponde a aquellos comprobantes electrónicos que sustituyen al<br>comprobante físico emitido por contingencia, conforme lo establecido en la<br>normavigente.|
|3|Sin internet|Corresponde a aquellos comprobantes que han sido generados y expresados<br>en formato electrónico conforme lo establecido en la norma vigente, pero que no<br>se cuenta con el respectivo acceso a internet.|



- **h)** Del cuadragésimo tercero al quincuagésimo dígito, corresponde al código de seguridad, el cual debe ser generado por el sistema del obligado tributario. 

   - El formato de la clave del comprobante electrónico debe visualizarse de la siguiente manera: 



<!-- Start of picture text -->
MSE CT DH En F241 Ga was<br>EE<br>A Cadgo ois D:Ao (G:Stuacidndsl comprebarte elctiino<br>Ba E:Nimeo denticasdn H: Oigodosequrca<br>C:Mes F: Numeracon consacutva<br><!-- End of picture text -->

Con respecto a los archivos que se generan para envió por correo y almacenamiento se debe acatar el siguiente formato: 

- XML del comprobante electrónico: clave.xml (50600000000000000000000000000000000000000000000000.xml) 

- XML de respuesta enviado por Hacienda: clave_respuesta.xml (50600000000000000000000000000000000000000000000000_respuesta.xml) 

- Pdf del comprobante electrónico: clave.pdf (50600000000000000000000000000000000000000000000000.pdf) 

Página **68** de **99** 


<!-- página 69 -->

En el caso de los XML de confirmación de los comprobantes electrónicos se debe utilizar el siguiente formato, el cual se encuentra compuesto de la clave del comprobante que se está confirmando guion (-) número de consecutivo del documento de confirmación: 

- clave-consecutivo.xml (50600000000000000000000000000000000000000000000000-00100000000000000000.xml) 

- clave-consecutivo.pdf (50600000000000000000000000000000000000000000000000-00100000000000000000.pdf) 

- clave-consecutivo_respuesta.xml (50600000000000000000000000000000000000000000000000-00100000000000000000_respuesta.xml) 

**Nota 4/** El formato para el tipo de identificación es el siguiente: 

|**Tipo de identificación**|**Código**|
|---|---|
|Cédula Física|01|
|Cédula Jurídica|02|
|DIMEX|03|
|NITE|04|
|**17**Extranjero No Domiciliado|05|
|**18**No Contribuyente|06|



**Nota 4.1/** El formato a utilizar para la identificación para generar la clave numérica es el siguiente: 

|**Tipo de identificación**|**Nota**|
|---|---|
|Cédula Física|Se debe agregar tres ceros antes de iniciar con el número de cédula con el fin de completar 12 dígitos|
|Cédula Jurídica|Se debe agregar dos ceros antes de iniciar con el número de cédula con el fin de completar 12 caracteres|
|DIMEX|En aquellos casos donde la cédula se encuentre compuesta de 11 dígitos se debe agregar un cero al inicio con el<br>fin de completar 12 dígitos|
|NITE|Se debe agregar dos ceros antes de iniciar con el número de identificación con el fin de completar 12 dígitos|



**17** Este tipo de identificación estará disponible en los **Datos del Emisor** de la **Factura Electrónica de Compra** únicamente para el registro de las adquisiciones de servicios o bienes intangibles a proveedores no domiciliados en Costa Rica, según el artículo 29 inciso d) y el Transitorio XV del Reglamento del IVA. 

En **Factura Electrónica** , estará disponible en los **Datos del Receptor,** únicamente cuando en el campo “Condición de la Venta” se haya seleccionado el código 12 “Ventas de Bienes No Nacionalizados” Este código también estará habilitado para su uso en la **Factura Electrónica de Exportación y Tiquete Electrónico.** 

**18** Este tipo de identificación estará disponible en los **Datos del Emisor** de la **Factura Electrónica de Compra** únicamente para el registro de las adquisiciones de bienes usados vendidos por un no contribuyente para los efectos contables que corresponda. Estará disponible únicamente cuando en el campo “Condición de la Venta” se haya seleccionado el código 13 “Ventas Bienes Usados No Contribuyentes”. 

Página **69** de **99** 


<!-- página 70 -->

###### **Nota 5/** En las Condiciones de la venta, se debe utilizar la siguiente codificación: 

|**Condiciones de la venta**|**Código**|
|---|---|
|Contado|01|
|Crédito|02|
|Consignación|03|
|Apartado|04|
|Arrendamiento con opción de compra|05|
|Arrendamiento en función financiera|06|
|Cobro a favor de un tercero|07|
|**19**Servicios prestados al Estado|08|
|**20**Pago de servicios prestado al Estado|09|
|**21**Venta a crédito en IVA hasta 90 días(Artículo 27, LIVA)|10|
|<sup>**22**</sup>Pago de venta a crédito en IVA hasta 90 días (Artículo 27,<br>LIVA)|11|
|23Venta Mercancía No Nacionalizada|12|
|24Venta Bienes Usados No Contribuyente|13|
|<sup>25</sup>Arrendamiento Operativo|14|
|26Arrendamiento Financiero|15|
|Otros (se debe indicar la condición de la venta en la<br>representacióngráfica)|99|



**19** Se utiliza dicha condición de venta cuanto el servicio que se le preste al estado, una vez generada la factura no se recibe el pago de forma inmediata. 

**20** El código 09, Pago de servicios prestado al Estado se utilizará únicamente para efectos de los Recibos Electrónicos de Pago que cancelen una Factura Electrónica original con código 08. Cualquier modificación por medio de NC o ND, debe realizarse a la factura electrónica original, con código 08. 

**21** Este código se debe de utilizar, cuando el comprobante electrónico que se está generando por la venta de un bien o servicio gravado con IVA es a crédito y además la venta del bien o servicio cumple con las características establecidas en el artículo 3 inciso 8) y 27 de la LIVA. 

**22** El código 11, Pago de venta a crédito en IVA hasta 90 días (Artículo 27, LIVA) se utilizará. utilizará únicamente para efectos del Recibo Electrónico que cancelen una Factura Electrónica original con código 10. Cualquier modificación por medio de NC o ND, debe realizarse a la factura electrónica original, con código 10. 

**23** Ventas de una mercancía cuando la misma no se encuentra nacionalizada en Costa Rica, puede ser antes o después de haber presentado la Declaración de Mercancías ante la Autoridad Aduanera del país destino. Ejemplo: Ventas Sucesivas. 

**24** Ventas de bienes usados por parte un no contribuyente a un Obligado Tributario, que ocupe respaldar en su contabilidad dicha compra. Aplicará únicamente en factura electrónica de compra. 

**25** Se entiende como arrendamiento operativo, lo definido en las normas tributarias, por ejemplo, el Decreto 32876-H y sus modificaciones. 

**26** Se entiende como arrendamiento financiero, lo definido en las normas tributarias, por ejemplo, el Decreto 32876-H y sus modificaciones. 

Página **70** de **99** 


<!-- página 71 -->

###### **Nota 6/** En los medios de pago, se debe de utilizar la siguiente codificación: 

|**Medios de pago **|**Código **|
|---|---|
|Efectivo|01|
|Tarjeta|02|
|Cheque|03|
|Transferencia – depósito bancario|04|
|27Recaudado por terceros|05|
|SINPE MOVIL|06|
|Plataforma Digital|07|
|Otros (se debe indicar el medio de pago en la representación<br>gráfica)|99|



###### **Nota 7/** Para efectos de visualización e impresión se mostrará su descripción. 

###### **Nota 8/** El desglose de los Códigos de los impuestos son los siguientes: 

|**Código del Impuesto***|**Código**|
|---|---|
|Impuesto al Valor Agregado|01|
|Impuesto Selectivo de Consumo|02|
|Impuesto Único a los Combustibles|03|
|Impuesto específico de Bebidas Alcohólicas|04|
|Impuesto Específico sobre las bebidas envasadas sin<br>contenido alcohólicoy jabones de tocador|05|
|Impuesto a los Productos de Tabaco|06|
|**28**IVA (cálculo especial)|07|
|IVA Régimen de Bienes Usados (Factor)|08|
|Impuesto Específico al Cemento|12|
|Otros|99|



> **27** El código 06, Recaudado por terceros se utilizará cuando el pago sea recibido por un tercero y no por quien emite el servicio o mercancía ejemplo: pago de recibos telefónicos en supermercados 

> **28** Este código se utilizará cuando se realicen ventas de bienes o servicios donde el cálculo de la base imponible del IVA sea especial, por ejemplo, bienes usados, ventas por catálogo, bebidas alcohólicas o no alcohólicas. 

Página **71** de **99** 


<!-- página 72 -->

###### **Nota 8.1/** Cuando se trata del IVA las tarifas y códigos a utilizar son las siguientes: 

|**Tarifa Impuesto Valor Agregado**|**Código**|
|---|---|
|**29**Tarifa 0%(Artículo 32, num 1, RLIVA)|01|
|Tarifa reducida 1%|02|
|Tarifa reducida 2%|03|
|Tarifa reducida 4%|04|
|**30**Transitorio 0%|05|
|**31**Transitorio 4%|06|
|**32**Tarifa transitoria 8%|07|
|Tarifa general 13%|08|
|Tarifa reducida 0.5%|09|
|**33**Tarifa Exenta|10|
|**34**Tarifa 0% sin derecho a crédito|11|



> **29** La tarifa 0% se utilizará únicamente cuando la transacciones que se realicen correspondan a las transacciones definidas en el artículo 32, numeral 1 del Reglamento de la Ley sobre el Impuesto al Valor Agregado, que otorga derecho a crédito pleno, como por ejemplo ventas a la CCSS o a municipalidades, entre otros. 

> **30** El código 05, Transitorio 0% se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **31** El código 06, Transitorio 4% se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **32** El código 07, Transitorio 8% se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **33** El código 10, Tarifa Exenta Ley 9635, Articulo 8. 

**34** El código 11, se utilizará únicamente en aquellos casos en los que se registre la transacción de un bien o servicio no sujeto pero que no otorga derecho a crédito. 

Página **72** de **99** 


<!-- página 73 -->

###### **Nota 9/** Los códigos de referencia a utilizar son: 

|**Descripción del campo**||**Código**|
|---|---|---|
|Anula Documento de Referencia|01||
|Corrige monto|02||
|Referencia a otro documento|04||
|Sustituye comprobante provisional por contingencia.|05||
|Devolución de mercancía|06||
|Sustituye comprobante electrónico.|07||
|Factura Endosada|08||
|Nota de crédito financiera|09||
|Nota de débito financiera|10||
|Proveedor No Domiciliado|11||
|Nota de crédito financiera por exoneración posterior a la<br>facturación|12||
|Anula documento de referencia por error material|13||
|Corrige monto por error material|14||
|Sustituye comprobante electrónico por error material|15||
|Sustituye comprobante electrónico rechazado|16||
|**35**Pago a comprobante electrónico|17||
|Otros|99||



###### **Nota: Tratamiento de códigos para notas de crédito y débito según su efecto contable en las declaraciones autoliquidativas.** 

**1.** Los códigos “01”, “02” y “06”, cuando se utilizan en las notas de crédito o débito, deben reflejar su efecto contable en el mismo período en el cual se generó la nota de crédito. En el caso del código “01”, cuando sea necesario generar un nuevo comprobante electrónico deberá indicar en el apartado de referencia de este último el código “07” para el campo “códigos de referencia”. Para este comprobante electrónico se deberá de reflejar su efecto contable en el mismo período en el cual se generó. 

**2.** Los códigos “13” y “14”, cuando se utilizan en las notas de crédito o débito, deben reflejar su efecto contable en el mismo período del comprobante electrónico que se está modificando mediante la nota de crédito o débito. En el caso del código “13”, cuando sea necesario generar un nuevo comprobante electrónico deberá indicar en el apartado de referencia de este último el código “15”. para el campo “códigos de referencia”. 

**3.** El código 12, Nota de crédito financiera por exoneración posterior a la facturación, se utilizará únicamente para efectos de las notas de crédito financiera que lo requieran cuando se aplique una exoneración concreta de impuestos locales aprobada posterior a la transacción, deben reflejar su efecto contable en el mismo período en el cual se generó la nota de crédito. 

**35** El código 17, es de uso exclusivo del Recibo Electrónico de Pago 

Página **73** de **99** 


<!-- página 74 -->

**Nota 10/** La codificación a utilizar en el campo “Tipo de documento de referencia” es la siguiente, sin embargo, para efectos de impresión y visualización se debe mostrar la descripción del código: 

|**Tipo de Documento Referencia**|**Código**|
|---|---|
|Factura electrónica|01|
|Nota de débito electrónica|02|
|Nota de crédito electrónica|03|
|Tiquete electrónico|04|
|Nota de despacho|05|
|Contrato|06|
|Procedimiento|07|
|Comprobante emitido en contingencia|08|
|**36**Devolución mercadería|09|
|Comprobante electrónico rechazado por el Ministerio de<br>Hacienda|10|
|Sustituye factura rechazada por el Receptor del comprobante|11|
|Sustituye Factura de exportación|12|
|**37**Facturación mes vencido|13|
|Comprobante aportado por contribuyente de Régimen<br>Especial.|14|
|Sustituye una Factura electrónica de Compra|15|
|**38**Comprobante de Proveedor No Domiciliado|16|
|Nota de Crédito a Factura Electrónica de Compra|17|
|Nota de Débito a Factura Electrónica de Compra|18|
|Factura Electrónica de Exportación|19|
|Recibo Electrónico de Pago|20|
|Otros|99|



**36** El código 09, Devolución de mercadería se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

**37** El código13 se puede utilizar en los comprobantes electrónicos únicamente cuando el servicio prestado vence el último día del mes, como por ejemplo servicios públicos, los cuales se facturan en los primeros días del mes, pero los ingresos pertenecen al mes anterior; En el campo “fecha de emisión del documento de referencia” del apartado de referencia de debe de indicar la fecha del periodo fiscal que corresponde el ingreso de la factura. **38** El código16 únicamente podrá ser utilizado en la Factura Electrónica de Compra. 

Página **74** de **99** 


<!-- página 75 -->

**Nota 10.1/** La codificación a utilizar en el campo “Tipo de documento de autorización o exoneración” es la siguiente, sin embargo, para efectos de impresión y visualización se debe mostrar la descripción del código: 

|**Tipo de Documento de exoneración o autorización**|**Código**|
|---|---|
|**39**Compras autorizadas por la Dirección General de Tributación|01|
|Ventas exentas a diplomáticos|02|
|Autorizado por Ley especial|03|
|Exenciones Dirección General de Hacienda Autorización Local Genérica|04|
|**40**Exenciones Dirección General de Hacienda Transitorio V (servicios de<br>ingeniería, arquitectura, topografía obra civil)|05|
|**41**Servicios turísticos inscritos ante el Instituto Costarricense de Turismo(ICT)|06|
|**42**Transitorio XVII (Recolección, Clasificación, almacenamiento de Reciclaje<br>y reutilizable)|07|
|Exoneración a Zona Franca|08|
|Exoneración de servicios complementarios para la exportación articulo 11<br>RLIVA|09|
|**43**Órgano de las corporaciones municipales|10|
|**44**Exenciones Dirección General de Hacienda Autorización de Impuesto Local<br>Concreta|11|
|Otros|99|



> **39** El código 01, Compras autorizadas por la Dirección General de Tributación se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **40** El código 05, Exenciones Dirección General de Hacienda Transitorio V (servicios de ingeniería, arquitectura, topografía obra civil se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **41** El código 06, Servicios turísticos inscritos ante el Instituto Costarricense de Turismo (ICT) se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

**42** El código 07, Transitorio XVII (Recolección, Clasificación, almacenamiento de Reciclaje y reutilizable) se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran. 

> **43** El código 10 la corporación municipal, se entenderá de acuerdo a lo establecido en los artículos 169 y siguientes de la Constitución Política, las Municipalidades son corporaciones de carácter autónomo, cuya competencia es la administración de los intereses y servicios locales en cada cantón en beneficio de la colectividad. 

> **44** El código11 sobre “Autorización de impuesto local concreta” emitida por el Departamento de Gestión de Exenciones es de uso exclusivo cuando el receptor sea un beneficiario que disfrute de un incentivo fiscal para que puedan aplicar o bien puedan solicitar la devolución de impuestos locales, producto de compras en el mercado local. Se utilizará únicamente para efectos de las Notas de Crédito y Notas de Débito que lo requieran a comprobantes emitidos con esta exoneración. 

Página **75** de **99** 


<!-- página 76 -->

**Nota 11/** Los códigos para la descripción del mensaje son: 



<!-- Start of picture text -->
Mensaje Código<br>Aceptado  1<br>45 Aceptación parcial  2<br>Rechazado  3<br><!-- End of picture text -->

**Nota 12/** La codificación a utilizar en el campo “Tipo de Código de producto/servicio” es la siguiente, sin embargo, para efectos de impresión y visualización se debe mostrar la descripción del nombre: 

|**Tipo de Código de producto/servicio**|**Código**|
|---|---|
|Código del producto del vendedor|01|
|Código del producto del comprador|02|
|**46**Código del producto asignado por el<br>fabricante – industriales o importadores|03|
|Código uso interno|04|
|Otros|99|



**Nota 13/** En todos los comprobantes electrónicos debe indicarse el Tipo de moneda en que se realizó la operación, para efectos de impresión y visualización se debe mostrar del Código de la moneda utilizada. 

**Nota 13.1/** El Código a utilizar en el nodo " Código y Tipo de Moneda “es el siguiente: Ver documento denominado “Codigodemoneda_V4.4”. 

**Nota 14/** La codificación a utilizar en los campos cantón, provincia y distrito en Tipo de documento es la siguiente: Ver documento denominado “Codificacionubicacion_V4.4” 

> **45** Aceptación parcial: Para uso exclusivo del Obligado Tributario permite aceptar de forma parcial el contenido de un comprobante electrónico, permitiendo con esto la confesión de una nota de crédito que permita ajustar la operación por el monto menor al de la factura originalmente emitida, de forma tal que la suma algebraica de sus importes, sea positivo el de la factura y negativo el de la nota de crédito, dando como resultado el valor neto real de la operación. 

**46** Cuando se Facturen códigos CAByS, este código hará referencia a los códigos estandarizados SKU, GTIN o equivalentes, con el que el paquete es identificado en la industria. 

Página **76** de **99** 


<!-- página 77 -->

###### **Nota 15/** La codificación a utilizar en el campo “Unidad de medida” es la siguiente: 

|**Símbolo**|**Descripción**|
|---|---|
|**1**|uno(índice de refracción)|
|**´**|minuto|
|**´´**|segundo|
|**°C**|grado Celsius|
|**1/m**|1por metro|
|**A**|Ampere|
|**A/m**|amperepor metro|
|**A/m²**|amperepor metro cuadrado|
|**Acv**|Activo Virtual|
|**Al**|Alquiler de uso habitacional|
|**Alc**|Alquiler de uso comercial|
|**B**|bel|
|**Bq**|Becquerel|
|**C**|coulomb|
|**C/kg**|coulombpor kilogramo|
|**C/m²**|coulombpor metro cuadrado|
|**C/m³**|coulombpor metro cúbico|
|Cc|Cajuela de café|
|**Cd**|Candela|
|**cd/m²**|candelapor metro cuadrado|
|**Cm**|Comisiones|
|**cm**|centímetro|
|Cu|cuartillos de café|
|**D**|día|
|**eV**|electronvolt|
|**F**|farad|
|**F/m**|faradpor metro|
|Fa|fanega de café|
|**G**|Gramo|



Página **77** de **99** 


<!-- página 78 -->

|**Símbolo**|**Descripción**|
|---|---|
|**Gal**|Galón|
|**Gy**|gray|
|**Gy/s**|gray por segundo|
|**h**|hora|
|**H**|henry|
|**H/m**|henry por metro|
|**Hz**|hertz|
|**I**|Intereses|
|**J**|Joule|
|**J/(kg·K)**|joulepor kilogramo kelvin|
|**J/(mol·K) **|joulepor mol kelvin|
|**J/K**|joulepor kelvin|
|**J/kg**|joulepor kilogramo|
|**J/m³**|joulepor metro cúbico|
|**J/mol**|joulepor mol|
|**K**|Kelvin|
|**Kat**|katal|
|**kat/m³**|katalpor metro cúbico|
|**Kg**|Kilogramo|
|**kg/m³**|kilogramopor metro cúbico|
|**Km**|Kilometro|
|**Kw**|kilovatios|
|**kWh**|Kilovatiospor hora|
|**L**|litro|
|**Lm**|lumen|
|**Ln**|pulgada|
|**Lx**|lux|
|**M**|Metro|
|**m/s**|metropor segundo|
|**m/s²**|metropor segundo cuadrado|
|**m²**|metro cuadrado|
|**m³**|metro cúbico|
|**Min**|minuto|



Página **78** de **99** 


<!-- página 79 -->

|**Símbolo**|**Descripción**|
|---|---|
|**mL**|mililitro|
|**Mm**|Milímetro|
|**Mol**|Mol|
|**mol/m³**|molpor metro cúbico|
|**N**|newton|
|**N/m**|newtonpor metro|
|**N·m**|newton metro|
|**Np**|neper|
|**º**|grado|
|**Os**|Otro tipo de servicio|
|**Otros**|Se debe indicar la descripción de la medida a utilizar|
|**Oz**|Onzas|
|**Pa**|pascal|
|**Pa·s**|pascal segundo|
|Qq|Quintal|
|**Rad**|radián|
|**rad/s**|radiánpor segundo|
|**rad/s²**|radiánpor segundo cuadrado|
|**S**|Segundo|
|**s**|siemens|
|**Sp**|Servicios Profesionales|
|Spe|Serviciospersonales|
|**Sr**|estereorradián|
|**St**|Servicios técnicos|
|**Sv**|sievert|
|**t**|tesla|
|**T**|tonelada|
|**U**|unidad de masa atómica unificada|
|**Ua**|unidad astronómica|
|**Unid**|Unidad|
|**V**|volt|
|**V/m**|voltpor metro|
|**W**|Watt|



Página **79** de **99** 


<!-- página 80 -->

|**Símbolo**|**Descripción**|
|---|---|
|**W/(m·K) **|wattpor metro kevin|
|**W/(m²·sr) **|wattpor metro cuadrado estereorradián|
|**W/m²**|wattpor metro cuadrado|
|**W/sr**|wattpor estereorradián|
|**Wb**|weber|
|**Ω**|ohm|



**Nota 16/** La codificación a utilizar en el campo “Tipo de documento” es la siguiente: 

|**Tipo de documento**|**Código**|
|---|---|
|Contribución parafiscal|01|
|Timbre de la Cruz Roja|02|
|Timbre de Benemérito Cuerpo de Bomberos<br>de Costa Rica.|03|
|Cobro de un tercero|04|
|Costos de Exportación|05|
|Impuesto de servicio 10%|06|
|Timbre de Colegios Profesionales|07|
|Depósitos de Garantía|08|
|Multas o Penalizaciones|09|
|Intereses Moratorios|10|
|Otros Cargos|99|



**Nota 17/** La codificación a utilizar en el campo “Código” será la indicada en el catálogo de bienes y servicios (CABYS) 

Página **80** de **99** 


<!-- página 81 -->

###### **Nota 18/** La condición del impuesto a utilizar es la siguiente: 

|**Condición de impuesto**|**Código**|
|---|---|
|**47**Genera crédito IVA|01|
|**48**Genera Crédito parcial del IVA|02|
|**49**Bienes de Capital|03|
|**50**Gasto corriente no genera crédito|04|
|**51**Proporcionalidad|05|



**Nota 19 /** El Código a utilizar en campo “forma farmacéutica”: Ver documento denominado “Código de forma Farmacéutica”. 

**Nota 20 /** Los tipos de descuentos a utilizar en el campo “Código del Descuento” del Descuento son los siguientes: 

|**Tipo Descuentos**|**Código **|
|---|---|
|Descuentopor Regalía|01|
|Descuento por Regalía o<br>Bonificación. IVA Cobrado<br>al Cliente|02|
|Descuentopor Bonificación|03|
|Descuentopor volumen|04|
|Descuento por Temporada<br>(estacional)|05|
|Descuentopromocional|06|
|Descuento Comercial|07|
|Descuentopor frecuencia|08|
|Descuento sostenido|09|
|Otros descuentos|99|



**47** Se utiliza, cuando el IVA pagado se utilizará en su totalidad como un crédito en la declaración del Impuesto al Valor Agregado. 

**48** Se utiliza, cuando el crédito que se aplica es proporcional a la tarifa reducida, ejemplo se adquiere una computadora gravada al 13% para servicios médicos, por lo cual del impuesto pagado me acredito un 4% y el restante 9% se constituye como un costo, o la factura posee líneas para diferentes actividades. 

**49** Se utiliza, cuando se adquieren bienes utilizados en la producción o fabricación de productos (bienes de consumo) que no están incorporados como componentes o materias primas de estos. ejemplo equipos, inmuebles etc. 

**50** Se utiliza cuando el IVA pagado no es aplicable en la declaración de Impuesto al Valor Agregado, por el contrario, representa un gasto en la declaración de utilidades. 

**51** Se utiliza, cuando al momento que la confirmación de la factura se desconoce si el bien o servicio, será utilizado en la producción o prestación de servicio que se encuentren gravados del IVA, o desconozco la tarifa que puedo aplicar como crédito para cada actividad económica. 

Página **81** de **99** 


<!-- página 82 -->

###### **Nota 21/** La condición del IVA cobrado a nivel de fábrica a utilizar es la siguiente: 

|**IVA cobrado a nivel de fábrica**|**Código**|
|---|---|
|Venta de bienes con IVA según el sistema especial de||
|determinación de IVA a nivel de fábrica (Se utiliza cuando se está<br>cobrando el IVA a nivel de fábrica.|01|
|Ventas exentas según el sistema especial de determinación de||
|IVA a nivel de fábrica, mayorista y aduanas (se utiliza cuando el||
|producto se encuentra exento ya que el bien soporto el cobro de|02|
|impuestos a nivel de fábrica).||



###### **Nota 22/** La codificación a utilizar en el campo “Tipo de Transacción” es la siguiente: 

|**Descripción **|**Código**|
|---|---|
|Venta Normal de BienesyServicios(Transacción General)|01|
|Mercancía de Autoconsumo exento|02|
|Mercancía de Autoconsumogravado|03|
|Servicio de Autoconsumo exento|04|
|Servicio de Autoconsumogravado|05|
|Cuota de afiliación|06|
|Cuota de afiliación Exenta|07|
|Bienes de Capitalpara el emisor|08|
|Bienes de Capitalpara el receptor.|09|
|Bienes de Capitalparapara el emisoryel receptor.|10|
|52Bienes de capital de autoconsumo exentopara el emisor|11|
|53Bienes de capital sin contraprestación a terceros exentopara el emisor|12|
|54Sin contraprestación a terceros|13|



**52** _Se utiliza cuando se haya retirado bienes de capital para uso o consumo personal del contribuyente (LIVA art. 2, párrafo 1 e inciso 1, subinciso e) y RLIVA art. 1, incisos 4 y 5)._ 

> **53** _Se utiliza cuando se haya retirado bienes de capital para su transferencia sin contraprestación a terceros (LIVA art. 2, párrafo 1 e inciso 1, subinciso e) y RLIVA art. 1, inciso 5)._ 

> **54** Se utiliza cuando se haya el retiro de bienes para uso o consumo personal del contribuyente o su transferencia sin contraprestación a terceros (LIVA art 2, inciso 1, subinciso e), 

Página **82** de **99** 


<!-- página 83 -->

###### **Nota 23/** La codificación a utilizar en el campo “Nombre de la Institución o dependencia que emitió la exoneración” es la siguiente: 

|**Nombre de la Institución**|**Código **|
|---|---|
|Ministerio de Hacienda|01|
|Ministerio de Relaciones ExterioresyCulto|02|
|Ministerio de AgriculturayGanadería|03|
|Ministerio de Economía, Industria y Comercio|04|
|Cruz Roja Costarricense|05|
|Benemérito Cuerpo de Bomberos de Costa Rica|06|
|Asociación Obras del Espíritu Santo|07|
|Federación Cruzada Nacional de protección al Anciano<br>(Fecrunapa)|08|
|Escuela de Agricultura de la Región Húmeda(EARTH)|09|
|Instituto Centroamericano de Administración de Empresas<br>(INCAE)|10|
|Junta de Protección Social(JPS)|11|
|Autoridad Reguladora de los Servicios Públicos(Aresep)|12|
|Otros|99|



Página **83** de **99** 


<!-- página 84 -->
