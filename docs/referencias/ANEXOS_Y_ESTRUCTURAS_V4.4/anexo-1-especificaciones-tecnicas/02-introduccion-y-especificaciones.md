# I-II. Introducción y especificaciones técnicas

> Páginas 14–18 del PDF original.

###### **I. Introducción** 

En la definición del contenido del presente documento, se ha considerado tanto la necesidad desde el punto de vista tributario, como comercial. El objetivo es tener un documento que sea un instrumento adecuado para el respaldo de la transacción, desde el punto de vista de las partes y que contenga la información que se requiere para efectos de un control tributario efectivo. En este anexo se describe el formato electrónico de los comprobantes electrónicos definidos en la normativa vigente, así como el formato de los mensajes de confirmación. 

###### **II. Especificaciones técnicas y formato de los comprobantes electrónicos** 

La Dirección General de Tributación (DGT) ha decidido que el formato en que se generarán los documentos tributarios electrónicos sea XML (Extensible Markup Language) o Lenguaje Extensible de “ _Etiquetado_ ”. Este metalenguaje proporciona una forma de aplicar etiquetas para describir las partes que componen un documento, permitiendo además el intercambio de documentos entre diferentes plataformas. 

El tipo de información puede ser alfanumérica, en estos tipos de información el tamaño indicado es el largo máximo. En la información alfanumérica, algunos caracteres como ‘&’ y ‘<’ tienen un significado especial para XML y deben ser reemplazados por la secuencia de escape que el estándar define para dichos caracteres. El algoritmo de Canonicalización debe ser de la versión C14n-20010315 

En la información de tipo numérica, los decimales se separan con punto y no debe separarse los miles con carácter alguno. Adicionalmente, se debe de utilizar el siguiente método de redondeo: 

- Cuando el dígito es menor que 5 y el siguiente decimal es menor que 5, el anterior no se modifica. Ejemplo: 20.203512. Redondeando a 5 decimales se debe tener en cuenta el sexto decimal: 20.20351 **<u>2</u>** ≈ 20.20351. 

- Cuando el dígito es mayor o igual que 5 y el siguiente decimal es mayor o igual que 5, el anterior se incrementa en una unidad. Ejemplo: 20.203518. Redondeando a 5 decimales se debe tener en cuenta el sexto decimal: 20.20351 **<u>8</u>** ≈ 20.20352 

La modalidad tecnológica de transmisión del documento electrónico, desde el emisor al receptor electrónico, debe ser acordada entre ambos, respetando el estándar establecido por la DGT. 

Toda corrección de un documento electrónico debe ser realizada vía nota de crédito o débito electrónica ya que no se permite la modificación ni la eliminación del mismo. 

Página **14** de **99** 


<!-- página 15 -->

Los comprobantes electrónicos están constituidos por los siguientes apartados: 

- **a) Datos de Encabezado** : corresponden a la versión, numeración e identificación del documento electrónico, condiciones de la venta, información del emisor y la información del receptor. 

- **b) Detalle de la Mercancía o Servicio Prestado:** En esta parte se debe detallar una línea por cada artículo, especificando cantidad, valor, impuestos adicionales y valor neto, así como descuentos y recargos que afectan al total del documento y que no se requiere especificar individualmente, así como el monto total de la transacción. 

- **c) Resumen del Comprobante /Total de Comprobante:** Corresponde a la totalización de los montos del comprobante electrónico. 

- **d) Información de Referencia:** Se deben detallar la razón y/o los documentos de referencia, por ejemplo, se debe identificar la factura que se está modificando con una nota de crédito o de débito; y en el caso de comprobantes electrónicos que sustituyen comprobantes físicos emitidos por contingencia, se debe hacer referencia al comprobante provisional. 

- **e) Otros:** comprende la información requerida para las relaciones de comercio electrónico entre las partes, que no contravenga lo establecido en la presente resolución. 

- **f) Mecanismo de Seguridad:** En esta sección se debe incluir la firma digital o el método de seguridad emitido por el Ministerio de Hacienda sobre todo el documento, para garantizar la integridad del mismo. 

**<u>Nota:</u>** Solamente se permite el uso de un mecanismo de seguridad a la vez, no obstante, si el obligado tributario por su giro comercial decide pasarse de un método de seguridad a otro puede hacerlo. 

El formato para los documentos electrónicos es único, así como en su forma electrónica o impresa, lo que los diferencia es la obligatoriedad de los campos según el tipo de documento. Adicionalmente, este documento contempla el formato de los archivos XML de confirmación (aceptación y rechazo) de los comprobantes electrónicos. 

###### **Tipos de Nodos y Campos** 

- **ComplexType** : Permite definir elementos de estructuras complejas, estos contienen otros elementos hijos y atributos 

- **String:** Cadena de caracteres estos pueden ser alfanuméricos 

- **Integer:** Número entero que puede ser aproximadamente en el rango de -2,147,483,648 a +2,147,483,648 

- **Decimal:** Número real que permite controlar la cantidad de dígitos enteros y decimales 

- **DateTime** : Tipo de dato para almacenar fecha y hora, su formato es "YYYY-MM-DD HH:MM:SS" 

- **Alfa Numérico** : Es un formato que puede contener letras y números conjuntamente 

- **PositiveInteger:** Es un entero positivo 

- **AnyOtherType** : En este elemento se puedo ingresar cualquier formato que se necesite 

- **ds:SignatureType:** Tipo que se ampara bajo el w3c (http://www.w3.org/Signature/) que permite la firma del documento XML 

Página **15** de **99** 


<!-- página 16 -->

###### **Condición de los campos** 

Los códigos de condición que se utilizarán para asignar a cada uno de los campos según el comprobante electrónico a utilizar son los siguientes: 

- **Condición 1. Campo Obligatorio:** El dato debe estar en el documento siempre, independiente de las características de la transacción. 

- **Condición 2. Campo Condicional:** El dato no es obligatorio en todos los documentos, pero pasa a ser obligatorio en determinadas operaciones si se cumple una cierta condición o circunstancia especial que posea la transacción. Por ejemplo: 

   - Si hay descuento, se volverá obligatorio el campo “detalle de descuento”. Cuando se aplica un descuento se debe indicar a que corresponde ese descuento. 

   - Si el receptor goza de exoneración, se deberán incluir los datos del beneficio en apartado de exoneraciones. Caso contario no llena este apartado. 

   - `o` Si en la factura se encuentra el dato el mismo debe de existir en las notas de crédito y débito. 

- **Condición 3. Campo Opcional:** Si la persona lo desea puede indicarlo 

- **Condición 4. Campo Inexistente:** No debe de ser utilizado, por ejemplo, exoneraciones en el tipo de comprobante “ _Factura electrónica de Exportación_ ”. 

###### **Tipo de Comprobante Electrónico** 

Para asignar la condición de cada nodo o campo según corresponda, los tipos de comprobantes electrónicos se identificarán en el presente documento de la siguiente manera: 

- **FE:** Factura Electrónica 

- **FEE** : Factura Electrónica Exportación 

- **FEC** : Factura Electrónica Compra 

- **TE:** Tiquete Electrónico 

- **NC** : Nota de Crédito 

- **ND:** Nota de Débito 

- **REP:** Recibo Electrónico de Pago 

Cada tipo de comprobante electrónico tiene su respectivo XML Schema y su etiqueta. Ver nota 2. 

Página **16** de **99** 


<!-- página 17 -->

###### **Validaciones según el nivel:** 

La plataforma de validación verificará los XML en el siguiente orden: 

- **Nivel 1. Cumplimiento de la estructura vigente:** Que el XML tenga los campos establecidos en la estructura vigente. 

No Cumple: Se rechaza XML ➜ Se emite mensaje con detalle de rechazo al sistema emisor. Si cumple: Pasa a la siguiente verificación. 

- **Nivel 2. Cumplimiento con el formato de los campos** : Que los campos cuenten con las características y formatos definidos en la estructura vigente. 

No Cumple: Se rechaza XML ➜ Se emite mensaje con detalle de rechazo al sistema emisor. Si cumple: Pasa a la siguiente verificación. 

- **Nivel 3. Validación de información en la base de datos del Ministerio de Hacienda** : En los campos donde se indique, se verificará que la información del campo en el XML coincida con lo registrado ante la administración de tributaria o en los registros de referencia correspondientes a ese campo. 

No Cumple: Se rechaza XML ➜ Se emite mensaje con detalle de rechazo al sistema emisor. Si cumple:   ➜ Se acepta XML 

- ➜ Se emite mensaje de aceptación al sistema emisor. 

###### **Validaciones Generales** 

Con el fin de poder asegurar un mejor control se implementan las validaciones genéricas de las cuales van aplicar en los casos donde en el campo de regla para la validación aparezca: “ _sin validación_ ” y por lo tanto el campo deberá de realizar la siguiente acción: 

1. Cuando en un campo de la estructura hace referencia a una “ _Nota_ ” del documento de Anexos y estructuras se debe de validar los códigos de esta nota. 

2. Debe de validar los códigos CAByS en los campos lo indique. 

3. Los campos que llevan “ _Cálculos_ ” se debe de cumplir con la fórmula planteada en la descripción, caso contrario se rechaza. 

Página **17** de **99** 


<!-- página 18 -->
