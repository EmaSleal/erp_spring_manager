# b) Detalle de la mercancía o servicio prestado

> Páginas 26–50 del PDF original.

##### **b) Detalle de la mercancía o servicio prestado** 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|DetalleServicio|Detalle del Servicio,<br>Mercancía u otro.|Complex<br>Type||▪Tipo complejo que agrupa las líneas del detalle.<br>▪Validación: Deberá de ser de carácter obligatorio en todos<br>los comprobantes, excepto en FE, TE, NC Y ND cuando se<br>utilice el nodo de “Otros Cargos” y se seleccione el código 04,<br>08, 09 y 10 de la nota 16 en el campo “Tipo de documento<br>otros cargos”y no cuente con una línea de servicio o producto|2<br>1<br>1|2<br>2|2|1|
|> LineaDetalle {1,1000}|Línea de detalle|Complex<br>Type||▪Tipo complejo que representa cada línea del detalle de la<br>mercancía o servicio prestado.<br>▪En el caso del Recibo Electrónico de Pago representa el<br>pago de un comprobante a crédito para las condiciones ya<br>establecidas para los códigos 08 y 10 de la nota 5.|1<br>1<br>1|1<br>1|1|1|
|> > NumeroLinea|NVúmero de la línea|PositiveI<br>nteger||▪De 1 a 1000|1<br>1<br>1|1<br>1|1|1|
|> > PartidaArancelaria|Partida Arancelaria|String|12|▪Se convierte en carácter obligatorio cuando se elija el tipo de<br>comprobante “Factura Electrónica de Exportación” para la<br>venta de una mercancía y se seleccione un código CAByS<br>que corresponda a un producto.<br>▪Validación: Deberá incluir al menos 12 dígitos cuando se<br>trate de una FEE, NC o ND que modifiquen una FEE y que el<br>primer digito del código CABYS sea 0, 1, 2, 3 y 4 (bienes).|4<br>2<br>4|4<br>2|2|4|
|**4 **> > CodigoCABYS|Código de Producto<br>/Servicio|String|13|▪Ver nota 17.<br>▪Para las Notas de Crédito y Débito será obligatorio el código<br>CAByS, cuando la misma se encuentre ligada a un<br>Comprobante electrónico que contenga código CAByS.<br>▪No será obligatorio en las Notas de Crédito o Débito cuando<br>en el apartado de “Información de Referencia”, el documento<br>de referencia sea un comprobante emitido antes del 01 de<br>diciembre del 2020 o se identifique como una Nota de Crédito<br>Financiera o Nota de Debito Financiera, definidas en la nota<br>9 “Códigos de Referencia a Utilizar”<br>▪Validación:  Se Verificará que el código sea válido en el<br>catálogo vigente publicado en el sitio web del BCCR, salvo en<br>las NC y ND que tengan código de notas de crédito<br>financieras (código 09 y 10 de la nota 9), en el apartado de<br>información de referencia. Adicionalmente, en el caso de<br>aplicarse exoneraciones (códigos 04), el código indicado por<br>el emisor deberá de encontrarse en la autorización emitida<br>por la Dirección General de Hacienda. Caso contrario se<br>rechazará elcomprobante.|1<br>1<br>1|1<br>2|2|4|



> **4** Rige a partir del 01/12/2020; a partir de la fecha indicada anteriormente dicho campo es “Obligatorio”. 

Página **26** de **99** 


<!-- página 27 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > CodigoComercial {0,5}|Código Comercial|Complex<br>Type||▪Tipo complejo para el código de un producto o servicio.<br>▪Se puede incluir un máximo de 5 repeticiones de códigos de<br>producto/servicio.<br>▪Este será un requisito obligatorio para las líneas de detalle<br>que utilicen uno de los códigos de producto/servicio de<br>“surtidos” que estén habilitados en el CAByS, entendidos<br>como la combinación de más de dos productos con diferentes<br>códigos de producto/servicio.<br>▪Validación:  Deberá incluir al menos 3 caracteres cuando se<br>utilice uno de los códigos CAByS habilitados para surtidos.<br>Caso contrario se rechazará el comprobante.|2<br>2<br>2|2<br>2|2|4|
|> > > Tipo|Tipo de Código de<br>producto/servicio|String|2|▪Ver nota 12. Es un campo fijo de dos posiciones<br>▪Será obligatorio para las líneas de detalle que utilicen uno de<br>los códigos de producto/servicio de “surtidos” que estén<br>habilitados en el CAByS.<br>▪En el caso de la inclusión de paquetes, surtidos o combos,<br>entendidos como la combinación de más de dos productos<br>con diferentes códigos de producto/servicio, se debe<br>seleccionar el código 03 “Código del producto asignado por el<br>fabricante – industriales o importadores” de la nota 12 e incluir<br>en el campo “código” el respectivo código “SKU”, GTIN o<br>equivalentes, con el que el paquete este identificado por el<br>fabricante – industria o importador. Estos códigos deben ser<br>verificables en los catálogos disponibles por el fabricante –<br>industria o importador.|1<br>1<br>1|1<br>1|1|4|
|> > > Codigo|Código|String|20|▪Será obligatorio para las líneas de detalle que utilicen uno de<br>los códigos de producto/servicio de “surtidos” que estén<br>habilitados en el CAByS.<br>▪Cuando se seleccione en el campo “Tipo de Código de<br>producto/servicio” el código 03 “Código del producto asignado<br>por el fabricante – industriales o importadores” de la nota 12,<br>se deberá incluir en el campo “código” el respectivo código<br>“SKU”, GTIN o equivalentes, con el que el paquete es<br>identificado por el fabricante – industria o importador. Estos<br>códigos deben ser verificables en los catálogos disponibles<br>por fabricante–industria o importador|1<br>1<br>1|1<br>1|1|4|
|> > Cantidad|Cantidad|Decimal|16,3|▪Es un número decimal compuesto por 13 enteros y 3<br>decimales.<br>▪Validación: Se deberá incluir un valor mayor a “cero”. Caso<br>contrario se rechazará el comprobante.|1<br>1<br>1|1<br>1|1|4|
|> > UnidadMedida|Unidad de Medida|String|15|▪Ver nota 15.<br>▪Validación: Se verificará el cumplimiento de la nota 15.|1<br>1<br>1|1<br>1|1|4|



Página **27** de **99** 


<!-- página 28 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|5> > TipoTransaccion|Tipo de Transacciones|String|2|▪Ver nota 22<br>▪Este campo se utilizará para identificar el tipo de transacción<br>que se realizará.<br>▪Validación:<br>Se<br>verificará<br>cuando<br>corresponda<br>el<br>cumplimiento de la nota 22.|2<br>2<br>2|4<br>2|2|4|
|> > UnidadMedidaComercial|Unidad de Medida<br>Comercial|String|20|▪Nodo utilizado para indicar una unidad de medida que nace<br>del propio giro comercial del establecimiento, no es una<br>cantidad estandarizada de una determinada magnitud física,<br>definida y adoptada por convención o por ley ejemplo “1<br>Tarima”|3<br>3<br>3|3<br>3|3|4|
|> > Detalle|Detalle de la mercancía<br>transferida o servicio<br>prestado|String|200|▪Es de carácter obligatorio.<br>▪Debe de detallarse el tipo de producto o servicio que se<br>brinde. En el caso del Recibo Electrónico de Pago se detalla<br>el pago al comprobante original, indicando al menos el<br>número de cuota.<br>▪Validación: Deberá contener mínimo 3 caracteres y un<br>máximo de 200.|1<br>1<br>1|1<br>1|1|1|
|6> > NumeroVINoSerie {1,1000}|Número de VIN o Serie<br>del medio de transporte.|String|17|▪Se convierte en carácter obligatorio, cuando el código<br>CAByS del producto que se esté comercializando pertenece<br>a un medio de transporte con esta numeración.<br>▪Se pueden utilizar la cantidad de repeticiones que se<br>requieran<br>▪Validación: Se verificará el código CAByS que corresponda<br>a medios de trasporte. Caso contrario se realizará la<br>advertencia correspondiente.|2<br>2<br>2|2<br>2|2|4|
|7> > RegistroMedicamento|Registro de<br>medicamento|String|100|▪Se convierte en carácter obligatorio, cuando el código<br>CAByS del producto que se esté comercializando pertenece<br>a un medicamento que posea registro sanitario.<br>▪Validación: Se verificará el código CAByS que corresponda<br>a medicamentos. Caso contrario se realizará la advertencia<br>correspondiente.|2<br>2<br>2|2<br>2|2|4|



> **5** Cuando se facturen bienes o servicios con tratamientos tributarios específicos según la necesidad de las partes se deberán usar los códigos relacionados a estos según corresponda. Es obligatorio su uso para la aplicación de condiciones especiales según el tipo de transacción en las declaraciones. 

> **6** Deberá de ser utilizado cuando se comercialicen Vehículos, Aeronaves o Embarcaciones indicando su número VIN, Numero de Serie o bien el consecutivo de fabricación. 

> **7** Deberá de ser utilizado cuando se comercialicen medicamentos con registro sanitario. 

Página **28** de **99** 


<!-- página 29 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > FormaFarmaceutica|Forma farmacéutica|String|3|▪ Se convierte en carácter obligatorio cuando se utilice un<br>código CAByS que corresponda a medicamento que posea<br>registro sanitario.<br>Ver nota 19<br>▪Este campo se utilizará para incluir el código de la forma<br>farmacéutica<br>▪Validación:<br>Se<br>verificará<br>cuando<br>corresponda<br>el<br>cumplimiento de la nota 19.|2<br>2<br>2|2<br>2|2|4|
|8> > DetalleSurtido|Detalle de productos del<br>surtido|Complex<br>Type||▪Es obligatorio en los casos señalados en la nota al pie<br>número 8, para las líneas de detalle que utilicen uno de los<br>códigos de producto de “surtidos” que estén habilitados en el<br>CAByS.<br>▪Tipo complejo que representa cada línea del detalle de los<br>componentes de un surtido, paquete o combinación de<br>productos. Se debe utilizar cuando en la línea de detalle se<br>está facturando un paquete, surtido o combo, entendido como<br>la combinación de más de dos productos con diferentes<br>códigos de producto.<br>▪No es obligatoria su visualización para la representación<br>gráfica.<br>▪Validación: En caso de utilizarse un código CAByS de<br>surtidos, en donde se combinen bienes con diferentes tarifas<br>del IVA este convierte de carácter obligatorio.|2<br>2<br>4|2<br>2|2|4|
|> > > LineaDetalleSurtido {1,20}|Línea de detalle de<br>surtido|Complex<br>Type||▪Tipo complejo que representa cada línea del detalle del<br>surtido, para lo cual se debe de indicar la composición de una<br>unidad del surtido, independientemente de la cantidad de<br>surtidos en la línea principal.|1<br>1<br>4|1<br>1|1|~~4~~|
|> > > >  CodigoCABYSSurtido|Código de Producto<br>/Servicio componente de<br>Surtido|String|13|▪Ver nota 17.<br>▪Validación:  Se Verificará que el código sea válido en el<br>catálogo vigente publicado en el sitio web del BCCR, salvo en<br>las NC y ND que tengan código de notas de crédito<br>financieras (código 08 y 09 de la nota 9), en el apartado de<br>información de referencia.|1<br>1<br>4|1<br>1|1|4|



> **8** Este nodo es de uso obligatorio cuando se facturan surtidos, combos o paquetes que contienen diferentes bienes sujetos a distintas tarifas del IVA o impuestos específicos. La conformación de surtidos, combos o paquetes que se facturan como tales y se detallan en este nodo se permite únicamente a fabricantes – industriales o importadores, en los demás casos, los elementos que conforman o están contenidos en los surtidos, combos o paquetes, deben especificarse en las líneas de detalle del comprobante. Estos surtidos, combos o paquetes deben tener asignado un código comercial específico (SKU, GTIN o equivalente) a efecto de permitir su identificación y trazabilidad. La facturación de surtidos, combos o paquetes que no cumplen con estas condiciones, los elementos que lo conforman se deben especificar en las líneas de detalle del comprobante, de manera que no procede la utilización del nodo. 

Página **29** de **99** 


<!-- página 30 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|||**Condic**|**ión del C**|**amp**|**o**||
|---|---|---|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**F**|**E**|**E**<br>**FEC**|**TE**|**NC**|**ND**|**REP**|
|> > > > CodigoComercialSurtido {0,5}|Código Comercial<br>Surtido|Complex<br>Type||▪Tipo complejo para el código de un producto o servicio.<br>▪Se puede incluir un máximo de 5 repeticiones de códigos de<br>producto/servicio. Es opcional|3|3|<br>4|3|2|2|4|
|> > > > > TipoSurtido|Tipo de Código de<br>producto / Servicio<br>componente de surtido|String|2|▪Ver nota 12.<br>▪Es un campo fijo de dos posiciones<br>▪Validación: Se verificará el cumplimiento de la nota 12.|1|1|<br>4|1|1|1|~~4~~|
|> > > > > CodigoSurtido|Código componente de<br>surtido|String|20|▪Campo que se utiliza internamente por el emisor según la<br>necesidad de su negocio.|1|1|<br>4|1|1|1|~~4~~|
|> > > > CantidadSurtido|Cantidad componente<br>de surtido|Decimal|16,3|▪Es un número decimal compuesto por 13 enteros y 3<br>decimales.<br>▪Validación: Se deberá incluir un valor mayor a “cero”. Caso<br>contrario se rechazará el comprobante.|1|1|<br>4|1|1|1|4|
|> > > > UnidadMedidaSurtido|Unidad de Medida<br>componente de surtido|String|15|▪Ver nota 15.<br>▪Validación: Se verificará el cumplimiento de la nota 15.|1|1|<br>4|1|1|1|4|
|> > > > UnidadMedidaComercialSurtido|Unidad de Medida<br>Comercial componente<br>de surtido|String|20|▪Nodo utilizado para indicar una unidad de medida que nace<br>del propio giro comercial del establecimiento, no es una<br>cantidad estandarizada de una determinada magnitud física,<br>definida y adoptada por convención o por ley ejemplo: “1<br>Tarima”|3|3|<br>4|3|2|2|4|
|> > > > DetalleSurtido|Detalle de la mercancía<br>transferida o servicio<br>prestado incluido en el<br>surtido|String|200|▪Es de carácter obligatorio.<br>▪Debe de detallarse el tipo de producto o servicio que se<br>brinde.<br>▪Validación: Deberá contener mínimo 3 caracteres y un<br>máximo de 200.|1|1|<br>4|1|1|1|~~4~~|
|> > > > PrecioUnitarioSurtido|Precio unitario<br>componente de surtido|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Validación: Se deberá incluir un valor mayor a “cero”.|1|1|<br>4|1|1|1|4|
|> > > > MontoTotalSurtido|Monto total componente<br>surtido|Decimal|18,5|▪Se obtiene de la multiplicación del campo “Cantidad<br>componente de surtido” por el campo “Precio unitario<br>componente de surtido”.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.|1|1|<br>4|1|1|1|4|
|> > > > DescuentoSurtido {0,5}|Descuento Surtido|Complex<br>Type||▪Tipo complejo descuento.<br>▪Se puede incluir un máximo de 5 repeticiones de<br>descuentos, cada descuento adicional se calcula sobre la<br>base menos el descuento anterior.|3|3|<br>4|3|2|2|4|



Página **30** de **99** 


<!-- página 31 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > > > > MontoDescuentoSurtido|Monto de descuentos<br>concedidos al<br>componente de surtido|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se indique<br>un descuento, regalía o bonificación en el campo “Código del<br>descuento de componente del surtido”<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Validación: Se deberá incluir un valor igual o menor al del<br>“Monto total componente surtido”.|1<br>1<br>4|1<br>1|1|~~4~~|
|> > > > > CodigoDescuentoSurtido|Código del descuento<br>del componente de<br>surtido|String|2|▪Ver Nota 20. Este campo será de condición obligatoria,<br>cuando se incluya información en el campo “Monto de<br>descuentos concedidos al componente de surtido”<br>▪Validación: Se verificará el cumplimiento de la nota 20.|1<br>1<br>4|1<br>1|1|~~4~~|
|> > > > > DescuentoSurtidoOtros|Naturaleza del<br>descuento de<br>componente del surtido|String|80|▪Este campo será de condición obligatoria, cuando se utilice<br>el código 99 de la Nota 20<br>▪Validación: En caso de utilizarse el código 99, se verificará<br>que este campo se encuentre en el comprobante, caso<br>contrario se rechazará. Además, deberá contener mínimo 3<br>caracteres y un máximo de 80.|2<br>2<br>4|2<br>2|2|4|
|> > > > SubTotalSurtido|Subtotal componente<br>del surtido|Decimal|18,5|▪Se obtiene de la resta del campo “Monto total componente<br>surtido” menos “Monto de descuentos concedidos al<br>componente de surtido”.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.|1<br>1<br>4|1<br>1|1|4|
|> > > > IVACobradoFabricaSurtido|IVA cobrado a nivel de<br>fábrica componente<br>surtido|String|2|▪Ver nota 21<br>▪En este campo se indicará si el Impuesto al Valor Agregado<br>fue cobrado a nivel de fábrica, por lo que deberá ser utilizado<br>únicamente por los obligados tributarios a realizar el pago de<br>esta forma.<br>▪Se convierte en obligatorio cuando el IVA se cobra o se<br>cobró a nivel de fábrica.<br>▪Al hacer uso del presente campo el producto se entenderá<br>exento para el código 02, por lo cual deberá llenar en el<br>subnodo de impuestos para el cálculo del IVA, el código 10<br>de tarifa exenta.<br> ▪Para el código 01 el emisor puede separar los impuestos<br>que está cobrando en la fábrica.|2<br>4<br>4|2<br>2|2|4|
|> > > > BaseImponibleSurtido|Base imponible para<br>componente de surtido|Decimal|18,5|▪Este campo será de condición obligatoria, cuando el<br>producto este gravado con algún impuesto. Se obtiene de la<br>suma entre el campo “Subtotal componente del surtido”, más<br>el impuesto selectivo de consumo (02), el Impuesto específico<br>de Bebidas Alcohólicas (04) y el Impuesto Específico sobre|1<br>4<br>4|1<br>1|1|4|



Página **31** de **99** 


<!-- página 32 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||las bebidas envasadas sin contenido alcohólico y jabones de<br>tocador (05), cuando corresponda.<br>▪Este campo se podrá editar cuando se seleccione en el<br>campo “IVA cobrado a nivel de fábrica” el Código 01 o en el<br>campo de “Código del impuesto” el código 07.<br>▪Validación: En caso de utilizarse el código 01, en el campo<br>de IVA cobrado a nivel de fábrica, se verificará que este<br>campo se encuentre en el comprobante, caso contrario se<br>rechazará. Además, se deberá incluir un valor mayor a “cero”.|||||
|> > > > ImpuestoSurtido {1,1000}|Impuesto Surtido|Complex<br>Type||▪Tipo complejo con el detalle del impuesto.<br>▪Este campo será de condición obligatoria en todos los<br>comprobantes.<br>▪Se pueden utilizar para una misma línea la cantidad de<br>códigos de impuestos que se requieran para cada producto.|1<br>1<br>4|1<br>1|1|4|
|> > > > > CodigoImpuestoSurtido|Código del impuesto<br>para componente de<br>surtido|String|2|▪Ver nota 8. Es un campo fijo de dos posiciones.<br>▪Al utilizar el código de Naturaleza del Descuento 01<br>correspondiente a “Regalías” o 03 de “Bonificaciones” y el<br>código de impuesto 01, se debe utilizar para el cálculo del<br>impuesto el campo denominado “Monto total componente de<br>surtido” y la “Tarifa del Impuesto al Valor Agregado para<br>componente de surtido”<br>▪Validación: Se verificará el cumplimiento de la nota 8.|1<br>1<br>4|1<br>1|1|4|
|> > > > > CodigoImpuestoOTROSurtido|Código del impuesto<br>OTRO para componente<br>de surtido|String|100|Será obligatorio en caso de utilizar el código 99 de “Otros” de<br>la nota 8. Se debe describir puntualmente el impuesto<br>utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2<br>2<br>4|2<br>2|2|4|
|> > > > > CodigoTarifaIVASurtido|Código de la tarifa del<br>Impuesto al Valor<br>Agregado para<br>componente de surtido|String|2|▪Ver nota 8.1. Es un campo fijo de dos posiciones.<br>▪Se convierte en obligatorio cuando se usa el código 01 de<br>impuestos de surtido<br>▪Validación: Se verificará el cumplimiento de nota 8.1. cuando<br>se utilice el código 01 de campo código del impuesto.|2<br>2<br>4|2<br>2|2|4|
|> > > > > TarifaSurtido|Tarifa del Impuesto para<br>componente de surtido|Decimal|4,2|▪Este campo es de condición obligatoria, cuando el<br>componente este gravado**con alguna**tarifa de impuesto,<br>según corresponda. Debe de expresarse el porcentaje como<br>número entero (Ejemplo: la tarifa del 13% se debe de reflejar|2<br>2<br>4|2<br>2|2|4|



Página **32** de **99** 


<!-- página 33 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||como 13, la tarifa del 1% como 1, o bien la tarifa del 0.5%<br>como 0.5).<br>▪Para Cálculo del IVA, Ver nota 8.1<br>▪Para Cálculo del Impuesto Selectivo de Consumo código 02<br>de la nota 8, la tarifa será editable, según la normativa<br>correspondiente.<br>▪Para Cálculo de “otros impuestos” código 99, la tarifa será<br>editable, según la normativa correspondiente.<br>▪Validación: Cuando se utilice el Código de impuesto 01 la<br>tarifa del impuesto debe de coincidir con el correspondiente<br>código de impuesto IVA. Si se utiliza código de impuesto 02<br>o 99 debe de incluirse el porcentaje como un número entero.|||||
|> > > > > DatosImpuestoEspecificoSurtido|Datos para Impuestos<br>Específicos para<br>componente de surtido|Complex<br>Type||▪Tipo complejo con el detalle para calcular impuestos<br>específicos no tarifarios.<br>▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 04, 05, 06 de la nota 8 y agrupará los<br>campos requeridos para el cálculo de estos impuestos<br>▪Validación: En caso de utilizarse el código 04,05,06 de la<br>nota 8, se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|2<br>4<br>4|2<br>2|2|4|
|> > > > > > CantidadUnidadMedidaSurtido|Cantidad de la unidad de<br>medida a utilizar para<br>componente de surtido|Decimal|7,2|▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 04, 05 y 06 de la nota 8.<br>▪Validación: En caso de utilizarse el código 04,05,06 de la<br>nota 8, se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|1<br>4<br>4|1<br>1|1|4|
|> > > > > > PorcentajeSurtido|Porcentaje en<br>componente de surtido|Decimal|4,2|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 04 de la nota 8. Debe de expresarse el<br>porcentaje como número entero (Ejemplo: la tarifa del 13% se<br>debe de reflejar como 13, la tarifa del 1% como 1, o bien la<br>tarifa del 0.5% como 0.5).<br>▪Validación: En caso de utilizarse el código 04 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|2<br>4<br>4|2<br>2|2|4|
|> > > > > > ProporcionSurtido|Proporción en<br>componente de surtido|Decimal|10,5|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 04 de la nota 8<br>▪Este campo se obtiene de multiplicar la “Cantidad de la<br>unidad de medida a utilizar” por el “Porcentaje”<br>▪Validación: En caso de utilizarse el código 04 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|2<br>4<br>4|2<br>2|2|4|



Página **33** de **99** 


<!-- página 34 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Campo**|||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > > > > > VolumenUnidadConsumoSurtido|Volumen por Unidad de<br>Consumo componente<br>de surtido|Decimal|7,2|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 05 de la nota 8.<br>▪Validación: En caso de utilizarse el código 05 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|2<br>4<br>4|2<br>2|2|4|
|> > > > > > ImpuestoUnidadSurtido|Impuesto por Unidad<br>componente de surtido|Decimal|18,5|▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 04, 05 y 06 de la nota 8.<br>▪Validación: En caso de utilizarse el código 04,05,06 de la<br>nota 8, se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|1<br>4<br>4|1<br>1|1|4|
|> > > > >  MontoImpuestoSurtido|Monto del impuesto para<br>componente de surtido|Decimal|18,5|▪Este campo será de condición obligatoria, cuando el<br>componente este gravado con algún impuesto. Es un número<br>decimal compuesto por 13 enteros y 5 decimales.<br>▪**Cálculo del IVA:**<br>Se obtiene de la multiplicación del campo “Tarifa del Impuesto<br>al Valor Agregado para componente de surtido” por el campo<br>por “Base Imponible del surtido”.<br>▪**Casos especiales para el cálculo del IVA:**<br>Al utilizar el código de Naturaleza del Descuento 01<br>correspondiente a “Regalías” o 03 de “Bonificaciones” y el<br>código de impuesto 01, se debe utilizar para el cálculo del<br>impuesto el campo denominado “Monto total componente<br>surtido” y la “Tarifa del Impuesto al Valor Agregado para<br>componente de surtido”.<br>En caso de utilizar el campo “Base Imponible para<br>componente de Surtido”, este campo se obtiene de la<br>multiplicación “Base Imponible para componente de Surtido”<br>por la “Tarifa del Impuesto al Valor Agregado para<br>componente de surtido”.<br>▪**Cálculo Impuesto Selectivo de Consumo:**<br>Se debe calcular conforme a la norma que regule este<br>impuesto indicándose el monto correspondiente para el<br>componente del surtido”.<br>▪**Calculo Impuesto específico a las Bebidas Alcohólicas**<br>Se obtiene de la multiplicación del campo “Cantidad<br>componente de surtido” por el campo “Proporción en<br>componente de surtido” por “Impuesto por Unidad<br>componente de surtido”.|1<br>1<br>4|1<br>1|1|4|



Página **34** de **99** 


<!-- página 35 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪**Impuesto Específico sobre las bebidas envasadas sin**<br>**contenido alcohólico y jabones de tocador**<br>Para el caso de las bebidas, se obtiene de la multiplicación<br>del campo “Cantidad componente de surtido” por el campo<br>“Cantidad de la unidad de medida a utilizar para componente<br>de surtido” multiplicado por el resultado de dividir el campo<br>“Impuesto por Unidad componente de surtido” entre el campo<br>“Volumen por Unidad de Consumo componente de surtido”.<br>Para el caso del jabón de tocador, se obtiene de la<br>multiplicación del campo “Cantidad componente de surtido”<br>por el campo “Volumen por Unidad de Consumo componente<br>de surtido” por “Impuesto por Unidad componente de surtido”.<br>▪**Impuesto a los productos de Tabaco**<br>Se obtiene de la multiplicación del campo “Cantidad<br>componente de surtido” por el campo “Cantidad de la unidad<br>de medida a utilizar para componente de surtido” por<br>“Impuesto por Unidad componente de surtido”.|||||
|> > PrecioUnitario|Precio unitario|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Validación: Se deberá incluir un valor mayor a “cero”. Caso<br>contrario se rechazará el comprobante, excepto cuando se<br>utilice el nodo de desglose de surtidos y este incluya regalías<br>o bonificaciones.|1<br>1<br>1|1<br>1|1|4|
|> > MontoTotal|Monto total|Decimal|18,5|▪Se obtiene de la multiplicación del campo “cantidad” por el<br>campo “precio unitario”.<br>▪En el caso de Recibo electrónico de Pago se debe incluir el<br>monto a pagar sobre el bien o servicio originalmente<br>facturado sin incluir impuestos.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.|1<br>1<br>1|1<br>1|1|1|
|||||▪Tipo complejo descuento.<br>Se puede incluir un máximo de 5 repeticiones de descuentos,<br>cada descuento adicional se calcula sobre la base menos el|||||
|> > Descuento {0,5}|Descuento|Complex<br>Type||descuento anterior.<br>▪Validación: En caso de notas de crédito y notas de débito<br>cuando en el apartado de información de referencia, tengan<br>código 09 o 10 de la nota 09 correspondientes a las<br>denominadas“Financieras”no se requerirá este nodo.|3<br>3<br>3|3<br>2|2|4|
|> > > MontoDescuento|Monto de descuentos<br>concedidos|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se indique<br>un descuento, en el campo “Código del descuento”.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.|1<br>1<br>1|1<br>1|1|~~4~~|



Página **35** de **99** 


<!-- página 36 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪Validación: Se deberá de incluir un valor igual o menor al del<br>Monto total. Caso contrario se rechazará el comprobante.|||||
|> > > CodigoDescuento|Código del descuento|String|2|▪Ver Nota 20.<br>▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “monto de descuentos concedidos”<br>▪Validación: Se verificará el cumplimiento de la nota 20.|1<br>1<br>1|1<br>1|1|~~4~~|
|> > > CodigoDescuentoOTRO|Código del descuento<br>OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 20. Se debe describir puntualmente el descuento<br>utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2<br>2<br>2|2<br>2|2|~~4~~|
|> > > NaturalezaDescuento|Naturaleza del<br>descuento|String|80|▪Este campo será de condición obligatoria, cuando se utilice<br>el código 99 de la Nota 20.<br>▪Validación: En caso de utilizarse el código 99, se verificará<br>que este campo se encuentre en el comprobante, caso<br>contrario se rechazará. Además, deberá contener mínimo 3<br>caracteres y un máximo de 80.|2<br>2<br>2|2<br>2|2|4|
|> > SubTotal|Subtotal|Decimal|18,5|▪Se obtiene de la resta del campo “monto total” menos “monto<br>de descuento concedido”.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪En caso del Recibo Electrónico de Pago este campo será<br>editable y corresponderá al monto del pago a registrar para el<br>cálculo del IVA respectivo.<br>▪En el caso de utilizar el nodo “Detalle de productos del<br>surtido, paquetes o combos”, este campo se calcula con la<br>sumatoria de los montos de subtotal individuales de las líneas<br>de detalle del surtido que se deben incluir en estos casos, en<br>caso de contar con más de una unidad de surtido dicho monto<br>se debe de multiplicar por la cantidad de la línea principal.|1<br>1<br>1|1<br>1|1|1|
|> >  IVACobradoFabrica|IVA cobrado a nivel de<br>fábrica|String|2|▪Ver nota 21.<br>▪En este campo se indicará si el Impuesto al Valor Agregado<br>fue cobrado a nivel de fábrica, por lo que deberá ser utilizado<br>únicamente por los obligados tributarios a realizar el pago de<br>esta forma.<br>▪Se convierte en obligatorio cuando el IVA se cobra o se<br>cobró a nivel de fábrica.|2<br>4<br>4|2<br>2|2|4|



Página **36** de **99** 


<!-- página 37 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Campo**|||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪Al hacer uso del presente campo el producto se entenderá<br>exento para el código 02, por lo cual deberá llenar en el<br>subnodo de impuestos para el cálculo del IVA, el código 10<br>de tarifa exenta.<br> ▪Para el código 01 el emisor puede separar los impuestos<br>que está cobrando en la fábrica.|||||
|> > BaseImponible|Base imponible|Decimal|18,5|▪Este campo será de condición obligatoria, cuando el<br>producto/ servicio este gravado con algún impuesto. Se<br>obtiene de la suma entre el campo “Subtotal”, más el<br>impuesto selectivo de consumo (02), el Impuesto específico<br>de Bebidas Alcohólicas (04), el Impuesto Específico sobre las<br>bebidas envasadas sin contenido alcohólico y jabones de<br>tocador (05) y el impuesto al cemento (12), cuando<br>corresponda.<br>▪Este campo se podrá editar cuando se seleccione en el<br>campo “IVA cobrado a nivel de fábrica” el Código 01 o en el<br>campo de “Código del impuesto” el código 07.<br>▪Validación: En caso de utilizarse el código 01, en el campo<br>de IVA cobrado a nivel de fábrica, se verificará que este<br>campo se encuentre en el comprobante, y deberá incluirse un<br>valor mayor a “cero”.  Caso contrario se rechazará.|1<br>4<br>1|1<br>1|1|4|
|> > Impuesto {1,1000}|Impuesto|Complex<br>Type||▪Tipo complejo con el detalle del impuesto. Este campo será<br>de condición obligatoria en todos los comprobantes.<br>▪Se pueden utilizar para una misma línea la cantidad de<br>códigos de impuestos que se requieran para cada producto.<br>▪En el “Recibo Electrónico de Pago” se volverá obligatorio,<br>cuando la condición de la venta sea códigos “08” y “10” de la<br>nota“5”.|1<br>1<br>1|1<br>1|1|2|
|> > > Codigo|Código del impuesto|String|2|▪Ver nota 8. Es un campo fijo de dos posiciones.<br>▪Al utilizar el código de Naturaleza del Descuento 01<br>correspondiente a “Regalías” o 03 de “Bonificaciones” y el<br>código de impuesto 01, se debe utilizar para el cálculo del<br>impuesto el campo denominado “Monto Total” y la tarifa.<br>▪Al utilizar el código 07 se debe de utilizar para el cálculo del<br>impuesto el campo denominado “base imponible“ editado y la<br>tarifa.<br>▪Al utilizar el código 08, se debe utilizar para el cálculo de<br>factor del IVA por el subtotal.<br>▪Validación: Se verificará el cumplimiento de la nota 8.|1<br>1<br>1|1<br>1|1|1|



Página **37** de **99** 


<!-- página 38 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Campo**|||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > >  CodigoImpuestoOTRO|Código de impuesto<br>OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 8. Se debe describir puntualmente el impuesto<br>utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2<br>2<br>2|2<br>2|2|2|
|> > > CodigoTarifaIVA|Código de la tarifa del<br>Impuesto al Valor<br>Agregado|String|2|▪Ver nota 8.1. Es un campo fijo de dos posiciones.<br>▪Se convierte en obligatorio para los Códigos 01, 07. de la<br>nota 8.<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, ya que el impuesto se calcula como la suma de los<br>montos de impuestos individuales de las líneas de detalle de<br>los componentes del surtido que se deben incluir en estos<br>casos. La eventual validación de la consistencia de los<br>impuestos calculados y aplicación de tarifas se hará sobre las<br>líneas individuales de detalle.<br>▪Validación: Se verificará el cumplimiento de nota 8.1. cuando<br>se utilice el código 01 y 07 de campo código del impuesto.<br>Con la excepción cuando se utilicen códigos CABYS de<br>surtido.|2<br>2<br>2|2<br>2|2|2|
|||||▪Este campo es de condición obligatoria, cuando el<br>producto/servicio este gravado con alguna tarifa de impuesto,<br>según corresponda. Debe de expresarse el porcentaje como<br>número entero (Ejemplo: la tarifa del 13% se debe de reflejar<br>como 13, la tarifa del 1% como 1, o bien la tarifa del 0.5%<br>como 0.5).<br>▪Para Cálculo del IVA, Ver nota 8.1<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, ya que el impuesto se calcula como la suma de los|||||
|> > > Tarifa|Tarifa del impuesto|Decimal|4,2|montos de impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos casos.<br>▪La eventual validación de la consistencia de los impuestos<br>calculados y aplicación de tarifas se hará sobre las líneas<br>individuales de detalle.<br>▪Para Cálculo del Impuesto Selectivo de Consumo código 02<br>de la nota 8, la tarifa será editable, según la normativa<br>correspondiente.<br>▪Para Cálculo del Impuesto al Cemento código 12 de la nota<br>8, la tarifa será del 5%.<br>▪Para Cálculo de “otros impuestos” código 99, la tarifa será<br>editable, según la normativa correspondientes|2<br>2<br>2|2<br>2|2|2|



Página **38** de **99** 


<!-- página 39 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**<br> <br> <br>|**ión del Camp**<br> <br>|**o**<br>||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪Validación: Cuando se utilice el código de impuesto 01 la<br>tarifa del impuesto debe de coincidir con el correspondiente<br>código de impuesto IVA, caso contrario se rechazará. Si se<br>utiliza código de impuesto 02 o 99 debe de incluirse el<br>porcentaje como un número entero. Con la excepción cuando<br>se utilicen códigos CABYS de surtido.|||||
|> > > FactorCalculoIVA|Factor para Calculo IVA|Decimal|5,4|▪Este campo es de condición obligatoria, cuando el<br>producto/servicio posea un factor para su cálculo.<br>▪Cuando en el código de impuesto se defina IVA Bienes<br>Usados se deberá utilizar este campo con el factor<br>establecido por el Ministerio de Hacienda.<br>▪Debe expresarse en formato decimal.<br>▪Validación: En caso de utilizar el código 08 de la nota 08, se<br>verificará que este campo se encuentre en el comprobante,<br>caso contario se rechazará|2<br>2<br>2|2<br>2|2|2|
|9> > > DatosImpuestoEspecifico|Datos para Impuestos<br>Específicos|Complex<br>Type||▪Tipo complejo con el detalle para calcular impuestos<br>específicos no tarifarios.<br>▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 03, 04, 05, 06 de la nota 8 y agrupará<br>los campos requeridos para el cálculo de estos impuestos<br>▪Validación: En caso de utilizarse el código 03,04,05,06 de la<br>nota 8, se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará.|2<br>4<br>4|2<br>2|2|4|
|10> > > > CantidadUnidadMedida|Cantidad de la unidad<br>de medida a utilizar|Decimal|7,2|▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 03, 04, 05 y 06 de la nota 8<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, para los códigos de impuesto 04, 05, 06 de la nota 8,<br>ya que el impuesto se calcula como la suma de los montos de<br>impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos casos.<br>La eventual validacióndela consistencia delosimpuestos|1<br>4<br>4|1<br>1|1|4|



> **9** Este nodo se utilizará exclusivamente para el cálculo de los impuestos específicos siguientes: Impuesto a los combustibles (código 03), Impuesto de Bebidas Alcohólicas (código 04), Impuesto Específico sobre las bebidas envasadas sin contenido alcohólico y jabones de tocador (código 05) e Impuesto a los Productos de Tabaco (código 06) 

> **10** Este campo corresponderá a lo siguiente según el tipo de impuesto: código 03: Cantidad de Litros de combustible, códigos 04 y 05: Cantidad de mililitros del envase a vender. 

Página **39** de **99** 


<!-- página 40 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**<br> <br> <br>|**ión del Camp**<br> <br>|**o**<br>||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||calculados y aplicación de tarifas se hará sobre las líneas<br>individuales de detalle.<br>▪Validación: En caso de utilizarse el código 03,04,05,06 de la<br>nota 8, se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará. Con la excepción<br>cuando se utilicen códigos CAByS de surtido.|||||
|11> > > > Porcentaje|Porcentaje|Decimal|4,2|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 04 de la nota 8.<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, para el código de impuesto 04, de la nota 8, ya que el<br>impuesto se calcula como la suma de los montos de<br>impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos<br>casos. La eventual validación de la consistencia de los<br>impuestos calculados y aplicación de tarifas se hará sobre las<br>líneas individuales de detalle.<br>▪Debe de expresarse el porcentaje como número entero<br>(Ejemplo: la tarifa del 13% se debe de reflejar como 13, la<br>tarifa del 1% como 1, o bien la tarifa del 0.5% como 0.5).<br>▪Validación: En caso de utilizarse el código 04 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará. Con la excepción<br>cuando se utilicen códigos CAByS de surtido.|2<br>4<br>4|2<br>2|2|4|
|12> > > > Proporcion|Proporción|Decimal|10,5|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 04 de la nota 8<br>▪Este campo se obtiene de multiplicar la “Cantidad de la<br>unidad de medida a utilizar” por el “Porcentaje”<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, para el código de impuesto 04, de la nota 8, ya que el<br>impuesto se calcula como la suma de los montos de<br>impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos casos.<br>La eventual validación de la consistencia de los impuestos|2<br>4<br>4|2<br>2|2|4|



> **11** Este campo corresponderá a lo siguiente para el tipo de impuesto código 04: porcentaje de alcohol por volumen de la bebida. 

> **12** Este es un campo de cálculo, que en el tipo de impuesto código 04: Es la cantidad de mililitros de alcohol absoluto que se calcula multiplicando los campos del porcentaje de alcohol por volumen por la cantidad de mililitros por cada tipo de bebida. 

Página **40** de **99** 


<!-- página 41 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**<br> <br> <br>|**ión del Camp**<br> <br>|**o**<br>||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||calculados y aplicación de tarifas se hará sobre las líneas<br>individuales de detalle<br>▪Validación: En caso de utilizarse el código 04 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará. Con la excepción<br>cuando se utilicen códigos CAByS de surtido.|||||
|13> > > > VolumenUnidadConsumo|Volumen por Unidad de<br>Consumo|Decimal|7,2|▪Este campo es de condición obligatoria, cuando se utilice el<br>código de impuesto 05 de la nota 8<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, para el código de impuesto 05, de la nota 8, ya que el<br>impuesto se calcula como la suma de los montos de<br>impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos casos.<br>La eventual validación de la consistencia de los impuestos<br>calculados y aplicación de tarifas se hará sobre las líneas<br>individuales de detalle<br>▪Validación: En caso de utilizarse el código 05 de la nota 8,<br>se verificará que este campo se encuentre en el<br>comprobante, caso contrario se rechazará. Con la excepción<br>cuando se utilicen códigos CAByS de surtido.|2<br>4<br>4|2<br>2|2|4|
|14> > > > ImpuestoUnidad|Impuesto por Unidad|Decimal|18,5|▪Este campo es de condición obligatoria, cuando se utilicen<br>los códigos de impuesto 03, 04, 05 y 06 de la nota 8<br>▪En el caso que se utilice el nodo “Detalle de productos del<br>surtido, paquetes o combos”, no se deberá utilizar este<br>campo, para los códigos de impuesto 04, 05, 06 de la nota 8,<br>ya que el impuesto se calcula como la suma de los montos de<br>impuestos individuales de las líneas de detalle de<br>componentes del surtido que se deben incluir en estos casos.<br>La eventual validación de la consistencia de los impuestos<br>calculados y aplicación de tarifas se hará sobre las líneas<br>individuales de detalle.<br>▪Validación: En caso de utilizarse el código 03,04,05,06 de la<br>nota 8, severificará que este campo se encuentre enel|1<br>4<br>4|1<br>1|1|4|



> **13** Este campo corresponderá a lo siguiente en el tipo de impuesto código 05: Volumen de Referencia en Mililitros o volumen en gramos de jabón de tocador a vender. De acuerdo con el artículo 9 de la Ley número 8114 de fecha 4 de julio de 2001, denominada _"Ley de Simplificación y Eficiencia Tributarias"_ y sus reformas. 

> **14** En este campo se indicará el monto del impuesto por unidad, según el tipo de impuesto específico, códigos 03, 04, 05 o 06, según corresponda de acuerdo con la normativa que regule cada uno de estos. 

Página **41** de **99** 


<!-- página 42 -->

||**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Campo**|||
|---|---|---|---|---|---|---|---|---|---|
|||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
||||||comprobante, caso contrario se rechazará. Con la excepción<br>cuando se utilicen códigos CAByS de surtido.|||||
||||||▪Este campo será de condición obligatoria, cuando el<br>producto/servicio este gravado con algún impuesto. Es un<br>número decimal compuesto por 13 enteros y 5 decimales.<br>▪**Cálculo del IVA:**<br>Se obtiene de la multiplicación del campo “tarifa del impuesto”<br>por “Base Imponible”.<br>▪**Casos especiales para el cálculo del IVA:**<br>Cuando se utilice el código 10 de tarifa exenta, se deberá de<br>indicar “0” en este campo.<br>Al utilizar el código de Naturaleza del Descuento 01<br>correspondiente a “Regalías” o 03 de “Bonificaciones” y el<br>código de impuesto 01, se debe utilizar para el cálculo del<br>impuesto el campo denominado “Monto Total” y la “Tarifa”.|||||
|> > > Monto||Monto del impuesto|Decimal|18,5|En caso de utilizar el factor establecido para el régimen de<br>bienes usados, este campo se obtiene de la multiplicación del<br>factor por el subtotal.|1<br>1<br>1|1<br>1|1|1|
||||||En caso de requerir editarse el campo “Base Imponible”, este<br>campo se obtiene de la multiplicación “Base Imponible” por la<br>tarifa, utilizando el código de impuesto 07 de la nota 8.<br>Base Imponible del surtido En el caso de utilizar el nodo<br>“Detalle de productos del surtido, paquetes o combos”, este<br>campo se calcula como la sumatoria de los montos de IVA<br>individuales de las líneas de detalle del surtido que se deben<br>incluir en estos casos, en caso de contar con más de una<br>unidad de surtido dicho monto se debe de multiplicar por la<br>cantidad de la línea principal.<br>En el Recibo Electrónico de Pago, se obtiene de la<br>multiplicación del campo “tarifa del impuesto” por “Subtotal”.|||||



Página **42** de **99** 


<!-- página 43 -->

|**Etiqueta**<br>**Nombre**|**Tipo**|**Tamaño**<br>**Descripción**|**FE**|**Condic**<br>**FEE**<br>**FEC**|**ión del**<br>**TE**|**Campo**<br>**NC**|<br>**ND**|**REP**|
|---|---|---|---|---|---|---|---|---|
|||▪**Cálculo Impuesto Selectivo de Consumo:**<br>Se debe calcular conforme a la norma que regule este<br>impuesto indicándose el monto correspondiente.<br>En el caso de utilizar el nodo “Detalle de productos del surtido,<br>paquetes o combos”, este campo se calcula como la<br>sumatoria de los montos del Impuesto Selectivo de Consumo<br>individuales de las líneas de detalle del surtido que se deben<br>incluir en estos casos, en caso de contar con más de una<br>unidad de surtido dicho monto se debe de multiplicar por la<br>cantidad de la línea principal.<br>▪**Cálculo Impuesto Único a los Combustibles**<br>Se obtiene de la multiplicación del campo “Cantidad de la<br>unidad de medida a utilizar” por el campo “Impuesto por<br>Unidad”<br>▪**Calculo Impuesto específico a las Bebidas Alcohólicas**<br>Se obtiene de la multiplicación del campo “Cantidad” por el<br>campo “Proporción” por “Impuesto por Unidad”<br>En el caso de utilizar el nodo “Detalle de productos del surtido,<br>paquetes o combos”, este campo se calcula como la<br>sumatoria de los montos del Impuesto Específico a las<br>Bebidas Alcohólicas individuales de las líneas de detalle del<br>surtido que se deben incluir en estos casos, en caso de contar<br>con más de una unidad de surtido dicho monto se debe de<br>multiplicar por la cantidad de la línea principal<br>▪**Cálculo del Impuesto Específico sobre las bebidas**<br>**envasadas sin contenido alcohólico y jabones de tocador**<br>Para el caso de las bebidas, se obtiene de la multiplicación<br>del campo “Cantidad” por el campo “Cantidad de la unidad de<br>medida a utilizar” multiplicado por el resultado de dividir el<br>campo “Impuesto por Unidad” entre el campo “Volumen por<br>Unidad de Consumo”<br>Para el caso del jabón de tocador, se obtiene de la<br>multiplicación del campo “Cantidad” por el campo “Volumen<br>por Unidad de Consumo” por “Impuesto por Unidad”<br>En el caso de utilizar el nodo “Detalle de productos del surtido,<br>paquetes o combos”, este campo se calcula como la<br>sumatoria de los montos de los Impuestos Específicos sobre<br>las bebidas envasadas sin contenido alcohólico o jabones de<br>tocador individuales de las líneas de detalle del surtido que se<br>deben incluir en estos casos. En caso de contar con más de|||||||



Página **43** de **99** 


<!-- página 44 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||una unidad de surtido dicho monto se debe de multiplicar por<br>la cantidad de la línea principal<br>▪**Cálculo del Impuesto a los productos de Tabaco**<br>Se obtiene de la multiplicación del campo “Cantidad” por el<br>campo “Cantidad de la unidad de medida a utilizar” por<br>“Impuesto por Unidad”<br>En el caso de utilizar el nodo “Detalle de productos del surtido,<br>paquetes o combos”, este campo se calcula como la<br>sumatoria de los montos del Impuesto a los productos de<br>tabaco individuales de las líneas de detalle del surtido que se<br>deben incluir en estos casos, en caso de contar con más de<br>una unidad de surtido dicho monto se debe de multiplicar por<br>la cantidad de la línea principal<br>▪**Impuesto al Cemento**<br>Se obtiene de la multiplicación del campo “tarifa del impuesto”<br>por el campo “subtotal”, entendiéndose este como el precio<br>neto de la venta.|||||
|> > > MontoExportacion|Monto de impuesto de<br>exportación.|Decimal|18,5|▪Uso exclusivo para exportación de mercancías que apliquen<br>impuestos especiales.<br>▪También podrá ser utilizado en las notas de crédito y débito<br>según corresponda.<br>▪Cuando se utilicen CAByS de servicios no se verificará.|4<br>2<br>4|4<br>2|2|4|
|> > > Exoneracion|Información de<br>exoneración|Complex<br>Type||▪Tipo<br>complejo<br>con<br>detalles<br>de<br>la<br>exoneración.<br>Este campo será de condición obligatoria cuando la venta<br>tenga alguna exoneración.|2<br>4<br>2|2<br>2|2|4|
|> > > > TipoDocumentoEX1|Tipo de documento de<br>exoneración o de<br>autorización.|String|2|▪Es<br>un<br>campo<br>fijo<br>de<br>dos<br>posiciones<br>Ver nota 10.1 y 7.<br>▪Validación: Se verificará el cumplimiento de la nota 10.1|1<br>4<br>1|1<br>1|1|4|
|> > > > TipoDocumentoOTRO|Tipo de documento de<br>exoneración o de<br>autorización OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 10.1. Se debe describir puntualmente el tipo de<br>documento o autorización utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2<br>4<br>2|2<br>2|2|4|
|> > > > NumeroDocumento|Número de documento<br>de exoneración o de<br>autorización|String|40|▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “Tipo de documento de exoneración<br>o de autorización”<br>▪Debe de indicarse tal y como se encuentra en el documento<br>otorgado por la institución incluyendo los guiones.<br>▪En caso de utilizar los códigos “02” o “03” y “08” de la nota<br>10.1 en el tipo de documento debe de indicar el número de la<br>ley que lo autoriza.|1<br>4<br>1|1<br>1|1|4|



Página **44** de **99** 


<!-- página 45 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪Validación: En caso de utilizarse el código 04 y 11 de la nota<br>10.1, se verificará que el número de autorización debe de<br>coincidir con el otorgado en el documento de exoneración y<br>que esté vigente. Caso contrario se rechazará el<br>comprobante.<br>▪Deberá contener mínimo 3 caracteresyun máximo de 40|||||
|> > > > Articulo|Número de artículo que<br>establece la<br>exoneración o<br>autorización|Integer|6|▪Este campo será de condición obligatoria, cuando se elija<br>para “Tipo de documento de exoneración o de autorización”<br>los códigos “02” o “03”, “06”, “07” y “08, de la nota 10.1 se<br>debe de indicar el número del artículo de la ley.|2<br>4<br>2|2<br>2|2|4|
|> > > > Inciso|Número de inciso que<br>establece la<br>exoneración o<br>autorización|Integer|6|▪Este campo será de condición obligatoria, cuando el artículo<br>de la ley hace referencia a un inciso de la misma, por lo cual<br>se debe de indicar el número del inciso de la ley.|2<br>4<br>2|2<br>2|2|4|
|> > > > NombreInstitucion|Nombre de institución o<br>dependencia que emitió<br>la exoneración|String|2|▪Ver notas 23 y 7. Es un campo fijo de dos posiciones<br>▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “Tipo de documento de exoneración<br>o de autorización”<br>▪Validación: Cumplimiento de la Nota 23.|1<br>4<br>1|1<br>1|1|4|
|> > > > NombreInstitucionOtros|Detalle Nombre de<br>institución o<br>dependencia que emitió<br>la exoneración OTRO|String|160|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 23. Se debe describir puntualmente la condición de<br>la venta utilizada.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de160.|2<br>4<br>2|2<br>2|2|4|
|> > > > FechaEmisionEX|Fecha de emisión del<br>documento de<br>exoneración o de<br>autorización|DateTim<br>e||▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “Tipo de documento de exoneración<br>o de autorización”.<br>▪Tipo de dato de fecha y hora, basado en el estándar<br>RFC3339 sección 5.6, tipo “date-time”.<br>Formato: YYYY-MM-DDThh:mi:ss[Z|(+|-)hh:mm]<br>Ejemplo: 2016-09-26T13:00:00+06:00<br>▪Validación: En caso de utilizarse el código 04 y 11 de la nota<br>10.1, se verificará la fecha de emisión del documento de<br>exoneración. En caso de no coincidir se rechazará el<br>comprobante.|1<br>4<br>1|1<br>1|1|4|
|> > > > TarifaExonerada|Tarifa exonerada|Decimal|4,2|<br>▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “Tipo de documento de exoneración<br>o de autorización”<br>De aplicarse una exoneración a un surtido que posea distintas<br>tarifas, se podrá indicar 0%|1<br>4<br>1|1<br>1|1|4|



Página **45** de **99** 


<!-- página 46 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Campo**|||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||▪Debe de indicarse los puntos de la tarifa otorgado de<br>exoneración. Debe de expresarse el porcentaje como número<br>entero (Ejemplo: la tarifa del 13% se debe de reflejar como<br>13, la tarifa del 1% como 1, o bien la tarifa del 0.5% como<br>0.5).<br>▪Validación: En caso de utilizarse el código 04 y 11 de la nota<br>10.1, se verificará la tarifa exonerada. En caso de ser un<br>porcentaje mayor se rechazará el comprobante.|||||
|> > > > MontoExoneracion|Monto del Impuesto<br>Exonerado|Decimal|18,5|▪Este campo será de condición obligatoria, cuando se incluya<br>información en el campo “Tipo de exoneración”.<br>▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Dicho monto se obtiene de la multiplicación del campo<br>“Tarifa exonerada” por el campo “Subtotal” o base imponible<br>en caso de contar con esta.<br>De aplicarse una exoneración a un surtido que posea distintas<br>tarifas, este campo será editable, no obstante, el mismo no<br>podrá ser superior al campo “monto del impuesto”.|1<br>4<br>1|1<br>1|1|4|
|> > ImpuestoAsumidoEmisorFabrica|Impuestos Asumidos por<br>el Emisor o cobrado a<br>Nivel de Fábrica|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Este campo será de condición obligatoria cuando:<br>▪Se facturen productos o servicios, en cuya línea de<br>detalle se indique en el campo “Código del descuento”<br>los códigos 01 de “Regalías” o código 03 de<br>“Bonificaciones”.<br>▪Se incluyan en la línea de detalle impuestos específicos a<br>los combustibles, Bebidas Alcohólicas, sin contenido<br>alcohólico, jabón de tocador y cemento o y cualquier otro<br>impuesto que la norma indique.<br>▪Se obtiene de la sumatoria del Monto de los Impuestos<br>calculados a productos definidos como:<br>•<br>Regalías o bonificaciones<br>•<br>Con IVA cobrado a nivel de fábrica<br>•<br>Impuestos específicos cobrados a nivel de fábrica.<br>En caso de no aplicarse estos impuestos, se deberá agregar<br>el valor “0” y en caso de aplicarse una exoneración se<br>calculará como la resta entre el Monto del Impuesto menos el<br>Monto Exonerado.<br>▪Validación: En el caso de utilizarse los códigos 01 y 03 de la<br>nota 20 o bien, impuestos cobrados a nivel de fabrica este|1<br>4<br>4|1<br>2|2|4|



Página **46** de **99** 


<!-- página 47 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||campo deberá contener un valor igual o mayor a “cero”. En<br>caso de no aplicarse estos impuestos, se deberá agregar el<br>valor “0”.  Caso contrario se rechazará el comprobante.|||||
|> > ImpuestoNeto|Impuesto Neto|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪Este monto se obtiene al restar el campo “Monto del<br>Impuesto” menos “Monto del Impuesto Exonerado” o el<br>campo “Impuestos Asumidos por el Emisor o cobrado a Nivel<br>de Fábrica” cuando corresponda.<br>▪En caso de no contar con datos en los campos “Monto del<br>Impuesto Exonerado” o “Impuestos Asumidos por el Emisor o<br>cobrado a Nivel de Fábrica” el monto será el mismo al del<br>impuesto calculado.|1<br>4<br>1|1<br>1|1|1|
|> > MontoTotalLinea|Total, por línea de<br>detalle|Decimal|18,5|▪Es un número decimal compuesto por 13 enteros y 5<br>decimales.<br>▪**Se calcula de la siguiente manera:**<br>Es la sumatoria de los campos “Subtotal” e “Impuesto Neto”.|1<br>1<br>1|1<br>1|1|1|
|OtrosCargos {0,15}|Informacion sobre otros<br>Cargos.|Complex<br>Type||▪Tipo complejo.<br>▪Se puede incluir un máximo de 15 repeticiones, cuando se<br>posean otros cargos adicionales al apartado de detalle de<br>mercancía o servicio prestado.<br>Únicamente, cuando se seleccione el código 04, 08, 09 y 10<br>de la nota 16 en el campo “Tipo de documento otros cargos”<br>y no se cuente con una línea de servicio o producto, no es<br>obligatorio usar el nodo “Detalle de la mercancía o servicio<br>prestado”.|2<br>2<br>2|2<br>2|2|4|
|> TipoDocumentoOC|Tipo de documento<br>otros cargos|String|2|▪Ver nota 16.<br>▪Validación: Se verificará el cumplimiento de la nota 16.<br>Además, cuando se seleccione el código 04, 08, 09 y 10 de<br>la nota 16 en “Tipo de documento otros cargos” y no se cuente<br>con una línea de servicio o producto, no es obligatorio usar el<br>nodo “Detalle de la mercancía o servicio prestado”.|1<br>1<br>1|1<br>1|1|4|



Página **47** de **99** 


<!-- página 48 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**|**ión del Camp**|**o**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> TipoDocumentoOTROS|Tipo de documento<br>OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 16. Se debe describir puntualmente el tipo de<br>documento utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2<br>2<br>2|2<br>2|2|4|
|><sup>**15**</sup>IdentificacionTercero|Identificación de un<br>Tercero|Complex<br>Type||▪Tipo complejo que contiene los datos de identificación del<br>Tercero.<br>▪Este campo será de condición obligatoria, cuando se<br>seleccione en “tipo de documento” el código 04 de la nota 16.<br>▪Validación: En caso de utilizarse el código 04 de la nota 16,<br>se deberá de completar el campo. Caso contrario se<br>rechazará el comprobante.|2<br>2<br>2|2<br>2|2|4|
|> > Tipo|Tipo de identificación del<br>Tercero|String|2|▪Ver nota 4.<br>▪Es un campo fijo de dos posiciones.<br> ▪Este campo será de condición obligatoria, cuando se posea<br>información en el nodo “Número de cédula física/<br>jurídica/NITE/DIMEX del emisor/ Extranjero No Domiciliado.|1<br>1<br>1|1<br>1|1|4|
|> > Numero|Número de cédula<br>física/jurídica/NITE/DIM<br>EX/ Extranjero No<br>Domiciliado, del Tercero|String|20|▪Este campo será de condición obligatoria, cuando se<br>seleccione en “tipo de documento” el código 04 de la nota 16.<br>▪El tercero debe de estar inscrito como contribuyente.<br>▪**Formato**:<br>La “Cédula física” debe de contener 9 dígitos, sin cero al<br>inicio y sin guiones.<br>La “cédula de personas Jurídicas” debe contener 10<br>caracteres y sin guiones.<br>El “Documento de Identificación Migratorio para<br>Extranjeros (DIMEX)” debe contener 11 o 12 dígitos, sin<br>ceros al inicio y sin guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe<br>contener 10 dígitos y sin guiones.<br>▪El número de identificación del “Extranjero No Domiciliado”,<br>puede contener hasta un máximo de 20 caracteres (números<br>y letras) en el campo denominado número, de lo contrario se<br>mantienen las longitudes ya establecidas para los números<br>de cédulas.<br>▪Validación: Este campo se verificará cuando se seleccione<br>en“tipo de documento”el código 04 de la nota 16. Deberá|1<br>1<br>1|1<br>1|1|4|



> **15** Se entenderá como tercero el contribuyente que vende o presta el servicio o mercancía que se está cobrando. 

Página **48** de **99** 


<!-- página 49 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condic**<br> <br> <br>|**ión del Cam**<br> <br>|**p**<br>|**o**<br>||
|---|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**<br>**FEC**|**TE**<br>**N**|**C**|**ND**|**REP**|
|||||cumplir con el formato establecido según el tipo de<br>identificación, caso contrario se rechazará el comprobante.<br>▪El contribuyente debe estar inscrito ante la Administración<br>Tributaria en todos los casos, excepto el número de<br>identificación del “Extranjero No Domiciliado”.||||||
|> NombreTercero|Nombre o razón social<br>del Receptor|String|100|▪Este campo será de condición obligatoria, cuando se<br>seleccione en “tipo de documento” el código 04.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100|2<br>4<br>2|2<br>2||2|4|
|> Detalle|Detalle otros cargos|String|160|▪Se debe de indicar la descripción del cargo.|1<br>1<br>1|1<br>1||1|4|
|> PorcentajeOC|Porcentaje otros cargos|Decimal|9,5|▪En el caso que el cargo posea un porcentaje o monto para<br>su cálculo se debe de indicar el mismo. Debe de expresarse<br>el porcentaje como número entero (Ejemplo: la tarifa del 13%<br>se debe de reflejar como 13, la tarifa del 1% como 1, o bien<br>la tarifa del 0.5% como 0.5).|2<br>2<br>2|2<br>2||2|4|
|> MontoCargo|Monto del cargo|Decimal|18,5|▪Monto total del cargo.<br>▪Validación: Deberá de contener un valor mayor a “cero”.<br>Caso contrario se rechazará el comprobante.|1<br>1<br>1|1<br>1||1|4|



Página **49** de **99** 


<!-- página 50 -->
