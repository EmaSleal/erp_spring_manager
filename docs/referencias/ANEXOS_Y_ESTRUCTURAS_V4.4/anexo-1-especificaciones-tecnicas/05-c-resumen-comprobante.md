# c) Resumen del comprobante

> Páginas 50–57 del PDF original.

##### **c) Resumen del comprobante /Total de comprobante. Moneda** 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**Condici**|**ón d**|**el Campo**||
|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**<br>**FEC**|**TE**|**NC**<br>**ND**|**REP**|
|ResumenFactura|Resumen de la Factura|ComplexType||▪Tipo complejo que representa el resumen de la factura.|1|1<br>1|1|1<br>1|1|
|> > CodigoTipoMoneda|Código y Tipo de<br>Moneda|ComplexType||▪Campo obligatorio en todos los comprobantes|1|1<br>1|1|1<br>1|1|
|> > > CodigoMoneda|Código de la moneda|String|3|▪Ver nota 13 y nota 13.1<br>▪Validación: Se verificará el cumplimiento de la nota 13 y nota<br>13.1|1|1<br>1|1|1<br>1|1|
|> > > TipoCambio|Tipo de cambio|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪En caso de utilizar el código de moneda correspondiente a<br>colones (CRC) en este campo será “1”.<br>▪En caso de utilizar el código de moneda correspondiente a<br>dólares americanos (USD), se debe de indicar el tipo de cambio<br>de venta de referencia publicado por el Banco Central de Costa<br>Rica, conforme lo establece la Ley 9635.<br>▪En caso de utilizar códigos de monedas, diferentes a los<br>códigos CRC y USD se utilizará, el tipo de cambio respecto a<br>colones.<br>▪Validación: En caso de que en el campo “Código de la moneda”<br>se utilicen colones (CRC) se verificará que el valor del campo<br>sea “1”.<br>En caso de utilizar códigos de monedas, diferentes a los códigos<br>CRC se verificará que el valor del campo sea mayor a 0.<br>Se debe de indicar por parte del Emisor el tipo de cambio de<br>venta de referencia publicado por el Banco Central de Costa<br>Rica, conforme lo establece la Ley 9635..<br>Caso contrario rechazará el comprobante.|1|1<br>1|1|1<br>1|1|
|> TotalServGravados|Total servicios gravados<br>con IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a un servicio y el<br>servicio este gravado con IVA.<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪En el caso que exista una exoneración Este campo se obtiene<br>de la multiplicación (1-porcentaje de exoneración) por el monto<br>total de la venta de servicios<br>▪Porcentaje de exoneración: (Suma de los montos exonerados<br>/Suma de los montos de impuesto)<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 5,6,7,8,9 del CAByS y que<br>este gravado con IVA, deberá de cumplir con el cálculo de este<br>campo. Caso contrario rechazará el comprobante.|2|2<br>2|2|2<br>2|4|



Página **50** de **99** 


<!-- página 51 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**Condic**|**ión**|**d**|**el Campo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**<br>**FEC**|**T**|**E**|**NC**<br>**ND**|**REP**|
|> TotalServExentos|Total servicios exentos<br>de IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a un servicio y el<br>servicio este exento de IVA (que se utilice el código 10 de tarifa<br>exenta del IVA de la nota 8.1)<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 5,6,7,8,9 del CAByS y que<br>estén exentos de IVA, deberá de cumplir con el cálculo de este<br>campo. Caso contrario rechazará el comprobante.|2|2<br>2||2|2<br>2|4|
|> TotalServExonerado|Total servicios<br>exonerados del IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando el servicio<br>esté gravado y se preste a un cliente que goce de exoneración,<br>se debe de indicar el monto equivalente al porcentaje<br>exonerado.<br>▪Se obtiene de la multiplicación del porcentaje de la exoneración<br>por el monto total del servicio.<br>Porcentaje de exoneración: (Suma de los montos exonerados<br>/Suma de los montos de impuesto)<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de Bien o<br>Servicio” se utilicen códigos que empiecen con: 5,6,7,8,9 del<br>CAByS y que goce de exoneración del IVA, deberá de cumplir<br>con el cálculo de este campo. Caso contrario se rechazará el<br>comprobante.|2|4<br>2||2|2<br>2|4|
|> TotalServNoSujeto|Total servicios No<br>Sujetos de IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a un servicio y el<br>servicio sea No Sujeto de IVA (que se utilicen los códigos de<br>tarifa del IVA 01 y 11 de la nota 8.1)<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 5,6,7,8,9 del CAByS  y<br>que este no sujeto de IVA, deberá de cumplir con el cálculo de<br>este campo. Caso contrario se rechazará el comprobante.|2|4<br>2||2|2<br>2|4|
|||||▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a una mercancía<br>y la mercancía este gravada con IVA, con excepción de las|||||||
|> TotalMercanciasGravadas|Total mercancías<br>gravadas con IVA|Decimal|18,5|mercancías que indiquen “IVA cobrado a nivel de fábrica” código<br>02 de la nota 21<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Este campo se obtiene de la sumatoria de los campos de Monto<br>Totalde cadalínea de detalle que contengaIVA,menoslas|2|2<br>2||2|2<br>2|4|



Página **51** de **99** 


<!-- página 52 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**Condic**|**ión**|**d**|**el Campo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**<br>**FEC**|**T**|**E**|**NC**<br>**ND**|**REP**|
|||||líneas de detalle que contengan el código de “IVA cobrado a<br>nivel de Fábrica” código 02 de la nota 21<br>▪En el caso que exista una exoneración este campo se obtiene<br>de la multiplicación (1-porcentaje de exoneración) por el monto<br>total de la venta de mercancías.<br>▪Porcentaje de exoneración: (Suma de los montos exonerados<br>/Suma de los montos de impuesto)<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 0,1,2,3,4 del CAByS y que<br>este gravado con IVA, deberá de cumplir con el cálculo de este<br>campo. Caso contrario se rechazará el comprobante.|||||||
|> TotalMercanciasExentas|Total mercancías<br>exentas de IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a una mercancía<br>y la mercancía este exenta de IVA (que se utilice el código 10 de<br>tarifa exenta del IVA de la nota 8.1).<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 0,1,2,3,4 del CAByS y que<br>este exento de IVA, deberá de cumplir con el cálculo de este<br>campo. Caso contrario se rechazará el comprobante.|2|2<br>2||2|2<br>2|4|
|> TotalMercExonerada|Total mercancías<br>exoneradas del IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando la mercancía<br>o producto esté gravada y se venda a un cliente que goce de<br>exoneración para la compra de la misma.<br>▪Se obtiene de la multiplicación del porcentaje de la exoneración<br>por el monto total de la venta de mercancías.<br>Porcentaje de exoneración: (Suma de los montos exonerados<br>/Suma de los montos de impuesto)<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 0,1,2,3,4 del CAByS y que<br>goce de exoneración del IVA, deberá de cumplir con el cálculo<br>de este campo.Caso contrario serechazará elcomprobante.|2|4<br>2||2|2<br>2|4|
|> TotalMercNoSujeta|Total mercancías No<br>Sujetas de IVA|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se<br>seleccionen códigos CAByS que correspondan a una mercancía<br>y la mercancía sea No Sujeta de IVA(que se utilicen los códigos<br>de tarifa del IVA 01 y 11 de la nota 8.1).<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: En caso que en el campo “Código de bien o servicio”<br>se utilicen códigos que empiecen con: 0,1,2,3,4 del CAByS y que<br>este no sujeto de IVA, deberá de cumplir con el cálculo de este<br>campo.Caso contrario serechazará elcomprobante.|2|4<br>2||2|2<br>2|4|



Página **52** de **99** 


<!-- página 53 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**|||**Condic**|**ión de**|**l Campo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**|**FEC**|**TE**|**NC**<br>**ND**|**REP**|
|> TotalGravado|Total gravado|Decimal|18,5|▪Se obtiene de la suma de los campos “total servicios gravados<br>con IVA” mas “total de mercancías gravadas con IVA”.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|2|2|2|2|2<br>2|4|
|> TotalExento|Total exento|Decimal|18,5|▪Se obtiene de la suma de los campos “total servicios exentos<br>de IVA” mas “total de mercancías exentas de IVA”.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|2|2|2|2|2<br>2|4|
|> TotalExonerado|Total exonerado|Decimal|18,5|▪Se obtiene de la suma de los campos “total servicios<br>exonerados de IVA” mas “total de mercancías exoneradas del<br>IVA”.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|2|4|2|2|2<br>2|4|
|> TotalNoSujeto|Total No Sujeto|Decimal|18,5|▪Se obtiene de la suma de los campos “Total servicios No<br>Sujetos de IVA” mas “Total mercancías No Sujetas de IVA”.<br>Es un número decimal compuesto por 13 enteros y 5 decimales.|2|4|2|2|2<br>2|4|
|> TotalVenta|Total venta|Decimal|18,5|▪Se obtiene de la sumatoria de los campos “total gravado”, “total<br>exento”, “Total Exonerado” y “Total No Sujeto”.<br>▪En caso del “Recibo Electronico de Pago” se obtiene de la suma<br>de los montos totales de las líneas de detalle.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|1|1|1|1|1<br>1|1|
|> TotalDescuentos|Total descuentos|Decimal|18,5|▪Se obtiene de la suma de todos los campos de “monto de<br>descuentos concedidos”.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|2|2|2|2|2<br>2|4|
|> TotalVentaNeta|Total venta neta|Decimal|18,5|▪Se obtiene de la resta de los campos “total venta” menos “total<br>descuento”.<br>▪Es un número decimal compuestopor 13 enterosy5 decimales.|1|1|1|1|1<br>1|1|
|> TotalDesgloseImpuesto {1,1000}|Total Desglose por<br>Impuesto Cobrado|ComplexType||▪Tipo complejo que contiene los montos desglosados por<br>impuesto cobrado en el comprobante electrónico.<br>▪Se repetirán la cantidad de códigos de impuestos que se hayan<br>incluido en las líneas de detalles. En el caso de las líneas que<br>contengan “surtidos”, se utilizará para este cálculo la información<br>de los campos monto del nodo “Impuesto Surtido”. . En los casos<br>en que el impuesto sea asumido por el emisor o cobrado a nivel<br>de fábrica, se indicará la tarifa y el monto igual a 0<br>▪Este campo es de condición obligatoria, cuando existen<br>producto/servicio gravados con algún impuesto en las líneas de<br>detalle El mismo se obtiene de la suma de los campos<br>denominados “Monto del impuesto” de las líneas que no poseen<br>exoneración más todos los “Impuestos Netos” de las líneas que,<br>si poseen exoneración o se calculen en el campo “Impuestos<br>Asumidos por el Emisor o cobrado a Nivel de Fábrica”,<br>entendiendoel impuesto neto como la resta entre el campo<br>Monto del Impuesto menos las Exoneraciones o Impuestos<br>Asumidos por el Emisor o cobrado a Nivel de Fábrica para cada|2|2|2|2|2<br>2|2|



Página **53** de **99** 


<!-- página 54 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**Condici**|**ón**|**de**|**l Campo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**<br>**FEC**|**T**|**E**|**NC**<br>**ND**|**REP**|
|||||código de impuesto. En los casos en que el impuesto sea<br>asumido por el emisor o cobrado a nivel de fábrica, se indicará<br>la tarifa y el monto igual a 0..▪Validación: En caso de utilizar<br>líneas de detalles con cálculo de impuesto o monto del impuesto<br>se verificará el cumplimiento de este nodo. Caso contrario se<br>rechazará el comprobante.|||||||
|> > Codigo|Código de Impuesto|String|2|▪Ver nota 8. Es un campo fijo de dos posiciones.<br>▪Indicará los códigos de impuesto registrados en las líneas de<br>detalle.<br>▪Validación: Se verificará el cumplimiento del registro por la línea<br>de detalle conforme a la nota 8.|1|1<br>1||1|1<br>1|1|
|> > CodigoTarifaIVA|Código de la tarifa del<br>Impuesto al Valor<br>Agregado|String|2|▪Ver nota 8.1. Es un campo fijo de dos posiciones.<br>▪Se convierte en obligatorio para los Códigos 01, 07. de la nota<br>8. De aplicarse exoneraciones a surtidos que posean distintas<br>tarifas, se deberá utilizar la tarifa general de 13% código 08 de<br>la nota 8.”<br>▪Validación: Se verificará el cumplimiento del registro por la línea<br>de detalle conforme a la nota 8.1.|2|2<br>2||2|2<br>2|2|
|> > TotalMontoImpuesto|Monto por Tipo de<br>Impuesto|Decimal|18,5|▪Se obtiene de la sumatoria del monto por código de impuesto<br>cobrado en el comprobante electrónico|1|1<br>1||1|1<br>1|1|
|> TotalImpuesto|Total de impuesto|Decimal|18,5|▪Este campo es de condición obligatoria, cuando existen<br>producto/servicio gravados con algún impuesto en las líneas de<br>detalle. El mismo se obtiene de la suma de todos los campos<br>denominados “Monto del impuesto” de las líneas que no poseen<br>exoneración más todos los campos “Impuesto Neto” de las<br>líneas que si poseen exoneración o se hayan calculado<br>“Impuestos Asumidos por el Emisor o cobrado a Nivel de<br>Fábrica”.<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.|2|2<br>2||2|2<br>2|2|
|> TotalImpAsumEmisorFabrica|Total de Impuestos<br>Asumidos por el Emisor<br>o cobrado a Nivel de<br>Fábrica|Decimal|18,5|▪Este campo es de condición obligatoria, cuando existen<br>producto/servicio gravados con algún impuesto en las líneas de<br>detalle que sean asumidos por el emisor, el mismo se obtiene de|2|2<br>2||2|2<br>2|4|



Página **54** de **99** 


<!-- página 55 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**Condici**|**ón d**|**el Campo**||
|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**<br>**FEC**|**TE**|**NC**<br>**ND**|**REP**|
|||||la suma de todos los campos denominados “Impuestos<br>Asumidos por el Emisor o cobrado a Nivel de Fábrica”<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales<br>▪Validación: Se verificará el cumplimiento del cálculo de este<br>campo cuando se incluyan en las líneas de detalle impuestos<br>asumidos por el emisor o a nivel de fábrica. Caso contrario se<br>rechazará el comprobante.||||||
|><sup>**16**</sup>TotalIVADevuelto|IVA Devuelto|Decimal|18,5|▪Este campo será de condición obligatoria cuando se facturen<br>servicios de salud y cuyo método de pago sea “Tarjeta”.<br>▪Se obtiene de la sumatoria del Monto de los Impuestos pagado<br>por los servicios de salud en tarjetas, según lo que establezca la<br>norma, cuando se venda únicamente el servicio salud.<br>Cuando se genere una venta de un servicio de salud con más<br>de un medio de pago y/o se incluyan otros productos o servicios,<br>además de los servicios de salud se debe aplicar la siguiente<br>fórmula:<br>Monto IVA Devuelto = (monto pagado tarjeta / venta neta) *<br>Monto del impuesto<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: Se verificará que el monto indicado corresponda a<br>líneas de detalle con códigos CAByS de servicios médicos y el<br>medio de pago sea tarjeta. Caso contrario se rechazará el<br>comprobante.|2|4<br>4|2|2<br>2|4|
|> TotalOtrosCargos|Total Otros Cargos|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se posean<br>otros cargos.<br>▪Se obtiene de la suma de todos los campos “Monto del cargo”|2|2<br>2|2|2<br>2|4|
|||||▪Tipo complejo que contiene los montos desglosados por cada<br>medio de pago utilizado.||||||
|> MedioPago {1,4}|Medio de Pago|ComplexType||Este campo es de carácter obligatorio en todos los casos,<br>excepto cuando se utilice en el campo condición de la venta, los<br>códigos 02, 08 y 10, correspondientes a créditos<br>▪Sepuede utilizar hasta 4 tipos de medios depago.|2|2<br>2|2|2<br>2|1|



> **16** Cuando se genere una venta de un servicio de salud con más de un medio de pago y/o se incluyan otros productos o servicios, el siguiente componente de la formula se entenderá de la siguiente manera: **El monto del impuesto** : Corresponde a la suma de IVA calculado en las líneas de detalle correspondientes a la venta de servicios de salud con tarifa al 4% Para efectos de la aplicación de la devolución del IVA cuando se realiza el pago con diferentes medios, se debe aplicar la formula mencionada **definiendo de previo el monto a pagar con tarjeta** y posteriormente el o los montos a pagar con otros medios de pago se deben ajustar según lo defina el cliente de modo que la sumatoria de todos los medios de pago coincida con el monto total del comprobante después de aplicar el monto del IVA devuelto calculado. En ningún escenario el IVA Devuelto puede ser mayor al IVA calculado en las líneas de detalle correspondientes a la venta de servicios de salud con tarifa al 4% 

Página **55** de **99** 


<!-- página 56 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**Condici**<br> <br>|**ón d**<br>|**el Campo**<br> <br>||
|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**<br>**FEC**|**TE**|**NC**<br>**ND**|**REP**|
|> > TipoMedioPago|Tipo de Medio de Pago|String|2|▪Ver notas 6 y 7. Es un campo fijo de dos posiciones.<br>▪Validación: Se verificará el cumplimiento de las notas 6 y 7.|2|2<br>2|2|2<br>2|1|
|> > MedioPagoOtros|Detalle Medio de pago<br>OTROS|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros” de la<br>nota 6. Se debe describir puntualmente el medio de pago<br>utilizado.<br>▪Validación: Deberá contener mínimo 3 caracteres y un máximo<br>de 100|2|2<br>2|2|2<br>2|2|
|> > TotalMedioPago|Monto Total por Medio<br>de Pago|Decimal|18,5|▪Se deberá detallar el monto correspondiente al tipo de pago<br>seleccionado. Se volverá obligatorio cuando se utilice más de un<br>medio de pago.<br>▪Validación: Se deberá incluir un valor mayor a “cero”. Caso<br>contrario se rechazará el comprobante.|2|2<br>2|2|2<br>2|2|
|> TotalComprobante|Total del comprobante|Decimal|18,5|▪En todos los comprobantes, se obtiene de la suma de los<br>campos “total venta neta”, “monto total del impuesto” y “total<br>otros cargos” menos “total IVA devuelto” en caso de contar con<br>dichos campos.<br>▪En caso de Recibo Electrónico de Pago se obtiene de la suma<br>de los campos “Total de la venta”.<br>▪Este monto deberá coincidir con la sumatoria de los montos de<br>los totales por “Medio de Pago” cuando se utilicen dos o más.<br>▪Es un número decimal compuesto por 13 enteros y 5 decimales.<br>▪Validación: Se verificará que el cálculo coincida con la<br>sumatoria de los montos de los totales por “Medio de Pago”<br>cuando se utilicen dos o más. Caso contario se rechazará el<br>comprobante.|1|1<br>1|1|1<br>1|1|



Página **56** de **99** 


<!-- página 57 -->
