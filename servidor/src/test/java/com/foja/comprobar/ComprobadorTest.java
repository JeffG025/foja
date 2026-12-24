package com.foja.comprobar;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.foja.archivos.Paginas;
import com.foja.archivos.TipoArchivo;
import com.foja.config.Json;
import com.foja.examen.Respuesta;
import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;

class ComprobadorTest {

	private static final LocalDate HOY = LocalDate.parse("2026-12-24");

	static Stream<Path> respuestas() throws IOException {
		return Stream.of("ajuste", "examen").flatMap(c -> listar(Path.of("../documentos", c))).sorted();
	}

	private static Stream<Path> listar(Path carpeta) {
		try {
			return Files.list(carpeta).filter(p -> p.toString().endsWith(".json"));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	// Leídos bien, los 52 documentos no dan avisos, salvo los que traen mal el total
	@ParameterizedTest
	@MethodSource("respuestas")
	void soloAvisaDeLosTotalesMal(Path archivo) throws IOException {
		Respuesta r = Json.MAPPER.readValue(Files.readString(archivo), Respuesta.class);
		List<Aviso> avisos = Comprobador.revisar(r.datos(), HOY);
		if (r.trampa().equals("total mal")) {
			assertThat(avisos).extracting(Aviso::codigo).containsExactly("total-no-cuadra");
		} else {
			assertThat(avisos).isEmpty();
		}
	}

	// El PDF respalda todo lo que de verdad dice, y casi todo se puede señalar
	@ParameterizedTest
	@MethodSource("respuestas")
	void elPdfRespaldaLoLeido(Path archivo) throws IOException {
		Path pdf = Path.of(archivo.toString().replace(".json", ".pdf"));
		if (!Files.exists(pdf)) {
			return;
		}
		DatosFactura d = Json.MAPPER.readValue(Files.readString(archivo), Respuesta.class).datos();
		Testigo testigo = new Testigo(Paginas.preparar(TipoArchivo.PDF, Files.readAllBytes(pdf)).palabras());
		assertThat(testigo.sirve()).isTrue();
		assertThat(testigo.revisar(d)).isEmpty();
		assertThat(testigo.ubicar(d)).containsKeys("proveedor.nombre", "folio", "fecha", "subtotal", "total", "conceptos.0.importe");
	}

	@Test
	void elTestigoNotaUnTotalInventado() throws IOException {
		byte[] pdf = Files.readAllBytes(Path.of("../documentos/ajuste/01-harina.pdf"));
		Testigo testigo = new Testigo(Paginas.preparar(TipoArchivo.PDF, pdf).palabras());
		DatosFactura d = Json.MAPPER.readValue(Files.readString(Path.of("../documentos/ajuste/01-harina.json")), Respuesta.class).datos();
		DatosFactura mentira = new DatosFactura(d.tipo(), new Parte("Harinas Espiga Roja", d.proveedor().idFiscal()), d.receptor(),
				d.folio(), d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(), null, d.subtotal(), null, null,
				new BigDecimal("3357.90"), d.conceptos(), d.impuestos());
		assertThat(testigo.revisar(mentira)).extracting(Aviso::campo).containsExactly("total", "proveedor.nombre");
	}

	@Test
	void diceCuantoFaltaEnElTotal() {
		Aviso aviso = uno(factura("100", "16", "120", "2026-12-01"));
		assertThat(aviso.codigo()).isEqualTo("total-no-cuadra");
		assertThat(aviso.datos()).containsEntry("esperado", "116.00").containsEntry("leido", "120.00").containsEntry("diferencia", "4.00");
	}

	@Test
	void toleraUnCentavoDeRedondeoPeroNoCinco() {
		assertThat(Comprobador.revisar(factura("100", "16", "116.01", "2026-12-01"), HOY)).isEmpty();
		assertThat(uno(factura("100", "16", "116.05", "2026-12-01")).codigo()).isEqualTo("total-no-cuadra");
	}

	@Test
	void avisaSiUnRenglonNoCuadra() {
		DatosFactura d = con(factura("100", "16", "116", "2026-12-01"), new Concepto("Harina", n("3"), null, n("30"), n("100"), null));
		assertThat(uno(d)).extracting(Aviso::codigo, Aviso::campo).containsExactly("renglon-no-cuadra", "conceptos.0.importe");
	}

	@Test
	void avisaSiLosConceptosNoSuman() {
		DatosFactura d = con(factura("100", "16", "116", "2026-12-01"), new Concepto("Harina", n("1"), null, n("90"), n("90"), null));
		assertThat(uno(d).codigo()).isEqualTo("conceptos-no-suman");
	}

	@Test
	void avisaSiElImpuestoEsMayorQueSuTasa() {
		assertThat(uno(factura("100", "61", "161", "2026-12-01")).codigo()).isEqualTo("impuesto-excede");
	}

	@Test
	void avisaDeFechasImposibles() {
		assertThat(uno(factura("100", "16", "116", "2027-02-01")).codigo()).isEqualTo("fecha-futura");
		assertThat(uno(factura("100", "16", "116", "2019-02-01")).codigo()).isEqualTo("fecha-antigua");
	}

	@Test
	void unPagoNoEsUnGasto() {
		DatosFactura d = new DatosFactura("pago", null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		assertThat(uno(d).codigo()).isEqualTo("no-es-gasto");
	}

	@Test
	void loQueFaltaEsError() {
		DatosFactura d = new DatosFactura("factura", null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		assertThat(Comprobador.revisar(d, HOY)).extracting(Aviso::campo).containsExactly("proveedor.nombre", "fecha", "total",
				"moneda", "folio", "conceptos");
	}

	@ParameterizedTest
	@CsvSource({ "HEA150203XX1,true", "OETM880904XX7,true", "HEA151303XX1,false", "HEA15020XX1,false", "00-4410275,false",
			"ÑAN010101AB9,true", "XAXX010101000,true" })
	void reconoceElFormatoDelRfc(String rfc, boolean bueno) {
		assertThat(Comprobador.esRfc(rfc)).isEqualTo(bueno);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "12/11/2026|true|2026-11-12|true", "12/11/2026|false|2026-12-11|true",
			"10/15/2026|true|2026-10-15|false", "28 oct 2026|true|2026-10-28|false", "30 de septiembre de 2026|true|2026-09-30|false",
			"Nov 3, 2026|false|2026-11-03|false", "November 30, 2026|false|2026-11-30|false", "2026-10-31|true|2026-10-31|false",
			"01-09-2026|true|2026-09-01|true", "15/AGO/2026|true|2026-08-15|false", "5/5/26|false|2026-05-05|false",
			"2026-11-12T11:24:05|true|2026-11-12|false" })
	void entiendeLaFechaImpresa(String texto, boolean diaPrimero, String fecha, boolean ambigua) {
		assertThat(FechaImpresa.leer(texto, diaPrimero)).isEqualTo(new FechaImpresa(LocalDate.parse(fecha), ambigua));
	}

	@Test
	void unaFechaIlegibleNoTruena() {
		assertThat(FechaImpresa.leer("31/02/2026", true)).isNull();
		assertThat(FechaImpresa.leer("ayer", true)).isNull();
	}

	private static Aviso uno(DatosFactura d) {
		List<Aviso> avisos = Comprobador.revisar(d, HOY);
		assertThat(avisos).hasSize(1);
		return avisos.getFirst();
	}

	private static DatosFactura factura(String subtotal, String iva, String total, String fecha) {
		return new DatosFactura("factura", new Parte("Harinas", "HEA150203XX1"), null, "A-1", null, LocalDate.parse(fecha), null,
				"MXN", null, n(subtotal), null, null, n(total),
				List.of(new Concepto("Harina", BigDecimal.ONE, null, n(subtotal), n(subtotal), null)),
				List.of(new Impuesto("IVA", n("16"), n(iva), false)));
	}

	private static DatosFactura con(DatosFactura d, Concepto c) {
		return new DatosFactura(d.tipo(), d.proveedor(), d.receptor(), d.folio(), d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(),
				d.tipoCambio(), d.subtotal(), d.descuento(), d.otrosCargos(), d.total(), List.of(c), d.impuestos());
	}

	private static BigDecimal n(String valor) {
		return new BigDecimal(valor);
	}
}
