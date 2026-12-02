# f) Mecanismo de seguridad

> Páginas 60–61 del PDF original.

##### **f) Mecanismo de seguridad:** 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**Condición d**|**el Campo**||
|---|---|---|---|---|---|---|---|---|
||||||**FE**<br>**FEE**|**FEC**<br>**TE**|**NC**<br>**ND**|**REP**|
|ds:Signature|Nodo par la<br>firmas XadES|ds:SignatureType||▪Firma XadES-EPES v.1.3.2. o superior. Este nodo, por medio del estándar de XadES permite<br>realizar varias firmas al documento XML, con el fin que el emisor pueda cumplir con lo estipulado<br>en la normativa vigente, con relación a que todo comprobante debe de ser firmado por el emisor<br>electrónico.<br>▪Todo archivo XML generado por un emisor-receptor electrónico, Emisor electrónico no<br>confirmante y receptor electrónico-no emisor, que se encuentre obligado hacer uso de<br>comprobantes electrónicos debe de ser enviado a la Dirección General de Tributacion para su<br>respectiva validación una vez generado y firmado por el emisor.<br>▪En caso de la Factura de Compra la misma debe de ser firmada por el Receptor que es quien la<br>emite y la envía al validador.<br>▪Adicionalmente en aquellos casos donde el “Emisor-receptor-electrónico” requiera que dicho<br>comprobante cuente con la firma del receptor con el objetivo de cumplir con lo establecido en la<br>Ley 8454 denominada “Ley de certificados, firmas digitales y documentos electrónicos”, para que<br>dicho comprobante se convierta en un título ejecutivo tal como lo establece los artículos 460 y<br>460 bis del código de comercio, debe utilizar el atributo <xades:ClaimedRole> indicando la<br>función que está ejerciendo, en este caso del “Receptor”<br>▪En caso de requerirse el endoso de los comprobantes Factura Electrónica o Factura Electrónica<br>de Exportación, tanto el endosante como el endosatario, posteriormente a la emisión del<br>comprobante electrónico, deberán incorporar la firma, la cual debe estar al amparo bajo la Ley<br>8454 denominada “Ley de certificados, firmas digitales y documentos electrónicos, emitidas por<br>las entidades bancarias. Para esto debe utilizar el atributo <xades:ClaimedRole> indicando la<br>función que está ejerciendo, en este caso, si es para el primer endoso, para el endosante el<br>nombre “Endosante1” y para el endosatario el nombre “Endosatario1” y así sucesivamente<br>▪El comprobante electrónico que posea las firmas del receptor o endosante y endosatario, no<br>debe de ser enviado a la Dirección General de Tributacion al ser este comprobante únicamente<br>para fines comerciales, ya que para fines tributarios será válido únicamente el primer archivo<br>enviado por el emisor y aceptado por el Ministerio de Hacienda en el proceso de validación. Los<br>emisores electrónicos que no requieran estas firmas adicionales, no tendrán obligación de utilizar<br>el atributo <xades:ClaimedRole><br>▪Ver Anexo 2 para visualizar el ejemplo de este mecanismo.|1<br>1|1<br>1|1<br>1|1|



Página **60** de **99** 


<!-- página 61 -->
