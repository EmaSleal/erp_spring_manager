package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.configuracion.service.ParametroSistemaService;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.Control;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.MovimientoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.service.CalculadoraImpuestoService;
import api.astro.whats_orders_manager.modules.politicas.PoliticaImpuestoVenta;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.model.RegimenTributario;
import api.astro.whats_orders_manager.modules.regimen.repository.RegimenTributarioRepository;
import api.astro.whats_orders_manager.modules.regimen.service.ConsultaDocumentosPorFecha;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * T-068 (ADR-082 §2): el paquete contable se arma con datos reales (H2): orden de las hojas, diario, mayor, valores de
 * los estados, celdas numéricas con formato, pie de control, Conciliación (todo OK con datos consistentes y DIFERENCIA
 * con la foto de un mes cerrado si se altera un detalle) y la hoja de IVA solo con los meses del régimen general.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-only",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@Import({CalculoContableService.class, PaqueteContableService.class, ConciliacionContable.class, IvaPorTarifaService.class,
        PoliticaRegimenReporte.class, RegimenTributarioService.class, CalculadoraImpuestoService.class,
        PoliticaImpuestoVenta.class, PaqueteContableJpaTest.RelojFijo.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("T-068 — paquete contable: hojas, valores, formato, pie y conciliación (H2)")
class PaqueteContableJpaTest {

    private static final LocalDate NOV_INICIO = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_FIN = LocalDate.of(2026, 11, 30);
    private static final LocalDateTime GENERADO = LocalDateTime.of(2026, 11, 29, 10, 30, 15);
    private static final String FORMATO = "₡#,##0.00";

    @TestConfiguration
    static class RelojFijo {
        @Bean
        @Primary
        Clock clock() {
            return Clock.fixed(GENERADO.atZone(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
        }
    }

    @Autowired private PaqueteContableService paquete;
    @Autowired private CalculoContableService calculo;
    @Autowired private AsientoContableRepository asientoRepository;
    @Autowired private DetalleAsientoRepository detalleRepository;
    @Autowired private CuentaContableRepository cuentaRepository;
    @Autowired private PeriodoContableRepository periodoRepository;
    @Autowired private PeriodoContableFotoRepository fotoRepository;
    @Autowired private CierreAnualRepository cierreAnualRepository;
    @Autowired private ParametroContableRepository parametroContableRepository;
    @Autowired private RegimenTributarioRepository regimenRepository;
    @Autowired private RegimenTributarioService regimenService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private UsuarioActividadService actividadService;
    @MockitoBean private ConsultaDocumentosPorFecha documentos;
    @MockitoBean private ParametroSistemaService parametros;

    private TransactionTemplate tx;
    private CuentaContable caja;
    private CuentaContable capital;
    private CuentaContable ventas;
    private CuentaContable gasto;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
        when(parametros.obtenerValorDecimal(any(), any())).thenReturn(new BigDecimal("13"));
        tx.executeWithoutResult(s -> {
            caja = cuenta("1.1.01", TipoCuenta.ACTIVO);
            capital = cuenta("3.1.01", TipoCuenta.CAPITAL);
            ventas = cuenta("4.1.01", TipoCuenta.INGRESO);
            gasto = cuenta("5.1.01", TipoCuenta.EGRESO);
            asiento("ASI-2026-0001", LocalDate.of(2026, 10, 15), EstadoAsiento.CONTABILIZADO, caja, capital, "1000.00");
            asiento("ASI-2026-0003", LocalDate.of(2026, 11, 10), EstadoAsiento.CONTABILIZADO, gasto, caja, "200.00");
            asiento("ASI-2026-0002", LocalDate.of(2026, 11, 5), EstadoAsiento.CONTABILIZADO, caja, ventas, "500.00");
            asiento("ASI-2026-0004", LocalDate.of(2026, 11, 12), EstadoAsiento.BORRADOR, gasto, caja, "999.00");
            asiento("ASI-2026-0005", LocalDate.of(2026, 12, 2), EstadoAsiento.CONTABILIZADO, caja, ventas, "100.00");
        });
        sembrarRegimenes(Regimen.GENERAL, LocalDate.of(2026, 9, 1), null, null);
    }

    @AfterEach
    void limpiar() {
        tx.executeWithoutResult(s -> {
            fotoRepository.deleteAllInBatch();
            periodoRepository.deleteAllInBatch();
            cierreAnualRepository.deleteAllInBatch();
            parametroContableRepository.deleteAllInBatch();
            detalleRepository.deleteAllInBatch();
            asientoRepository.deleteAllInBatch();
            cuentaRepository.deleteAllInBatch();
            regimenRepository.deleteAllInBatch();
        });
        regimenService.invalidarCache();
    }

    @Test
    @DisplayName("las hojas salen en orden: Conciliación, Diario, Mayor, comprobación, resultados, Balance General e IVA por tarifa")
    void ordenDeHojas() throws IOException {
        try (Workbook libro = leer(NOV_INICIO, NOV_FIN)) {
            assertThat(nombres(libro)).containsExactly("Conciliación", "Diario", "Mayor", "Balance de comprobación",
                "Estado de resultados", "Balance General", "IVA por tarifa");
        }
    }

    @Test
    @DisplayName("el diario trae solo asientos CONTABILIZADOS del rango, una fila por línea, por fecha y número")
    void diarioOrdenadoYSoloContabilizados() {
        PaqueteContableDatos datos = paquete.armar(NOV_INICIO, NOV_FIN);
        assertThat(datos.diario()).extracting(PaqueteContableDatos.FilaDiario::numero)
            .containsExactly("ASI-2026-0002", "ASI-2026-0002", "ASI-2026-0003", "ASI-2026-0003");
        assertThat(datos.cantidadAsientos()).isEqualTo(2);
        assertThat(datos.diario().get(0).cuentaCodigo()).isEqualTo("1.1.01");
        assertThat(datos.diario().get(0).tipo()).isEqualTo("MANUAL");
    }

    @Test
    @DisplayName("el mayor trae saldo inicial al día anterior, movimientos y saldo final como el libro mayor de la vista")
    void mayorIgualAlLibroMayor() {
        PaqueteContableDatos datos = paquete.armar(NOV_INICIO, NOV_FIN);
        var mayorCaja = datos.mayor().stream().filter(m -> m.codigo().equals("1.1.01")).findFirst().orElseThrow();
        List<MovimientoCuenta> libro = calculo.obtenerLibroMayor(caja.getIdCuenta(), NOV_INICIO, NOV_FIN);
        assertThat(mayorCaja.saldoInicial()).isEqualByComparingTo("1000.00");
        assertThat(mayorCaja.saldoFinal()).isEqualByComparingTo(libro.get(libro.size() - 1).getSaldo()).isEqualByComparingTo("1300.00");
        assertThat(mayorCaja.movimientos()).hasSize(2);
        // una cuenta sin movimientos pero con saldo al día anterior también aparece
        var mayorCapital = datos.mayor().stream().filter(m -> m.codigo().equals("3.1.01")).findFirst().orElseThrow();
        assertThat(mayorCapital.movimientos()).isEmpty();
        assertThat(mayorCapital.saldoInicial()).isEqualByComparingTo("-1000.00");
        assertThat(mayorCapital.saldoFinal()).isEqualByComparingTo("-1000.00");
    }

    @Test
    @DisplayName("comprobación, estado de resultados y balance general traen los mismos valores que los servicios")
    void estadosIgualAlosServicios() throws IOException {
        PaqueteContableDatos datos = paquete.armar(NOV_INICIO, NOV_FIN);
        List<SaldoCuenta> comprobacion = calculo.generarBalanceComprobacion(NOV_INICIO, NOV_FIN);
        assertThat(datos.comprobacion()).extracting(s -> s.getCuenta().getCodigo() + s.getDebe() + s.getHaber())
            .containsExactlyElementsOf(comprobacion.stream().map(s -> s.getCuenta().getCodigo() + s.getDebe() + s.getHaber()).toList());
        assertThat(datos.resultados().get("utilidad")).isEqualTo(calculo.generarEstadoResultados(NOV_INICIO, NOV_FIN).get("utilidad"));
        assertThat(datos.balance().get("totalPasivosCapital")).isEqualTo(calculo.generarBalanceGeneral(NOV_FIN).get("totalPasivosCapital"));

        try (Workbook libro = leer(NOV_INICIO, NOV_FIN)) {
            Sheet bg = libro.getSheet("Balance General");
            assertThat(valorDeFila(bg, "Resultados de ejercicios anteriores sin cerrar")).isEqualTo(0.0);
            assertThat(valorDeFila(bg, "Utilidad (pérdida) del ejercicio")).isEqualTo(300.0);
            assertThat(valorDeFila(bg, "Total activos")).isEqualTo(1300.0);
            assertThat(valorDeFila(bg, "Total pasivos + capital + resultados")).isEqualTo(1300.0);
            assertThat(valorDeFila(libro.getSheet("Estado de resultados"), "Utilidad (pérdida) del período")).isEqualTo(300.0);
        }
    }

    @Test
    @DisplayName("los montos son celdas numéricas con formato ₡#,##0.00 y cada hoja lleva el pie de control")
    void celdasNumericasYPie() throws IOException {
        try (Workbook libro = leer(NOV_INICIO, NOV_FIN)) {
            int numericas = 0;
            for (Sheet hoja : libro) {
                for (Row fila : hoja) {
                    for (Cell celda : fila) {
                        if (celda.getCellType() == CellType.NUMERIC) {
                            numericas++;
                            assertThat(celda.getCellStyle().getDataFormatString()).as(hoja.getSheetName()).isEqualTo(FORMATO);
                        }
                    }
                }
                List<String> textos = textos(hoja);
                assertThat(textos).as(hoja.getSheetName()).contains("Rango: 2026-11-01 a 2026-11-30",
                    "Asientos contabilizados: 2", "Generado: 2026-11-29 10:30:15", "Usuario: contador@test",
                    "Versión de la aplicación: 9.9.9");
            }
            assertThat(numericas).isGreaterThan(20);
            Row primera = libro.getSheet("Diario").getRow(3);
            assertThat(primera.getCell(6).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(primera.getCell(6).getNumericCellValue()).isEqualTo(500.0);
        }
    }

    @Test
    @DisplayName("con datos consistentes todos los controles de la Conciliación están OK")
    void controlesOk() {
        PaqueteContableDatos datos = paquete.armar(NOV_INICIO, NOV_FIN);
        assertThat(datos.controles()).extracting(Control::estado).containsOnly("OK");
        assertThat(datos.controles()).extracting(Control::nombre).contains("Diario: debe = haber",
            "Mayor: movimientos por cuenta = comprobación por cuenta",
            "IVA de ventas recalculado = IVA registrado en facturas 11-2026");
    }

    @Test
    @DisplayName("un mes cerrado con la foto consistente: «Foto del cierre 11-2026» OK; con un detalle alterado, DIFERENCIA con la cuenta")
    void fotoDelCierre() {
        cerrarNoviembre();
        PaqueteContableDatos ok = paquete.armar(NOV_INICIO, NOV_FIN);
        assertThat(ok.controles()).filteredOn(c -> c.nombre().equals("Foto del cierre 11-2026")).singleElement()
            .satisfies(c -> assertThat(c.estado()).isEqualTo("OK"));

        jdbc.update("UPDATE detalles_asiento SET debe = debe + 50 WHERE cuenta_id = ? AND debe > 0 AND asiento_id = "
            + "(SELECT id FROM asientos_contables WHERE numero = 'ASI-2026-0003')", gasto.getIdCuenta());
        PaqueteContableDatos roto = paquete.armar(NOV_INICIO, NOV_FIN);
        Control foto = roto.controles().stream().filter(c -> c.nombre().equals("Foto del cierre 11-2026")).findFirst().orElseThrow();
        assertThat(foto.estado()).isEqualTo("DIFERENCIA");
        assertThat(foto.detalle()).anyMatch(d -> d.startsWith("5.1.01"));
        assertThat(foto.detalle()).noneMatch(d -> d.startsWith("1.1.01"));
    }

    @Test
    @DisplayName("de noviembre 2026 a enero 2027 la hoja IVA por tarifa solo trae noviembre y diciembre (enero es simplificado)")
    void ivaSoloMesesGenerales() throws IOException {
        sembrarRegimenes(Regimen.GENERAL, LocalDate.of(2026, 9, 1), Regimen.SIMPLIFICADO, LocalDate.of(2027, 1, 1));
        try (Workbook libro = leer(NOV_INICIO, LocalDate.of(2027, 1, 31))) {
            Sheet iva = libro.getSheet("IVA por tarifa");
            assertThat(iva).isNotNull();
            List<String> meses = new ArrayList<>();
            for (Row fila : iva) {
                if (fila.getRowNum() >= 3 && fila.getCell(0) != null && fila.getCell(0).getStringCellValue().matches("\\d\\d-\\d{4}")) {
                    meses.add(fila.getCell(0).getStringCellValue());
                }
            }
            assertThat(meses).containsOnly("11-2026", "12-2026").contains("11-2026", "12-2026");
            assertThat(meses.stream().filter("11-2026"::equals).count()).isGreaterThanOrEqualTo(1);
            assertThat(meses.stream().filter("12-2026"::equals).count()).isGreaterThanOrEqualTo(1);
            assertThat(textos(iva)).contains("Ventas: facturas con asiento de venta del mes; las notas de crédito se restan en su mes de atribución");
        }
    }

    @Test
    @DisplayName("si todo el rango es simplificado o sin régimen definido, no se genera la hoja IVA por tarifa")
    void sinHojaIvaSiNoHayMesesGenerales() throws IOException {
        sembrarRegimenes(Regimen.SIMPLIFICADO, LocalDate.of(2026, 1, 1), null, null);
        try (Workbook libro = leer(NOV_INICIO, NOV_FIN)) {
            assertThat(nombres(libro)).doesNotContain("IVA por tarifa").hasSize(6);
        }
        tx.executeWithoutResult(s -> regimenRepository.deleteAllInBatch());
        regimenService.invalidarCache();
        assertThat(paquete.armar(NOV_INICIO, NOV_FIN).iva()).isNull();
    }

    @Test
    @DisplayName("T-069 criterios 4, 6, 8–11: cierre anual 2026 con utilidad, Balance 2026/2027, ER, foto 12-2026, paquete OK y reversión")
    void cierreAnual2026_utilidadBalanceErFotoPaqueteYReversion() {
        CuentaContable[] cuentasCierre = prepararCuentasYMesesParaCierre2026();
        CuentaContable cta3301 = cuentasCierre[0];
        CuentaContable cta3201 = cuentasCierre[1];
        // Venta en 2027 (₡250) para verificar Balance al 2027-06-30
        tx.executeWithoutResult(s ->
            asiento("ASI-2027-0001", LocalDate.of(2027, 3, 10), EstadoAsiento.CONTABILIZADO, caja, ventas, "250.00"));

        CierreAnualService cierreService = crearCierreAnualService();
        CierreAnual cierre = tx.execute(s -> cierreService.cerrar(2026, 1, "Emanuel"));

        assertThat(cierre.getEstado()).isEqualTo(EstadoCierreAnual.VIGENTE);
        // Utilidad 2026: 500 (nov) + 100 (dic) - 200 (gasto nov) = 400
        assertThat(cierre.getResultadoNeto()).isEqualByComparingTo("400.00");

        // Cuentas de resultado en 0 al 31-12-2026; 3.3.01 en 400 al 31-12 y 0 al 01-01; 3.2.01 en 400 al 01-01
        assertThat(calculo.calcularSaldoCuenta(ventas.getIdCuenta(), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("0.00");
        assertThat(calculo.calcularSaldoCuenta(gasto.getIdCuenta(), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("0.00");
        assertThat(calculo.calcularSaldoCuenta(cta3301.getIdCuenta(), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("-400.00");
        assertThat(calculo.calcularSaldoCuenta(cta3301.getIdCuenta(), LocalDate.of(2027, 1, 1))).isEqualByComparingTo("0.00");
        assertThat(calculo.calcularSaldoCuenta(cta3201.getIdCuenta(), LocalDate.of(2027, 1, 1))).isEqualByComparingTo("-400.00");

        // Criterio 9: Balance General al 2026-12-31 y 2027-06-30 cuadran; ER 2026 muestra 400 (no 0)
        var bg2026 = calculo.generarBalanceGeneral(LocalDate.of(2026, 12, 31));
        assertThat((BigDecimal) bg2026.get("totalActivos")).isEqualByComparingTo("1400.00");
        assertThat((BigDecimal) bg2026.get("totalPasivosCapital")).isEqualByComparingTo("1400.00");

        var bg2027 = calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30));
        assertThat((BigDecimal) bg2027.get("totalActivos")).isEqualByComparingTo("1650.00");
        assertThat((BigDecimal) bg2027.get("totalPasivosCapital")).isEqualByComparingTo("1650.00");
        assertThat((BigDecimal) bg2027.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) bg2027.get("utilidadEjercicio")).isEqualByComparingTo("250.00");
        @SuppressWarnings("unchecked")
        List<SaldoCuenta> cap2027 = (List<SaldoCuenta>) bg2027.get("capital");
        assertThat(cap2027).anySatisfy(sc -> {
            assertThat(sc.getCuenta().getCodigo()).isEqualTo("3.2.01");
            assertThat(sc.getSaldo()).isEqualByComparingTo("400.00");
        });

        var er2026 = calculo.generarEstadoResultados(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        assertThat((BigDecimal) er2026.get("utilidad")).isEqualByComparingTo("400.00");
        assertThat(calculo.calcularUtilidadOperativa(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
            .isEqualByComparingTo("400.00");

        // Criterios 10 y 11: paquete de 2026-12 incluye CIERRE en Diario/Mayor/Comprobación y TODOS los controles en OK
        PaqueteContableDatos datosDic = paquete.armar(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(datosDic.diario()).anyMatch(f -> "CIERRE".equals(f.tipo()));
        assertThat(datosDic.controles()).allMatch(Control::ok);
        assertThat(datosDic.controles()).anyMatch(c -> "Foto del cierre 12-2026".equals(c.nombre()) && c.ok());
        assertThat(datosDic.controles()).anyMatch(c -> "Cierre anual 2026".equals(c.nombre()) && c.ok());

        // Criterio 6: reversión y nuevo cierre posterior
        CierreAnual revertido = tx.execute(s -> cierreService.revertir(2026, "Ajuste tardío de auditoría", 1, "Emanuel"));
        assertThat(revertido.getEstado()).isEqualTo(EstadoCierreAnual.REVERTIDO);
        var bgPostRev = calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30));
        assertThat((BigDecimal) bgPostRev.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("400.00");
        assertThat((BigDecimal) bgPostRev.get("totalActivos")).isEqualByComparingTo((BigDecimal) bgPostRev.get("totalPasivosCapital"));

        CierreAnual recerrado = tx.execute(s -> cierreService.cerrar(2026, 1, "Emanuel"));
        assertThat(recerrado.getEstado()).isEqualTo(EstadoCierreAnual.VIGENTE);
    }

    @Test
    @DisplayName("T-069 criterio 4 (pérdida): cierre anual con pérdida traslada saldo deudor a 3.2.01 y balance cuadra")
    void cierreAnual2026_conPerdida_cuadraEn2026Y2027() {
        // Agregar gasto de ₡700 en diciembre para terminar 2026 con pérdida de -300 (600 ingresos - 900 egresos)
        tx.executeWithoutResult(s ->
            asiento("ASI-2026-0006", LocalDate.of(2026, 12, 10), EstadoAsiento.CONTABILIZADO, gasto, caja, "700.00"));
        CuentaContable[] cuentasCierre = prepararCuentasYMesesParaCierre2026();
        CuentaContable cta3301 = cuentasCierre[0];
        CuentaContable cta3201 = cuentasCierre[1];

        CierreAnualService cierreService = crearCierreAnualService();
        CierreAnual cierre = tx.execute(s -> cierreService.cerrar(2026, 1, "Emanuel"));

        assertThat(cierre.getResultadoNeto()).isEqualByComparingTo("-300.00");
        assertThat(calculo.calcularSaldoCuenta(cta3301.getIdCuenta(), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("300.00");
        assertThat(calculo.calcularSaldoCuenta(cta3301.getIdCuenta(), LocalDate.of(2027, 1, 1))).isEqualByComparingTo("0.00");
        assertThat(calculo.calcularSaldoCuenta(cta3201.getIdCuenta(), LocalDate.of(2027, 1, 1))).isEqualByComparingTo("300.00");

        var bg2027 = calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30));
        assertThat((BigDecimal) bg2027.get("totalActivos")).isEqualByComparingTo("700.00");
        assertThat((BigDecimal) bg2027.get("totalPasivosCapital")).isEqualByComparingTo("700.00");
        assertThat((BigDecimal) bg2027.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("0.00");
    }

    private CierreAnualService crearCierreAnualService() {
        Clock reloj2027 = Clock.fixed(LocalDate.of(2027, 1, 15).atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
        NumeracionDocumentos numeracion = NumeracionDocumentos.enMemoria();
        for (int i = 0; i < 20; i++) {
            numeracion.asiento(LocalDate.of(2026, 1, 1));
            numeracion.asiento(LocalDate.of(2027, 1, 1));
        }
        return new CierreAnualService(cierreAnualRepository, periodoRepository, asientoRepository, detalleRepository,
            cuentaRepository, parametroContableRepository, new ValidadorPeriodoAsiento(periodoRepository),
            numeracion, actividadService, reloj2027);
    }

    private CuentaContable[] prepararCuentasYMesesParaCierre2026() {
        CuentaContable[] resultado = new CuentaContable[2];
        tx.executeWithoutResult(s -> {
            CuentaContable cta3301 = cuenta("3.3.01", TipoCuenta.CAPITAL);
            CuentaContable cta3201 = cuenta("3.2.01", TipoCuenta.CAPITAL);
            resultado[0] = cta3301;
            resultado[1] = cta3201;
            parametroContableRepository.save(ParametroContable.builder()
                .clave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO).cuentaContable(cta3301).build());
            parametroContableRepository.save(ParametroContable.builder()
                .clave(CierreAnualService.CLAVE_UTILIDADES_RETENIDAS).cuentaContable(cta3201).build());
            for (int mes : List.of(10, 11, 12)) {
                PeriodoContable p = periodoRepository.save(PeriodoContable.builder().anio(2026).mes(mes)
                    .estado(EstadoPeriodoContable.CERRADO).build());
                LocalDate ini = LocalDate.of(2026, mes, 1);
                LocalDate fin = ini.withDayOfMonth(ini.lengthOfMonth());
                List<SaldoCuenta> bal = calculo.generarBalanceComprobacionSinCierreAnual(ini, fin);
                BigDecimal debe = BigDecimal.ZERO;
                BigDecimal haber = BigDecimal.ZERO;
                for (SaldoCuenta sc : bal) {
                    fotoRepository.save(PeriodoContableFoto.builder().periodo(p).cuentaId(sc.getCuenta().getIdCuenta())
                        .cuentaCodigo(sc.getCuenta().getCodigo()).cuentaNombre(sc.getCuenta().getNombre())
                        .totalDebe(sc.getDebe()).totalHaber(sc.getHaber()).saldo(sc.getSaldo())
                        .saldoDeudor(sc.getSaldoDeudor()).saldoAcreedor(sc.getSaldoAcreedor()).fechaFoto(GENERADO).build());
                    debe = debe.add(sc.getDebe());
                    haber = haber.add(sc.getHaber());
                }
                fotoRepository.save(PeriodoContableFoto.builder().periodo(p).esTotalGeneral(true).cuentaNombre("TOTAL")
                    .totalDebe(debe).totalHaber(haber).saldo(debe.subtract(haber)).saldoDeudor(debe).saldoAcreedor(haber)
                    .fechaFoto(GENERADO).build());
            }
        });
        return resultado;
    }

    // ------------------------------------------------------------------ apoyo

    private Workbook leer(LocalDate desde, LocalDate hasta) throws IOException {
        byte[] xlsx = PaqueteContableXlsx.generar(paquete.armar(desde, hasta), GENERADO, "contador@test", "9.9.9");
        return new XSSFWorkbook(new ByteArrayInputStream(xlsx));
    }

    private static List<String> nombres(Workbook libro) {
        List<String> nombres = new ArrayList<>();
        libro.forEach(h -> nombres.add(h.getSheetName()));
        return nombres;
    }

    private static List<String> textos(Sheet hoja) {
        List<String> textos = new ArrayList<>();
        for (Row fila : hoja) {
            for (Cell celda : fila) {
                if (celda.getCellType() == CellType.STRING) {
                    textos.add(celda.getStringCellValue());
                }
            }
        }
        return textos;
    }

    /** Valor numérico de la celda a la derecha de la etiqueta (columna 1) en la hoja de estados. */
    private static double valorDeFila(Sheet hoja, String etiqueta) {
        for (Row fila : hoja) {
            Cell c = fila.getCell(1);
            if (c != null && c.getCellType() == CellType.STRING && c.getStringCellValue().equals(etiqueta)) {
                return fila.getCell(2).getNumericCellValue();
            }
        }
        throw new AssertionError("No hay fila «" + etiqueta + "» en " + hoja.getSheetName());
    }

    private void cerrarNoviembre() {
        tx.executeWithoutResult(s -> {
            PeriodoContable p = periodoRepository.save(PeriodoContable.builder().anio(2026).mes(11)
                .estado(EstadoPeriodoContable.CERRADO).build());
            List<SaldoCuenta> balance = calculo.generarBalanceComprobacion(NOV_INICIO, NOV_FIN);
            BigDecimal debe = BigDecimal.ZERO;
            BigDecimal haber = BigDecimal.ZERO;
            for (SaldoCuenta sc : balance) {
                fotoRepository.save(PeriodoContableFoto.builder().periodo(p).cuentaId(sc.getCuenta().getIdCuenta())
                    .cuentaCodigo(sc.getCuenta().getCodigo()).cuentaNombre(sc.getCuenta().getNombre())
                    .totalDebe(sc.getDebe()).totalHaber(sc.getHaber()).saldo(sc.getSaldo())
                    .saldoDeudor(sc.getSaldoDeudor()).saldoAcreedor(sc.getSaldoAcreedor()).fechaFoto(GENERADO).build());
                debe = debe.add(sc.getDebe());
                haber = haber.add(sc.getHaber());
            }
            fotoRepository.save(PeriodoContableFoto.builder().periodo(p).esTotalGeneral(true).cuentaNombre("TOTAL")
                .totalDebe(debe).totalHaber(haber).saldo(debe.subtract(haber)).saldoDeudor(debe).saldoAcreedor(haber)
                .fechaFoto(GENERADO).build());
        });
    }

    private void sembrarRegimenes(Regimen primero, LocalDate desde, Regimen segundo, LocalDate desde2) {
        tx.executeWithoutResult(s -> {
            regimenRepository.deleteAllInBatch();
            regimenRepository.flush();
            regimenRepository.save(RegimenTributario.builder().regimen(primero).vigenteDesde(desde).fechaRegistro(GENERADO).build());
            if (segundo != null) {
                regimenRepository.save(RegimenTributario.builder().regimen(segundo).vigenteDesde(desde2).fechaRegistro(GENERADO).build());
            }
        });
        regimenService.invalidarCache();
    }

    private void asiento(String numero, LocalDate fecha, EstadoAsiento estado, CuentaContable debe, CuentaContable haber, String monto) {
        AsientoContable a = new AsientoContable();
        a.setNumero(numero);
        a.setFecha(fecha);
        a.setConcepto("Asiento " + numero);
        a.setTipo(TipoAsiento.MANUAL);
        a.setEstado(estado);
        a.agregarDetalle(linea(debe, monto, "0.00"));
        a.agregarDetalle(linea(haber, "0.00", monto));
        asientoRepository.save(a);
    }

    private static DetalleAsiento linea(CuentaContable cuenta, String debe, String haber) {
        DetalleAsiento d = new DetalleAsiento();
        d.setCuenta(cuenta);
        d.setDebe(new BigDecimal(debe));
        d.setHaber(new BigDecimal(haber));
        d.setDescripcion("Línea " + cuenta.getCodigo());
        return d;
    }

    private CuentaContable cuenta(String codigo, TipoCuenta tipo) {
        CuentaContable c = new CuentaContable();
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setTipo(tipo);
        c.setNivel(4);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return cuentaRepository.save(c);
    }
}
