package com.foja.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.foja.config.Json;
import com.foja.config.Opciones;
import com.foja.examen.Respuesta;
import com.foja.modelo.DatosFactura;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;

// Un servidor local hace de Gemini: aquí no se gasta cupo ni se usa la clave
class LectorGeminiTest {

	private static final List<LectorIA.Parte> PAGINA = List.of(new LectorIA.Parte("image/jpeg", new byte[] { 1, 2, 3 }));

	private HttpServer servidor;
	private LectorGemini lector;
	private volatile int estado = 200;
	private volatile String cuerpo = "";
	private volatile JsonNode recibido;
	private volatile String clave;
	private volatile String direccion;

	@BeforeEach
	void encender() throws IOException {
		servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		servidor.createContext("/", e -> {
			recibido = Json.MAPPER.readTree(e.getRequestBody().readAllBytes());
			clave = e.getRequestHeaders().getFirst("x-goog-api-key");
			direccion = e.getRequestURI().toString();
			byte[] salida = cuerpo.getBytes(StandardCharsets.UTF_8);
			e.sendResponseHeaders(estado, salida.length);
			e.getResponseBody().write(salida);
			e.close();
		});
		servidor.start();
		lector = new LectorGemini(new Opciones.Ia("clave-de-prueba", "modelo-x",
				"http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1beta", 15, 500));
	}

	@AfterEach
	void apagar() {
		servidor.stop(0);
	}

	@Test
	void mandaLaImagenYLaClaveFueraDeLaDireccion() throws IOException {
		DatosFactura d = ejemplo("02-empaques.json");
		cuerpo = respuesta("completed", Respuestas.escribir(d));
		LectorIA.Lectura lectura = lector.leer("huella", PAGINA);
		assertThat(direccion).isEqualTo("/v1beta/interactions");
		assertThat(clave).isEqualTo("clave-de-prueba");
		assertThat(recibido.path("store").asBoolean(true)).isFalse();
		assertThat(recibido.path("input").get(0).path("data").asString()).isEqualTo(Base64.getEncoder().encodeToString(new byte[] { 1, 2, 3 }));
		assertThat(recibido.path("input").get(1).path("type").asString()).isEqualTo("text");
		assertThat(recibido.path("response_format").path("schema").path("required").size()).isEqualTo(16);
		// Gemini rechaza el esquema si lleva topes de renglones: los pone Respuestas
		assertThat(recibido.path("response_format").path("schema").toString()).doesNotContain("maxItems");
		assertThat(lectura.tokensEntrada()).isEqualTo(1200);
		assertThat(lectura.datos().total()).isEqualByComparingTo(d.total());
		assertThat(lectura.datos().conceptos()).hasSize(3);
		assertThat(lectura.datos().fecha()).isEqualTo(d.fecha());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "429|quotaId: GenerateRequestsPerDayPerProject|CUPO_DEL_DIA|cupo-dia",
			"429|quotaId: GenerateRequestsPerMinute|CUPO_DEL_MINUTO|cupo-minuto", "503|overloaded|OCUPADA|ia-ocupada",
			"400|reason: API_KEY_INVALID|CLAVE_INVALIDA|clave-invalida", "403|denied|CLAVE_INVALIDA|clave-invalida",
			"400|bad schema|DEFINITIVA|peticion-rechazada", "200|<html>|OCUPADA|ia-ocupada" })
	void distingueCadaFalla(int codigo, String texto, FallaIA.Clase clase, String mensaje) {
		estado = codigo;
		cuerpo = texto;
		assertThatThrownBy(() -> lector.leer("huella", PAGINA)).isInstanceOfSatisfying(FallaIA.class, f -> {
			assertThat(f.clase()).isEqualTo(clase);
			assertThat(f).hasMessage(mensaje);
		});
	}

	@Test
	void sinServidorNoHayConexion() {
		servidor.stop(0);
		assertThatThrownBy(() -> lector.leer("huella", PAGINA)).isInstanceOfSatisfying(FallaIA.class,
				f -> assertThat(f.clase()).isEqualTo(FallaIA.Clase.SIN_CONEXION));
	}

	@Test
	void noAceptaUnaRespuestaCortada() {
		cuerpo = respuesta("incomplete", "{\"type\":\"factura\"");
		assertThatThrownBy(() -> lector.leer("huella", PAGINA)).hasMessage("respuesta-incompleta");
	}

	// Una IA que devuelve basura no puede llenar la base ni romper la pantalla
	@Test
	void limpiaLoQueNoTieneSentido() {
		DatosFactura d = Respuestas.leer("""
				{"type":"DROP TABLE","supplier":"  Ha\\u0000rinas\\u202e ","supplier_tax_id":"RFC: hea150203xx1","customer":"null",
				"number":123,"date":"2026-02-31","currency":"pesos","total":1e30,"subtotal":"100","discount":0,"other_charges":-5,
				"lines":[{"description":"%s","quantity":1.123456789,"amount":-3}],"taxes":[{"name":"IVA","rate":-16,"amount":-4}]}"""
				.formatted("x".repeat(5000)));
		assertThat(d.tipo()).isEqualTo("otro");
		assertThat(d.proveedor().nombre()).isEqualTo("Ha rinas");
		assertThat(d.proveedor().idFiscal()).isEqualTo("HEA150203XX1");
		assertThat(d.receptor().nombre()).isNull();
		assertThat(d.folio()).isNull();
		assertThat(d.fecha()).isNull();
		assertThat(d.moneda()).isNull();
		assertThat(d.total()).isNull();
		assertThat(d.subtotal()).isNull();
		assertThat(d.descuento()).isNull();
		assertThat(d.otrosCargos()).isEqualByComparingTo("5");
		assertThat(d.conceptos().getFirst().descripcion()).hasSize(300);
		assertThat(d.conceptos().getFirst().cantidad()).isEqualByComparingTo("1.123457");
		assertThat(d.impuestos().getFirst().importe()).isEqualByComparingTo("4");
		assertThatThrownBy(() -> Respuestas.leer("hola")).hasMessage("respuesta-invalida");
		assertThatThrownBy(() -> Respuestas.leer("[]")).hasMessage("respuesta-invalida");
	}

	@Test
	void entiendeLosAcentosEnCodigoHtml() {
		DatosFactura d = Respuestas.leer("""
				{"supplier":"Consultor&iacute;a Punto Norte, S.C.","customer":"R&D &amp; Caf&#233;&#8203;","total":1,"lines":[]}""");
		assertThat(d.proveedor().nombre()).isEqualTo("Consultoría Punto Norte, S.C.");
		assertThat(d.receptor().nombre()).isEqualTo("R&D & Café");
	}

	private static DatosFactura ejemplo(String nombre) throws IOException {
		return Json.MAPPER.readValue(Files.readString(Path.of("../documentos/ajuste", nombre)), Respuesta.class).datos();
	}

	private static String respuesta(String estado, String texto) {
		return Json.MAPPER.writeValueAsString(java.util.Map.of("id", "x", "status", estado, "steps",
				List.of(java.util.Map.of("type", "thought"),
						java.util.Map.of("type", "model_output", "content", List.of(java.util.Map.of("type", "text", "text", texto)))),
				"usage", java.util.Map.of("total_input_tokens", 1200, "total_output_tokens", 300)));
	}
}
