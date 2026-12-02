# d) Información de referencia

> Páginas 57–59 del PDF original.

##### **d) Información de referencia:** 

###### **Se puede incluir un máximo de 10 repeticiones de información de referencia.** 

Las referencias se utilizarán para los siguientes casos: 

- a) Nota de crédito que elimina un documento de referencia en forma completa. 

- b) Nota de débito que elimina una nota de crédito en la referencia en forma completa. 

- c) Notas de crédito o débito que corrigen montos de otro documento. 

- d)  Factura electrónica por contingencia, sustituyendo un comprobante provisional. 

- e) Cualquier documento relacionado con la factura electrónica. 

- f)  Factura electrónica de compra, respaldando la compra a un no obligado a emitir comprobantes electrónicos. 

- g) Cualquier documento relacionado con un recibo de pago electrónico. 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|||**Condici**|**ón del C**|**am**|**po**|
|---|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**|**FEC**|**TE**<br>**N**|**C**|**ND**<br>**REP**|
|InformacionReferencia {0,10}|Información de Referencia|ComplexType||▪Tipo complejo que representa el detalle de la referencia.<br>▪Será obligatorio cuando se genere:<br>1.<br>En “Factura Electrónica” el código 11 de la nota<br>10.1 en el campo ““Tipo de documento de<br>autorización o exoneración”,<br>2.<br>“Factura Electrónica de Compra”,<br>3.<br>“Nota de Crédito Electrónica”,<br>4.<br>“Nota de Débito Electrónica y<br>5.<br>“Recibo Electrónico de Pago”.|2|3|1|3|1|1<br>1|
|> TipoDocIR|Tipo de documento de<br>referencia|String|2|▪Ver nota 10 y 7. Es un campo fijo de dos posiciones<br>▪El código 16 de “Comprobante de Proveedor No<br>Domiciliado” únicamente podrá ser utilizado en la Factura<br>Electrónica de Compra.<br>▪En el Comprobante “Recibo Electrónico de Pago”,<br>únicamente podrán ser utilizados los códigos 01, 04, 07, 08,<br>10 y 20 correspondientes a “Factura Electrónica”, “Tiquete<br>Electrónico”, “Procedimiento”, “Comprobante emitido en<br>contingencia”, “Comprobante electrónico rechazado por el<br>Ministerio de Hacienda” y “Recibo Electrónico de Pago”<br>▪Validación: En caso de utilizar el código 16 de la nota 10<br>en los comprobantes electrónicos con excepción de la<br>factura de compra serechazará elcomprobante.|1|1|1|1|1|1<br>1|
|> TipoDocRefOTRO|Tipo de documento de<br>referencia OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 10. Se debe describir puntualmente el tipo de<br>documento utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de100.|2|2|2|2|2|2<br>2|



Página **57** de **99** 


<!-- página 58 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**C**|**ondici**|**ón del C**|**am**|**po**|
|---|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**|**FEC**|**TE**<br>|**NC**|**ND**<br>**REP**|
|> Numero|Clave numérica del<br>comprobante electrónico o<br>consecutivo del<br>documento de referencia.|String|50|▪Este campo será de condición obligatoria, cuando se<br>incluya información en el campo “Tipo de documento de<br>referencia”, excepto cuando se utilice el código 13 de la nota<br>10.<br>▪Validación: En los casos que se utilicen los códigos<br>1,2,3,4,9,11,12,15, 17, 18, 19 y 20 de la nota 10, se<br>verificará que el documento de referencia sea una clave<br>numérica valida. Caso contrario se rechazará el<br>comprobante.<br>▪Adicionalmente se verificará que los datos informativos<br>incluidos correspondan al comprobante de referencia (por<br>ejemplo, encabezado, tipo de cambio, CAByS, entre otros).<br>En el caso de las Notas de Crédito, el monto del ajuste o la<br>sumatoria de los ajustes, no podrán superar el monto<br>acumulado del comprobante al cual se hace referencia más<br>la suma de las notas de débito que se le hayan generado a<br>este.|2|2|2|2|2|2<br>1|
|> FechaEmisionIR|Fecha de emisión del<br>documento de referencia.|DateTime||▪Este campo será de condición obligatoria, cuando se<br>incluya información en el campo “Tipo de documento de<br>referencia”<br>▪Validación: Se verificará que la fecha de referencia no<br>supere una antigüedad de 10 años. Caso contrario se<br>rechazará el comprobante.|1|1|1|1|1|1<br>1|
|||||▪Ver nota 9 y 7. Es un campo fijo de dos posiciones.<br>▪Este campo será de condición obligatoria, cuando se<br>|||||||
|> Codigo|Código de referencia|String|2|incluya información en el campo “Tipo de documento de<br>referencia”, excepto cuando se utilice el código 13 de la nota<br>10.<br>▪Validación:Severificará elcumplimiento delanota 9 y7.|2|2|2|2|2|2<br>2|
|>CodigoReferenciaOTRO|Código de referencia<br>OTRO|String|100|▪Será obligatorio en caso de utilizar el código 99 de “Otros”<br>de la nota 9. Se debe describir puntualmente el código de<br>referencia utilizado.<br>▪Validación: Deberá contener mínimo 5 caracteres y un<br>máximo de 100.|2|2|2|2|2|2<br>2|
|||||▪Este campo será de condición obligatoria, cuando se<br>incluya información en el campo “Tipo de documento de|||||||
|> Razon|Razón de referencia|String|180|referencia” excepto cuando se utilice el código 13 de la nota<br>10.<br>▪Validación: Deberá contener mínimo 3 caracteres y un<br>máximo de 180.|2|2|2|2|2|2<br>2|



Página **58** de **99** 


<!-- página 59 -->
