# III. Mensajes

> Páginas 61–65 del PDF original.

###### **III. Mensajes:** 

Establece los archivos XML para los mensajes que deben de utilizar los obligados tributarios al momento de la confirmación de aceptación o rechazo de los documentos electrónicos, así como el mensaje que utilizará la Dirección General de Tributacion para comunicar al obligado tributarios la validación del comprobante electrónico. 

Estos mensajes deben estar firmados digitalmente por el receptor del comprobante electrónico o por el Ministerio de Hacienda, según corresponda por el tipo de mensaje. 

Para ver el formato de los mensajes hacer referencia a los archivos de Word: MensajeReceptor.doc y MensajeHacienda.doc; y a los XML Schemas: MensajeReceptor.xsd y MensajeHacienda.xsd. 

###### **FORMATO PARA LA CONFIRMACIÓN DE ACEPTACIÓN O RECHAZO DE LOS DOCUMENTOS ELECTRÓNICOS POR PARTE DEL OBLIGADO TRIBUTARIO** 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condición del Campo**|
|---|---|---|---|---|---|
|Clave|Clave numérica del<br>comprobante a confirmar|String|50|▪Es<br>un<br>campo<br>fijo<br>de<br>cincuenta<br>posiciones.<br>Permite ingresar números y letras<br>▪Validación: Deberá de verificar que la clave del comprobante<br>electrónico valido por el Ministerio de Hacienda.|1|
|NumeroCedulaEmisor|Número de cédula física/<br>jurídica/NITE/DIMEX del<br>vendedor|String|12|▪**Formato:**<br>La “Cédula física” debe de contener 9 dígitos, sin cero al inicio y<br>sin guiones.<br>La “cédula de personas Jurídicas” debe contener 10 caracteres y<br>sin guiones.<br>El “Documento de Identificación Migratorio para Extranjeros<br>(DIMEX)” debe contener 11 o 12 dígitos, sin ceros al inicio y sin<br>guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe contener<br>10 dígitos y sin guiones.<br>▪Validación: Deberá de coincidir con el número de cédula del<br>emisor con el comprobante que se esté confirmando.|1|
|FechaEmisionDoc|Fecha y hora de Emisión<br>de la confirmación|DateTime||▪Validación: Se verificará que la fecha de confirmación no supere<br>una antigüedad de 10 años. Caso contrario se rechazará el<br>comprobante.|1|
|Mensaje|Mensaje|Integer|1|▪Es<br>un<br>campo<br>fijo<br>de<br>una<br>posición<br>Ver nota 11 y 7<br>▪Validación: Se verificará el cumplimiento de la nota 11y 7.|1|
|DetalleMensaje|Detalle del mensaje|String|160|▪En los casos que la factura es aceptada no es necesario su uso,<br>pero se convierte en obligatorio cuando la factura es rechazada o<br>aceptada parcialmente, por cuanto se debe de indicar el motivo.<br>▪Validación: Deberá de contener un mínimo de 5 caracteres y un<br>máximo de 160.|2|



Página **61** de **99** 


<!-- página 62 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condición del Campo**|
|---|---|---|---|---|---|
|MontoTotalImpuesto|Monto total de impuesto|Decimal|18,5|▪Este campo será de condición obligatoria, cuando el comprobante<br>electrónico tenga impuesto<br>▪Validación: Deberá de coincidir con el impuesto del comprobante<br>que se está confirmando.|2|
|CodigoActividad|Código Actividad<br>Económica receptor|String|6|▪Debe indicar la actividad económica a la que el receptor desea<br>aplicar el crédito.<br>▪En caso de que deba aplicar la Proporcionalidad no se debe de<br>utilizar este campo.|2|
|CondicionImpuesto|Condición del IVA|String|2|▪Ver nota 18.<br>▪Validación: Se verificará el cumplimiento de la nota 18.|2|
|MontoTotalImpuestoAcreditar|Monto del Impuesto<br>acreditar|Decimal|18,5|<br>▪Se puede utilizar, en los casos que el monto total del impuesto<br>pagado, no forme en su totalidad parte del crédito aplicable.<br>▪Si se elige 05 en la condición del IVA, no es necesario su uso<br>▪En el caso que el mensaje de confirmación es de rechazo no es<br>necesario su uso.|2|
|MontoTotalDeGastoAplicable|Monto total del gasto a<br>aplicar|Decimal|18,5|▪Se puede utilizar, en los casos que el monto total del<br>comprobante, no forme en su totalidad un gasto o parte del IVA<br>pagado se convierten en gastos.<br>▪Si se elige 05 en la condición del IVA, no es necesario su uso<br>▪En el caso que el mensaje de confirmación es de rechazo no es<br>necesario su uso.|2|
|TotalFactura|Total de la factura|Decimal|18,5|Validación: Deberá de coincidir con el total del comprobante que<br>se está confirmando.|1|
|NumeroCedulaReceptor|Número de cédula física /<br>jurídica/NITE/DIMEX  del<br>comprador|String|12|▪Debe estar inscrito como contribuyente ante la Administración<br>Tributaria,<br>**Formato:**<br>La “Cédula física” debe de contener 9 dígitos, sin cero al inicio y<br>sin guiones.<br>La “cédula de personas Jurídicas” debe contener 10 caracteres y<br>sin guiones.<br>El “Documento de Identificación Migratorio para Extranjeros<br>(DIMEX)” debe contener 11 o 12 dígitos, sin ceros al inicio y sin<br>guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe contener<br>10 dígitos y sin guiones.<br>▪Validación: Deberá de coincidir con el número de cedula del<br>receptor con el comprobante que se esté confirmando|1|
|NumConsecutivoReceptor|Numeración consecutiva<br>de los mensajes de<br>confirmación|String|20|<br>▪Es<br>un<br>campo<br>fijo<br>de<br>veinte<br>posiciones<br>Ver nota  3<br>▪Validación: Se verificará el cumplimiento de la nota 3|1|
|ds:Signature|Nodo para las firmas<br>XadES|ds:SignatureType||▪Firma XadES-EPES v.1.3.2 o superior.<br>**Nota Importante:** Estenodo debe crearse según ANEXO2|1|



Página **62** de **99** 


<!-- página 63 -->

###### - **FORMATO DE USO EXCLUSIVO POR PARTE DE LA DIRECCIÓN GENERAL DE TRIBUTACIÓN UNA VEZ TERMINADO EL PROCESO DE VALIDACIÓN** 

|**Etiqueta**|**Nombre**<br>**T**|**ipo**|**Tamaño**|**Descripción**|**Condición del Campo**|
|---|---|---|---|---|---|
|Clave|Clave del comprobante<br>electrónico validado|String|50|▪Es<br>un<br>campo<br>fijo<br>de<br>cincuenta<br>posiciones.<br>Permite ingresar números y letras|1|
|NombreEmisor|Nombre o razón social del<br>emisor del comprobante|String|100||1|
|TipoIdentificacionEmisor|Tipo de Identificación del<br>Emisor|String|2|▪Es<br>un<br>campo<br>fijo<br>de<br>dos<br>posiciones.<br>Este campo será de condición obligatoria, cuando se posea<br>información<br>en<br>el<br>nodo<br>“Número<br>de<br>cédula<br>física/<br>jurídica/NITE/DIMEX<br>emisor<br>Ver nota 4|1|
|NumeroCedulaEmisor|Número de cédula física/<br>jurídica/NITE/DIMEX<br>emisor del comprobante<br>electrónico|String|12|▪El contribuyente debe estar inscrito ante la Administración<br>Tributaria.<br>Este campo será de condición obligatoria, cuando se posea<br>información en el nodo “Tipo de identificación del emisor.<br>**Formato:**<br>La “Cédula física” debe de contener 9 dígitos, sin cero al inicio y<br>sin guiones.<br>La “cédula de personas Jurídicas” debe contener 10 caracteres y<br>sin guiones.<br>El “Documento de Identificación Migratorio para Extranjeros<br>(DIMEX)” debe contener 11 o 12 dígitos, sin ceros al inicio y sin<br>guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe contener<br>10 dígitos y sin guiones.|1|
|NombreReceptor|Nombre o razón social del<br>receptor del comprobante<br>electrónico|String|100||2|
|TipoIdentificacionReceptor|Tipo de Identificación del<br>Receptor|String|2|▪Es<br>un<br>campo<br>fijo<br>de<br>dos<br>posiciones.<br>Este campo será de condición obligatoria, cuando se posea<br>información<br>en<br>el<br>nodo<br>“Número<br>de<br>cédula<br>física/<br>jurídica/NITE/DIMEX/ Extranjero No Domiciliado del receptor.<br>Ver nota 4|2|
|NumeroCedulaReceptor|Número de cédula física/<br>jurídica/NITE/DIMEX/<br>Extranjero No Domiciliado<br>receptor del comprobante<br>electrónico|String|20|▪Es<br>un<br>campo<br>fijo<br>de<br>hasta<br>veinte<br>posiciones<br>Ver nota 4.1|2|
|Mensaje|Mensaje|Integer|1|▪Ver nota 11 y 7|1|
|EstadoMensaje|Estado del mensaje|String|9|▪Deberá indicarse el estado del mensaje de acuerdo a lo<br>seleccionado de la nota 11.|1|
|DetalleMensaje|Detalle del mensaje|String|∞||1|



Página **63** de **99** 


<!-- página 64 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**|**Condición del Campo**|
|---|---|---|---|---|---|
|MontoTotalImpuesto|Monto total de impuesto|Decimal|18,5||2|
|TotalFactura|Total de la factura|Decimal|18,5||1|
|ds:Signature|Nodo para las firmas<br>XadES|ds:SignatureType||▪Firma XadES-EPES v.1.3.2 o superior.<br>**Nota Importante:** Este nodo debe crearse según ANEXO 2|1|



Página **64** de **99** 


<!-- página 65 -->
