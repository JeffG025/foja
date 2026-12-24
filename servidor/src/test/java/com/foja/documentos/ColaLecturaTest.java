package com.foja.documentos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.foja.CarpetaPruebas;
import com.foja.ajustes.Ajustes;
import com.foja.archivos.Huella;
import com.foja.ia.Cupo;
import com.foja.ia.FallaIA;
import com.foja.ia.FallaIA.Clase;
import com.foja.ia.LectorIA;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Parte;

// Un Gemini de mentira que falla de todas las formas posibles, y un reloj que se adelanta a mano
@SpringBootTest(properties = "foja.ia.por-dia=30")
@ActiveProfiles("pruebas")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ColaLecturaTest {

	static final Path CARPETA = CarpetaPruebas.nueva("ColaLecturaTest");
	static final Path EXAMEN = Path.of("../documentos/examen");

	static volatile Instant ahora = Instant.parse("2026-12-24T18:00:00Z");
	static volatile Supplier<DatosFactura> respuesta;
	// La huella de cada documento que se le pidió a Gemini, en orden
	static final List<String> pedidos = new CopyOnWriteArrayList<>();

	@DynamicPropertySource
	static void datos(DynamicPropertyRegistry r) {
		r.add("foja.datos", () -> CARPETA.toString());
	}

	@TestConfiguration
	static class DeMentira {

		@Bean
		@Primary
		LectorIA geminiDeMentira() {
			return new LectorIA() {
				@Override
				public String origen() {
					return "gemini";
				}

				@Override
				public Lectura leer(String huella, List<Parte> partes) {
					pedidos.add(huella);
					return new Lectura("{}", respuesta.get(), "modelo-x", 10, 5, 7);
				}
			};
		}

		@Bean
		@Primary
		Clock relojDeMentira() {
			return new Clock() {
				@Override
				public ZoneId getZone() {
					return ZoneId.of("America/Mexico_City");
				}

				@Override
				public Clock withZone(ZoneId zona) {
					return this;
				}

				@Override
				public Instant instant() {
					return ahora;
				}
			};
		}
	}

	@Autowired
	ServicioDocumentos servicio;
	@Autowired
	Ajustes ajustes;
	@Autowired
	Cupo cupo;
	@Autowired
	JdbcClient bd;

	@BeforeEach
	void empezarDeCero() throws Exception {
		respuesta = ColaLecturaTest::mentira;
		servicio.listar().forEach(f -> servicio.borrar(f.id()));
		bd.sql("DELETE FROM uso_ia").update();
		adelantar(Duration.ofMinutes(10));
		// Una lectura buena borra de la fila lo que dejó la prueba anterior
		if (ajustes.permisoIA()) {
			long id = subir("limpio-03.pdf");
			hasta(id, "leido", null);
			servicio.borrar(id);
			bd.sql("DELETE FROM uso_ia").update();
		}
		pedidos.clear();
	}

	@Test
	@Order(0)
	void cadaFallaHaceEsperarMas() {
		assertThat(IntStream.range(0, 10).map(ColaLectura::espera)).containsExactly(0, 5, 10, 20, 40, 80, 160, 300, 300, 300);
	}

	@Test
	@Order(1)
	void pidePermisoYNoSeCreeUnaMentira() throws Exception {
		long uno = subir("limpio-01.pdf");
		long otro = subir("limpio-05.pdf");
		hasta(uno, "en_espera", "falta-permiso");
		hasta(otro, "en_espera", "falta-permiso");
		assertThat(pedidos).isEmpty();

		// Mientras se lee el primero, el que sigue ya no dice que falta permiso
		List<String> motivos = new CopyOnWriteArrayList<>();
		respuesta = () -> {
			motivos.add(String.valueOf(servicio.ver(otro).motivo()));
			return mentira();
		};
		ajustes.permisoIA(true);
		hasta(uno, "leido", null);
		hasta(otro, "leido", null);
		assertThat(motivos).containsExactly("null", "null");
		assertThat(servicio.ver(uno).avisos()).extracting(a -> a.codigo() + " " + a.campo()).contains("no-esta-en-pdf total",
				"no-esta-en-pdf proveedor.nombre", "falta-campo conceptos", "fecha-futura fecha");
		assertThat(servicio.ver(uno).lectura().instrucciones()).isEqualTo("v1");
	}

	@Test
	@Order(2)
	void unDocumentoQueFallaPasaAlFinalYNoDetieneALosDemas() throws Exception {
		falla(Clase.OCUPADA, "ia-ocupada", "limpio-01.pdf");
		long malo = subir("limpio-01.pdf");
		hasta(malo, "en_espera", "ia-ocupada");
		long bueno = subir("limpio-05.pdf");
		hasta(bueno, "en_espera", "ia-ocupada");
		assertThat(pedidos).containsExactly(huella("limpio-01.pdf"));

		adelantar(Duration.ofSeconds(6));
		hasta(bueno, "leido", null);
		assertThat(pedidos).startsWith(huella("limpio-01.pdf"), huella("limpio-05.pdf"));

		// Aunque el malo ya espere minutos, uno recién subido se lee enseguida
		for (int fallas = 2; fallas <= 7; fallas++) {
			adelantar(Duration.ofMinutes(3));
			fallasDe(malo, fallas);
		}
		adelantar(Duration.ofSeconds(6));
		hasta(subir("limpio-06.pdf"), "leido", null);
		assertThat(servicio.ver(malo).estado()).isEqualTo("en_espera");
	}

	@Test
	@Order(3)
	void trasDiezFallasSeRindeSinAcabarseElCupo() throws Exception {
		falla(Clase.OCUPADA, "ia-ocupada", "limpio-01.pdf");
		long malo = subir("limpio-01.pdf");
		for (int fallas = 1; fallas < ColaLectura.INTENTOS; fallas++) {
			fallasDe(malo, fallas);
			adelantar(Duration.ofMinutes(6));
		}
		hasta(malo, "error", "ia-sin-respuesta");
		hasta(subir("limpio-05.pdf"), "en_espera", "ia-ocupada");
		adelantar(Duration.ofSeconds(6));
		hastaQue(() -> pedidos.size() == 11);
		assertThat(cupo.usadas()).isEqualTo(11);

		// Al pedirlo otra vez, la cuenta empieza de cero
		respuesta = ColaLecturaTest::mentira;
		servicio.releer(malo);
		hasta(malo, "leido", null);
		assertThat(bd.sql("SELECT intentos FROM documento WHERE id = ?").param(malo).query(Integer.class).single()).isZero();
	}

	@Test
	@Order(4)
	void siFallanVariosGeminiEstaCaidoYSeLePideCadaVezMenos() throws Exception {
		falla(Clase.OCUPADA, "ia-ocupada", "limpio-01.pdf", "limpio-05.pdf", "limpio-06.pdf");
		subir("limpio-01.pdf");
		subir("limpio-05.pdf");
		long tercero = subir("limpio-06.pdf");
		hastaQue(() -> pedidos.size() == 1);
		adelantar(Duration.ofSeconds(6));
		hastaQue(() -> pedidos.size() == 2);
		// El tercero nunca ha fallado, pero ya van dos seguidos: espera 10 segundos y no 5
		adelantar(Duration.ofSeconds(6));
		Thread.sleep(500);
		assertThat(pedidos).hasSize(2);
		adelantar(Duration.ofSeconds(5));
		hastaQue(() -> pedidos.size() == 3);

		// En cuanto uno se lee, los demás dejan de decir que Gemini está saturado y ya no esperan
		List<String> motivos = new CopyOnWriteArrayList<>();
		respuesta = () -> {
			motivos.add(String.valueOf(servicio.ver(tercero).motivo()));
			return mentira();
		};
		adelantar(Duration.ofSeconds(21));
		hasta(tercero, "leido", null);
		assertThat(motivos).containsExactly("ia-ocupada", "null", "null");
	}

	@Test
	@Order(5)
	void sinConexionEsperaSinGastarCupo() throws Exception {
		falla(Clase.OCUPADA, "ia-ocupada", "limpio-01.pdf");
		long id = subir("limpio-01.pdf");
		hasta(id, "en_espera", "ia-ocupada");
		falla(Clase.SIN_CONEXION, "sin-conexion", "limpio-01.pdf");
		adelantar(Duration.ofSeconds(21));
		// Más veces que los intentos permitidos: sin internet no se rinde
		for (int veces = 2; veces <= 13; veces++) {
			int van = veces;
			hastaQue(() -> pedidos.size() == van);
			hasta(id, "en_espera", "sin-conexion");
			adelantar(Duration.ofSeconds(21));
		}
		respuesta = ColaLecturaTest::mentira;
		adelantar(Duration.ofSeconds(21));
		hasta(id, "leido", null);
		assertThat(cupo.usadas()).isEqualTo(2);
	}

	@Test
	@Order(6)
	void sinCupoEsperaYAlDiaSiguienteSigueSolo() throws Exception {
		falla(Clase.CUPO_DEL_MINUTO, "cupo-minuto", "limpio-01.pdf");
		long uno = subir("limpio-01.pdf");
		hasta(uno, "en_espera", "cupo-minuto");
		falla(Clase.CUPO_DEL_DIA, "cupo-dia", "limpio-01.pdf");
		adelantar(Duration.ofSeconds(61));
		hasta(uno, "en_espera", "cupo-dia");
		assertThat(cupo.usadas()).isEqualTo(30);

		respuesta = ColaLecturaTest::mentira;
		long dos = subir("limpio-05.pdf");
		hasta(dos, "en_espera", "cupo-dia");
		assertThat(pedidos).hasSize(2);
		adelantar(Duration.ofDays(1));
		hasta(uno, "leido", null);
		hasta(dos, "leido", null);
	}

	// Va al final: con la clave mala la fila no vuelve a avanzar hasta abrir Foja otra vez
	@Test
	@Order(7)
	void conLaClaveMalaTodosEsperanYSoloSePideUnaVez() throws Exception {
		falla(Clase.DEFINITIVA, "respuesta-incompleta", "limpio-01.pdf");
		hasta(subir("limpio-01.pdf"), "error", "respuesta-incompleta");

		falla(Clase.CLAVE_INVALIDA, "clave-invalida", "limpio-05.pdf", "limpio-06.pdf");
		long uno = subir("limpio-05.pdf");
		long dos = subir("limpio-06.pdf");
		hasta(uno, "en_espera", "clave-invalida");
		hasta(dos, "en_espera", "clave-invalida");
		adelantar(Duration.ofDays(3));
		hasta(subir("limpio-02.pdf"), "en_espera", "clave-invalida");
		assertThat(pedidos).hasSize(2);
	}

	// Falla solo con esos documentos; los demás se leen bien
	private static void falla(Clase clase, String codigo, String... archivos) {
		List<String> malos = List.of(archivos).stream().map(ColaLecturaTest::huella).toList();
		respuesta = () -> {
			if (malos.contains(pedidos.getLast())) {
				throw new FallaIA(clase, codigo);
			}
			return mentira();
		};
	}

	private static void adelantar(Duration cuanto) {
		ahora = ahora.plus(cuanto);
	}

	private long subir(String archivo) throws IOException {
		return servicio.recibir(archivo, Files.readAllBytes(EXAMEN.resolve(archivo))).id();
	}

	private static String huella(String archivo) {
		try {
			return Huella.de(Files.readAllBytes(EXAMEN.resolve(archivo)));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private void fallasDe(long id, int fallas) throws InterruptedException {
		hastaQue(() -> bd.sql("SELECT intentos FROM documento WHERE id = ? AND estado = 'en_espera'").param(id).query(Integer.class)
				.optional().orElse(-1) == fallas);
	}

	private void hasta(long id, String estado, String motivo) throws InterruptedException {
		hastaQue(() -> {
			var d = servicio.ver(id);
			return d.estado().equals(estado) && Objects.equals(d.motivo(), motivo);
		});
	}

	private void hastaQue(BooleanSupplier algo) throws InterruptedException {
		for (int i = 0; i < 1000 && !algo.getAsBoolean(); i++) {
			Thread.sleep(20);
		}
		assertThat(algo.getAsBoolean()).as(() -> pedidos.size() + " pedidos, " + servicio.listar()).isTrue();
	}

	private static DatosFactura mentira() {
		return new DatosFactura("factura", new Parte("Proveedor Inventado", "LCV140506XX1"), null, "LC-3301", null, LocalDate.parse("2031-01-01"),
				null, "MXN", null, null, null, null, new BigDecimal("999.99"), List.of(), List.of());
	}
}
