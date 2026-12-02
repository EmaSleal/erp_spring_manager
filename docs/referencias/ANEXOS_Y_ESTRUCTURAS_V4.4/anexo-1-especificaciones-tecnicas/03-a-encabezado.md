# a) Datos del encabezado

> Páginas 18–26 del PDF original.

##### **a) Datos del Encabezado:** 

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**<br>**Descripción**||**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|
||||<br>|**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|Clave|Clave del<br>comprobante|String|50<br>▪Ver notas 1, 3 y 4.1<br>▪Debe cumplir con la estructura con respecto a tamaño y posición de<br>los campos, tal como se establece en las notas 3 y 4.1.<br>▪Es un campo fijo de cincuenta posiciones y se tiene que utilizar para<br>la consulta del código QR.<br>▪Permite ingresar números y letras para personas jurídicas.<br>▪Validación: Se verificará que la información en el campo cumpla con<br>las notas N°1, 3 y 4.1, caso contrario se rechazará el comprobante.|1|1|1|1<br>1|1|1|
|ProveedorSistemas|Proveedor de<br>sistemas para emisión<br>de Comprobantes|String|20<br>▪Se debe indicar la identificación del proveedor de sistemas que esté<br>utilizando para la emisión de comprobantes electrónicos.<br>En caso de ser un desarrollo propio o comprado a la medida, se<br>deberá indicar la identificación del mismo obligado tributario.<br>▪Validación: se verificará que sea un código valido y que cumpla con<br>el formato de la identificación establecidos en el campo número de<br>cedula física/ jurídica/ NITE/ DIMEX/ EXTRANJERO NO<br>DOMICILIADO/ NO CONTRIBUYENTE DEL EMISOR.<br>▪El proveedor de sistemas debe estar inscrito ante la Administración<br>Tributaria en el Registro Único Tributario, caso contrario, se realizará<br>la advertencia correspondiente.|1|1|1|1<br>1|1|1|
|CodigoActividadEmisor|Código de la Actividad<br>Económica del Emisor|String|6<br>▪Se debe de indicar el código de la actividad económica inscrita a la<br>cual corresponde el comprobante que se está generando.<br>▪Validación: Se verificará que sea un código valido (código existente<br>en el padrón del RUT) caso contrario se rechazará. ▪Adicionalmente<br>se verificará si se incluye un código diferente al inscrito en el Registro<br>Único Tributario (RUT), en cuyo caso se realizará la advertencia<br>correspondiente.|1|1|3|1<br>2|2|4|
|**1**CodigoActividadReceptor|Código de la Actividad<br>Económica del<br>Receptor|String|6<br>▪Se debe de indicar el código de la actividad económica inscrita del<br>receptor a la cual corresponden los bienes o servicios que se le están<br>facturando al receptor cuando este la requiera para sus propios fines.<br>▪Validación: Se verificará que sea un código valido (código existente<br>en el padrón del RUT) caso contrario se rechazará. ▪Adicionalmente<br>se verificará si se incluye un código diferente al inscrito en el Registro<br>Único Tributario (RUT), en cuyo caso se realizará la advertencia<br>correspondiente.|2|4|1|4<br>2|2|4|



> **1** En el caso del tipo de comprobante “Factura Electrónica”, el Ministerio de Hacienda comunicará oportunamente el cambio de este campo a condición obligatoria 

Página **18** de **99** 


<!-- página 19 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**|**Descripción**||**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|---|
||||||**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|NumeroConsecutivo|Numeración<br>consecutiva del<br>comprobante|String|20|▪Ver notas 1 y 3. Es un campo fijo de veinte posiciones.<br>Solo permite ingresar números.<br>▪Validación: Se verificará que la información en el campo cumpla con<br>las notas N° 1 y 3 caso contrario se rechazará el comprobante.<br>Adicionalmente se verificará el cumplimiento de la secuencia en la<br>generación de la numeración consecutiva de acuerdo con los<br>parámetros establecidos para la misma.|1|1|1|1<br>1|1|1|
|FechaEmision|Fecha de Emisión del<br>comprobante|DateTime||▪Tipo de dato de fecha y hora, basado en el estándar RFC3339<br>sección 5.6, tipo “date-time”.<br>Formato: YYYY-MM-DDThh:mi:ss[Z|(+|-)hh:mm]<br>Ejemplo: 2016-09-26T13:00:00+06:00<br>▪Validación: Se verificará el cumplimiento del formato indicado caso<br>contrario se rechazará el comprobante. No podrán señalarse fechas<br>posteriores ni anteriores a la fecha de generación del comprobante.<br>Fechas anteriores a la validación del comprobante solo se permiten<br>en los comprobantes con situación sin internet según nota N° 3. , este<br>campo debe de coincidir con la fecha señalada en la clave numérica.|1|1|1|1<br>1|1|1|
|Emisor|Emisor del<br>comprobante|ComplexType||▪Tipo complejo que contiene los datos del emisor del comprobante|1|1|1|1<br>1|1|1|
|><sup>**2**</sup>Nombre|Nombre o razón social<br>del Emisor|String|100|▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>100.|1|1|1|1<br>1|1|1|
|> Identificación|Identificacion|ComplexType||▪Tipo complejo que contiene los datos de identificación del emisor|1|1|1|1<br>1|1|1|
|> ><sup>**3**</sup>Tipo|Tipo de identificación<br>del emisor|String|2|▪Ver<br>nota<br>4.<br>Es<br>un<br>campo<br>fijo<br>de<br>dos<br>posiciones.<br>▪Este campo será de condición obligatoria, cuando se posea<br>información<br>en<br>el<br>nodo<br>“Número<br>de<br>cédula<br>física/<br>jurídica/NITE/DIMEX del emisor/ Extranjero no domiciliado/ No<br>contribuyente.<br>▪Validación:  Se verificará el cumplimiento de la codificación indicada<br>en la nota N°4, caso contario se rechazará el comprobante.<br>▪El tipo de identificación código 05 de la nota 4 de “**Extranjero No**<br>**Domiciliado**” es de uso exclusivo para el tipo de comprobante<br>electrónico “Factura electrónica de compra” por lo que no debe<br>habilitarse en ningún otro tipo de comprobante electrónico. Además,<br>se verificará que este código se complemente con el código de<br>Documento de Referencia 16 “Comprobante de Proveedor No<br>Domiciliado” en el apartado de “Información de Referencia”.<br>▪El código del tipo de**No Contribuyente**: Se permitirá en la FEC,<br>únicamente cuando enelcampo“CondicióndelaVenta”sehaya|1|1|1|1<br>1|1|1|



> **2** Cada carácter > se debe interpretar como un nivel de anidamiento. Por ejemplo: nombre es un elemento dentro de Emisor. 

> **3** En este caso, Tipo es un elemento dentro de identificación, el cual a su vez es un nodo de Emisor. Para mayor claridad referirse al schema. 

Página **19** de **99** 


<!-- página 20 -->

|**Etit**|**Nb**|**Ti**|**Tñ**|**Diió**|**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|
|**quea**|**omre**|**po**|**amao**|**escrpcn**|**FE**<br>**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|||||seleccionado el código 13 “Ventas Bienes Usados No<br>Contribuyentes: Caso contrario se rechazará el comprobante.<br>Para el uso de estos códigos, el emisor debe estar inscrito ante la<br>Administración Tributaria en todos los casos, excepto en los códigos<br>de identificación del “Extranjero No Domiciliado” y “No Contribuyente”<br>en la FEC.||||||
|> > Numero|Número de cédula<br>física/jurídica/NITE/DI<br>MEX/EXTRANJERO<br>NO DOMICILIADO/<br>NO<br>CONTRIBUYENTE<br>DEL EMISOR|String|20|▪Este campo será de condición obligatoria, cuando se posea<br>información en el nodo “Tipo de identificación del emisor.<br>▪**Formato**:<br>La “Cédula física” debe de contener 9 dígitos, sin cero al inicio y<br>sin guiones.<br>La “Cédula de personas Jurídicas” debe contener 10 caracteres<br>y sin guiones.<br>El “Documento de Identificación Migratorio para Extranjeros<br>(DIMEX)” debe contener 11 o 12 dígitos, sin ceros al inicio y sin<br>guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe<br>contener 10 dígitos y sin guiones.<br>El número de identificación del “Extranjero no domiciliado”,<br>puede contener hasta un máximo de 20 caracteres (números y<br>letras) en el campo denominado número, de lo contrario se<br>mantienen las longitudes ya establecidas para los números de<br>cédulas.<br>El número de identificación del “No Contribuyente”,puede<br>contener hasta un máximo de 20 caracteres (números y letras)<br>en el campo denominado número, de lo contrario se mantienen<br>las longitudes ya establecidas para los números de cédulas.<br>▪Validación: Se verificará que el comprobante cumpla con el formato<br>establecido según el tipo de identificación, caso contrario se<br>rechazará el comprobante<br>▪El contribuyente debe estar inscrito ante la Administración Tributaria<br>en todos los casos, excepto el número de identificación del<br>“Extranjero No Domiciliado”y“No Contribuyente”en la FEC.|1<br>1|1|1<br>1|1|1|
|> Registrofiscal8707|Número de Registro<br>Fiscal de bebidas<br>alcohólicas Ley 8707|String|12|▪Campo condicional. Se convierte en carácter obligatorio cuando se<br>estén facturando códigos CAByS de bebidas alcohólicas según la Ley<br>8707. Contiene los datos del número de registro de bebidas<br>alcohólicas, suministrado por la Dirección General de Aduanas.<br>▪Se permite como máximo 12 dígitos.<br>▪Validación: Se verificará el uso de este campo cuando se utilicen<br>códigos CAByS de Bebidas alcohólicas, de no cumplir con el mismo<br>se generará mensaje de advertencia.|2<br>2|2|2<br>2|2|4|



Página **20** de **99** 


<!-- página 21 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> NombreComercial|Nombre comercial<br>emisor|String|80|▪En el caso que se cuente con nombre comercial debe indicarse. Es<br>opcional<br>▪Validación: Deberá contener mínimo 3 caracteres y un máximo de<br>80.|3|3|3|3<br>3|3|4|
|> Ubicacion|Ubicación|ComplexType||▪Tipo complejo que contiene el detalle de la ubicación donde se emite<br>el comprobante electrónico, Campo obligatorio en todos los<br>comprobantes, excepto en la Factura Electrónica de Compra cuando<br>se utilice el “códigos 05” de la nota 4 en el Tipo de Identificación del<br>Emisor. En el caso del código 06, de la nota 4, para “No<br>Contribuyentes”, de contar con Domicilio en el país, debe indicarlo.|1|1|2|1<br>2|2|4|
|> > Provincia|Provincia|String|1|▪Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: Se verificará el cumplimiento de la nota 14 y 7.<br>▪Adicionalmente se verificará la inclusión de códigos diferentes al<br>inscrito en el Registro Único Tributario (RUT), en cuyo caso se<br>generará un mensaje de advertencia.<br>Se exceptúan de esta obligación, los códigos de identificación 05 y<br>06.|1|1|1|1<br>1|1|4|
|> > Canton|Cantón|String|2|▪Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: se verificará el cumplimiento de la nota 14 y 7.<br>▪Adicionalmente se verificará la inclusión de códigos diferentes al<br>inscrito en el Registro Único Tributario (RUT), en cuyo caso se<br>generará un mensaje de advertencia.<br>Se exceptúan de esta obligación, los códigos de identificación 05 y<br>06.|1|1|1|1<br>1|1|4|
|> > Distrito|Distrito|String|2|▪Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: se verificará el cumplimiento de la nota 14.<br>▪Adicionalmente se verificará la inclusión de códigos diferentes al<br>inscrito en el Registro Único Tributario (RUT), en cuyo caso se<br>generará un mensaje de advertencia.<br>Se exceptúan de esta obligación, los códigos de identificación 05 y<br>06.|1|1|1|1<br>1|1|4|
|**> >**Barrio|Barrio|String|50|▪Debe de detallarse en texto, el nombre del barrio del emisor.<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>50|3|3|3|3<br>2|2|4|
|> > OtrasSenas|Otras señas|String|250|▪Debe de indicarse lo más exacta posible.<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>250|1|1|1|1<br>1|1|4|



Página **21** de **99** 


<!-- página 22 -->

|**Etieta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**qu**||**p**||**p**|**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|>  OtrasSenasExtranjero|Otras señas<br>Extranjero|String|300|▪Debe de indicarse lo más exacta posible. Es de uso exclusivo para<br>cuanto se selecciona el código “05” en el campo denominado “Tipo<br>de identificación del emisor.”, por lo cual no puede ser utilizado ningún<br>otro tipo de identificación.<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>300 cuando se utilice código “05” en el campo denominado “Tipo de<br>identificación del emisor.” para FEC.|4|4|2|4<br>4|4|4|
|_> Telefono_|Telefono|ComplexType||▪Tipo complejopara un número telefónico. Es opcional.|3|3|3|3<br>3|3|4|
|> > CodigoPais|Código del País|Integer|3|▪En el caso que se cuente con un número de teléfono debe indicarse.<br>▪Validación: Deberá contener mínimo 1 dígitoyun máximo de 3.|1|1|1|1<br>1|1|4|
|> > NumTelefono|Número telefónico|Integer|20|▪En el caso que se cuente con un número de teléfono debe indicarse.<br>▪Validación: Deberá contener mínimo 8 dígitos y un máximo de 20.<br>excepto en aquellos casos que se posea un número telefónico<br>especial, por ejemplo, el 911.|1|1|1|1<br>1|1|4|
|> CorreoElectronico {1,4}|Dirección del correo<br>electrónico del emisor|String|160|▪Se puede incluir un máximo de 4 direcciones de correo.<br>▪Debe cumplir con la siguiente estructura:<br>^\\s*(([^<>()\\[\\]\\.,;:\\s@\\\"]+(\\.[^<>()\\[\\]\\.,;:\\s@\\\"]+)*)|(\\\".+\\\"))@<br>(([^<>()\\[\\]\\.,;:\\s@\\\"]+\\.)+[^<>()\\[\\]\\.,;:\\s@\\\"]{0,})\\s*$ ▪Validación: Deberá Cumplir con el formato indicado, caso contrario<br>se rechazará el comprobante.|1|1|2|1<br>2|2|1|
|Receptor|Receptor del<br>comprobante|ComplexType||▪Tipo complejo que contiene los datos del receptor del comprobante|1|2|1|2<br>2|2|1|
|> Nombre|<br>Nombre o razón social<br>del Receptor|String|100|▪Validación: Deberá contener mínimo 3 caracteres y un máximo de<br>100.|1|1|1|1<br>1|1|1|
|> Identificacion|Identificación|ComplexType||▪Tipo complejo que contiene los datos de identificación del receptor|1|1|1|2<br>2|2|1|
|> > Tipo|Tipo de identificación<br>del receptor|String|2|▪Ver nota 4. Es un campo fijo de dos posiciones.<br>▪Este campo será de condición obligatoria, cuando se posea<br>información<br>en<br>el<br>nodo<br>“Número<br>de<br>cédula<br>física/<br>jurídica/NITE/DIMEX, Extranjero no domiciliado, del receptor.<br>▪Validación: El uso del código para el**Extranjero no domiciliado**: se<br>permitirá, en la FEE, TE, NC y ND.<br>En FE, se permitirá únicamente cuando la condición de la venta sea<br>código 12 “Venta de Mercancía No Nacionalizada” de la nota 5. En<br>estos casos se deberá indicar en el apartado, “Información de<br>Referencia” los datos del documento de respaldo de no indicarse se<br>rechazará el comprobante electrónico.<br>En la FEC y el REP se rechazará el uso de este código.|1|1|1|1<br>1|1|1|



Página **22** de **99** 


<!-- página 23 -->

|**Etiueta**|**Nombre**|**Tio**|**Tamaño**|**Descrición**||**C**|**ondic**|**ión del Cam**|**po**||
|---|---|---|---|---|---|---|---|---|---|---|
|**q**||**p**||**p**|**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > Numero|Número de cédula<br>física/<br>jurídica/NITE/DIMEX/<br>Extranjero No<br>Domiciliado, del<br>receptor|String|20|▪Este campo será de condición obligatoria, cuando se posea<br>información en el nodo “Tipo de identificación del receptor.<br>▪**Formato**:<br>La “Cédula física” debe de contener 9 dígitos, sin cero al inicio y<br>sin guiones.<br>La “cédula de personas Jurídicas” debe contener 10 caracteres<br>y sin guiones.<br>El “Documento de Identificación Migratorio para Extranjeros<br>(DIMEX)” debe contener 11 o 12 dígitos, sin ceros al inicio y sin<br>guiones.<br>El “Documento de Identificación de la DGT (NITE)” debe<br>contener 10 dígitos y sin guiones.<br>El número de identificación del “Extranjero No Domiciliado”,<br>puede contener hasta un máximo de 20 caracteres (números y<br>letras) en el campo denominado número, de lo contrario se<br>mantienen las longitudes ya establecidas para los números de<br>cédulas<br>▪Validación: Se verificará que el comprobante cumpla con el formato<br>establecido según el tipo de identificación.<br>En FEC, el receptor debe estar inscrito ante la Administración<br>Tributaria<br>En el caso de FE, FEE y TE, de los datos registrados en este campo,<br>se verificará que el número de identificación sea un dato real en los<br>padrones y registros correspondientes, excepto el “Extranjero No<br>Domiciliado” el cual no requiere estar inscrito o empadronado.<br>En el caso de FE, el número de identificación del “Extranjero No<br>Domiciliado” únicamente se permitirá en los Datos del Receptor,<br>cuando en el campo “Condición de la Venta” se haya indicado el<br>código 12 “Venta Mercancía No Nacionalizada”<br>En REP, NC y ND, los datos registrados deben coincidir con el<br>comprobante original.<br>De no cumplirse los puntos anteriores se rechazará el comprobante.|1|1|1|1<br>1|1|1|
|> NombreComercial|Nombre comercial<br>receptor|String|80|▪En el caso que se cuente con nombre comercial debe indicarse. Es<br>opcional<br>▪Validación: Deberá contener mínimo 3 caracteres y un máximo de<br>80.|3|3|3|3<br>3|3|4|
|> Ubicacion|Ubicacion|ComplexType||▪Tipo complejo que contiene el detalle de una ubicación. En caso de<br>contar con domicilio en el país, debe indicarse.<br>En caso de Tiquete electrónico queda como opcional.<br>No aplica para el tipo de identificación de Extranjero No Domiciliado<br>|2|4|2|3<br>2|2|4|
|> > Provincia|Provincia|String|1|Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: Se verificará el cumplimiento de la nota 14.|1|4|1|1<br>1|1|4|
|> > Canton|Cantón|String|2|▪Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: Se verificará el cumplimiento de la nota 14.|1|4|1|1<br>1|1|4|



Página **23** de **99** 


<!-- página 24 -->

|**Etit**|**Nb**|**Ti**|**Tñ**|**Diió**||**C**|**ondic**|**ión del Ca**|**mpo**||
|---|---|---|---|---|---|---|---|---|---|---|
|**quea**|**omre**|**po**|**amao**|**escrpcn**|**FE**|**FEE**|**FEC**|**TE**<br>**NC**|**ND**|**REP**|
|> > Distrito|Distrito|String|2|▪Ver nota 14 y 7. Únicamente permite números.<br>▪Validación: Se verificará el cumplimiento de la nota 14.|1|4|1|1<br>1|1|4|
|> > Barrio|Barrio|String|50|▪Debe de detallarse el nombre del barrio del receptor.<br>▪Deberá contener mínimo 5 caracteresyun máximo de 50.|3|4|3|2<br>2|2|4|
|> > OtrasSenas|Otras señas|String|160|▪Debe de indicarse lo más exacta posible.<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>160.|1|4|1|1<br>1|1|4|
|> OtrasSenasExtranjero|Otras señas<br>Extranjero|String|300|▪Campo para incluir la dirección en el extranjero, en caso de<br>requerirlo. En FE se permitirá este campo para el tipo de identificación<br>de Extranjero No Domiciliado cuando se utilice el código “05” de la<br>nota 4. en el campo denominado “Tipo de identificación del receptor.”<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>300. Cuando se utilice código “05” en el campo denominado “Tipo de<br>identificación del receptor.”<br>Este campo se rechazará en FEC.|2|2|~~4~~|3<br>2|2|4|
|_>_Telefono|Telefono|ComplexType||▪Tipo complejo para un número telefónico. Es opcional.|3|3|3|3<br>3|3|4|
|> > CodigoPais|Código del País|Integer|3|▪En el caso que se cuente con un número de teléfono debe indicarse.<br>▪Validación: Deberá contener mínimo 1 digito y un máximo de 3.|1|1|1|1<br>1|1|4|
|||||▪En el caso que se cuente con un número de teléfono debe indicarse.|||||||
|> > NumTelefono|Número telefónico|Integer|20|▪Validación: Deberá contener mínimo 8 dígitos y un máximo de 20,<br>excepto en aquellos casos que se posea un número telefónico<br>especial, por ejemplo, el 911.|1|1|1|1<br>1|1|4|
|> CorreoElectronico|Dirección del correo<br>electrónico del<br>receptor|String|160|▪Este campo será de condición obligatoria, cuando el cliente lo<br>requiera.<br>▪Debe cumplir con la siguiente estructura:<br>^\\s*(([^<>()\\[\\]\\.,;:\\s@\\\"]+(\\.[^<>()\\[\\]\\.,;:\\s@\\\"]+)*)|(\\\".+\\\"))@<br>(([^<>()\\[\\]\\.,;:\\s@\\\"]+\\.)+[^<>()\\[\\]\\.,;:\\s@\\\"]{0,})\\s*$ ▪Validación: Deberá de cumplir con el formato indicado, caso<br>contrario se rechazará el comprobante.|2|2|2|2<br>2|2|2|
|CondicionVenta|Condiciones de la<br>venta|String|2|▪Ver notas 5 y 7. Es un campo fijo de dos posiciones<br>▪Validación: Cumplimiento de la Nota 5.<br>▪El código 12 de la nota 5, sobre “Venta de Mercancía No<br>Nacionalizada”, únicamente será permitido en el comprobante<br>Factura Electrónica, caso contrario se rechazará el comprobante<br>electrónico.<br>Los códigos, 09 y 11, de la nota 5, sobre pagos de servicios prestado al<br>Estado y Ventas a Crédito en IVA a 90 días, se utilizarán únicamente en<br>Recibos Electrónicos de Pago. Estos serán los únicos códigos permitidos<br>endicho ComprobanteElectrónico.|1|1|1|1<br>1|1|1|



Página **24** de **99** 


<!-- página 25 -->

|**Etiqueta**|**Nombre**|**Tipo**|**Tamaño**<br>**Descripción**|**C**<br>**FE**<br>**FEE**|**ondici**<br>**FEC**|**ón del C**<br>**TE**<br>**N**|**am**<br>**C**|**po**<br>**ND**|**REP**|
|---|---|---|---|---|---|---|---|---|---|
|CondicionVentaOtros|Detalle Condicion de<br>la Venta OTRO|String|100<br>▪Será obligatorio en caso de utilizar el código 99 de “Otros” de la nota<br>5. Se debe describir puntualmente la condición de la venta utilizada.<br>▪Validación: Deberá contener mínimo 5 caracteres y un máximo de<br>100.|2<br>2|2|2<br>|2|2|4|
|PlazoCredito|Plazo del crédito|Integer|5<br>▪Este campo será de condición obligatoria, cuando la condición de la<br>venta del producto o prestación de servicio sea código 02<br>correspondiente a Crédito, o código 10 correspondiente a "Venta a<br>crédito en IVA hasta 90 días" el mismo se debe de expresar en días.<br>▪Validación: Deberá contener mínimo 1 número entero y un máximo<br>de 5.<br>▪Se deberá incluir un valor mayor a “cero”. Caso contrario se<br>rechazará el comprobante.|2<br>2|2|2<br>|2|2|4|



Página **25** de **99** 


<!-- página 26 -->
