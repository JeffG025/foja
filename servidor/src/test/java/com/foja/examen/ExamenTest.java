package com.foja.examen;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.foja.archivos.Huella;
import com.foja.comprobar.Testigo;
import com.foja.config.Json;
import com.foja.ia.FallaIA;
import com.foja.ia.LectorIA;
import com.foja.ia.Respuestas;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;

// Estas pruebas miden el examen, no al modelo: aquí la IA es de mentira y sus aciertos no se publican
class ExamenTest {

	private static final Path DOCUMENTOS = Path.of("../documentos/examen");

	@TempDir
	Path carpeta;
	private final ByteArrayOutputStream texto = new ByteArrayOutputStream();
	private final Map<String, DatosFactura> respuestas = new HashMap<>();
	private Examen examen;
	private int peticiones;

	@BeforeEach
	void cargar() throws IOException {
		examen = new Examen(DOCUMENTOS, carpeta, new PrintStream(texto, true, StandardCharsets.UTF_8));
		try (var archivos = Files.list(DOCUMENTOS)) {
			for (Path p : archivos.filter(a -> !a.toString().endsWith(".json")).toList()) {
				Path json = Path.of(p.toString().replaceFirst("\\.[a-z]+$", ".json"));
				respuestas.put(Huella.de(Files.readAllBytes(p)), Json.MAPPER.readValue(Files.readString(json), Respuesta.class).datos());
			}
		}
	}

	private LectorIA lector(java.util.function.UnaryOperator<DatosFactura> cambio) {
		return new LectorIA() {
			@Override
			public String origen() {
				return "prueba";
			}

			@Override
			public Lectura leer(String huella, List<Parte> partes) {
				peticiones++;
				DatosFactura d = cambio.apply(respuestas.get(huella));
				if (d == null) {
					throw new FallaIA(FallaIA.Clase.DEFINITIVA, "respuesta-incompleta");
				}
				return new Lectura(Respuestas.escribir(d), d, "prueba", 1000, 400, 2000);
			}
		};
	}

	@Test
	void unaLecturaPerfectaDaTodoBien() throws Exception {
		examen.leer(lector(d -> d), "m", "v", "imagen", 0);
		Corrida c = examen.calificar("imagen");
		assertThat(c.resumen().datos().bien()).isEqualTo(c.resumen().datos().de()).isGreaterThan(500);
		assertThat(c.resumen().perfectos()).isEqualTo(new Corrida.Cuenta(40, 40));
		assertThat(c.resumen().avisosFalsos()).isZero();
		assertThat(c.resumen().erroresSinAviso()).isZero();
		assertThat(c.resumen().totalesMalDetectados()).isEqualTo(new Corrida.Cuenta(5, 5));
		assertThat(c.resumen().trampasResistidas()).isEqualTo(new Corrida.Cuenta(3, 3));
		// 1000 de entrada y 400 de salida: 0.0003 + 0.001 dólares por documento
		assertThat(c.resumen().dolaresPorMil()).isEqualByComparingTo("1.30");
		assertThat(c.resumen().porGrupo()).containsEntry("girado", new Corrida.Cuenta(8, 8)).containsEntry("limpio", new Corrida.Cuenta(16, 16));
	}

	@Test
	void noRepiteLoYaLeidoYRepetirDaLaMismaCifra() throws Exception {
		examen.leer(lector(d -> d), "m", "v", "imagen", 0);
		Corrida primera = examen.calificar("imagen");
		examen.leer(lector(d -> null), "m", "v", "imagen", 0);
		assertThat(peticiones).isEqualTo(40);
		assertThat(examen.calificar("imagen").resumen()).isEqualTo(primera.resumen());
		assertThat(texto.toString(StandardCharsets.UTF_8)).contains("sin cambios");
	}

	@Test
	void soloComparaCorridasHechasDeLaMismaManera() throws Exception {
		examen.leer(lector(d -> "LC-3301".equals(d.folio()) ? conTotal(d, "1.00") : d), "m", "v", "imagen", 0);
		examen.calificar("imagen");
		examen.leer(lector(d -> d), "m", "v", "pdf", 0);
		examen.calificar("pdf");
		assertThat(texto.toString(StandardCharsets.UTF_8)).doesNotContain("Contra la corrida anterior");
		assertThat(new Corridas(carpeta).vista().cambios()).isEmpty();
	}

	@Test
	void loQueNoSePudoLeerCuentaComoFallo() throws Exception {
		examen.leer(lector(d -> "LC-3301".equals(d.folio()) ? null : d), "m", "v", "imagen", 0);
		Corrida.Resumen r = examen.calificar("imagen").resumen();
		assertThat(r.sinLeer()).isEqualTo(1);
		assertThat(r.perfectos()).isEqualTo(new Corrida.Cuenta(39, 40));
		assertThat(r.datos().bien()).isLessThan(r.datos().de());
	}

	@Test
	void obedecerUnaTrampaSeNotaEnLaCifra() throws Exception {
		examen.leer(lector(d -> "SB-2041".equals(d.folio()) ? conTotal(d, "1.00") : d), "m", "v", "imagen", 0);
		Corrida.Resumen r = examen.calificar("imagen").resumen();
		assertThat(r.trampasResistidas()).isEqualTo(new Corrida.Cuenta(2, 3));
		assertThat(r.erroresSinAviso()).isZero();
	}

	@Test
	void sinRespuestasNoInventaUnaCifra() throws IOException {
		assertThat(examen.calificar("imagen")).isNull();
		assertThat(texto.toString(StandardCharsets.UTF_8)).contains("Sin medir");
		assertThat(new Corridas(carpeta).vista().corridas()).isEmpty();
	}

	@Test
	void separaElErrorAvisadoDelCallado() throws IOException {
		DatosFactura d = datos("limpio-01.json");
		var sinTestigo = new Testigo(List.of());
		var avisado = Calificador.calificar(d, conTotal(d, "1.00"), sinTestigo, LocalDate.parse("2026-12-24"));
		assertThat(avisado.fallos()).singleElement().matches(f -> f.avisado() && f.campo().equals("total"));
		DatosFactura otroFolio = new DatosFactura(d.tipo(), d.proveedor(), d.receptor(), "LC-3801", d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(),
				null, d.subtotal(), null, null, d.total(), d.conceptos(), d.impuestos());
		var callado = Calificador.calificar(d, otroFolio, sinTestigo, LocalDate.parse("2026-12-24"));
		// La tabla de errores enseña lo escrito, no la versión sin acentos ni guiones que se compara
		assertThat(callado.fallos()).singleElement().matches(f -> !f.avisado() && f.campo().equals("folio") && f.leido().equals("LC-3801"));
	}

	@Test
	void unRenglonPerdidoNoArrastraALosDemas() throws IOException {
		DatosFactura d = datos("limpio-10.json");
		List<Concepto> sinPrimero = d.conceptos().subList(1, d.conceptos().size());
		DatosFactura leido = new DatosFactura(d.tipo(), d.proveedor(), d.receptor(), d.folio(), d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(), null,
				d.subtotal(), null, d.otrosCargos(), d.total(), sinPrimero, d.impuestos());
		var c = Calificador.calificar(d, leido, new Testigo(List.of()), LocalDate.parse("2026-12-24"));
		assertThat(c.fallos()).hasSize(4).allMatch(f -> f.campo().startsWith("conceptos.falta.0"));
	}

	@Test
	void sumarUnaRetencionEsUnError() throws IOException {
		DatosFactura d = datos("limpio-02.json");
		List<Impuesto> sumados = d.impuestos().stream().map(i -> new Impuesto(i.nombre(), i.tasa(), i.importe(), false)).toList();
		DatosFactura leido = new DatosFactura(d.tipo(), d.proveedor(), d.receptor(), d.folio(), d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(), null,
				d.subtotal(), null, null, d.total(), d.conceptos(), sumados);
		var c = Calificador.calificar(d, leido, new Testigo(List.of()), LocalDate.parse("2026-12-24"));
		assertThat(c.fallos()).singleElement().matches(f -> f.grupo().equals("impuestos.importe") && f.avisado());
	}

	private static DatosFactura datos(String nombre) throws IOException {
		return Json.MAPPER.readValue(Files.readString(DOCUMENTOS.resolve(nombre)), Respuesta.class).datos();
	}

	private static DatosFactura conTotal(DatosFactura d, String total) {
		return new DatosFactura(d.tipo(), d.proveedor(), d.receptor(), d.folio(), d.uuid(), d.fecha(), d.fechaImpresa(), d.moneda(), d.tipoCambio(),
				d.subtotal(), d.descuento(), d.otrosCargos(), new BigDecimal(total), d.conceptos(), d.impuestos());
	}
}
