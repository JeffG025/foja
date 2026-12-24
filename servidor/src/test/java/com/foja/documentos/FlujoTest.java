package com.foja.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.foja.CarpetaPruebas;
import com.foja.config.Json;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

// Recorre la aplicación entera con PostgreSQL de verdad y el simulador
@SpringBootTest
@ActiveProfiles("pruebas")
@AutoConfigureMockMvc
class FlujoTest {

	static final Path CARPETA = CarpetaPruebas.nueva("FlujoTest");

	@DynamicPropertySource
	static void datos(DynamicPropertyRegistry r) {
		r.add("foja.datos", () -> CARPETA.toString());
	}

	@Autowired
	MockMvc mvc;
	@Autowired
	JdbcClient bd;

	@BeforeEach
	void vaciar() {
		bd.sql("DELETE FROM documento").update();
		bd.sql("DELETE FROM proveedor").update();
		bd.sql("DELETE FROM ajuste").update();
	}

	@Test
	void leeCorrigeApruebaYExporta() throws Exception {
		long id = subir("ajuste/11-chocolate-total-mal.pdf");
		JsonNode d = esperar(id);
		assertThat(d.path("estado").asString()).isEqualTo("leido");
		assertThat(d.path("datos").path("total").asString()).isEqualTo("3978.56");
		assertThat(d.path("avisos").get(0).path("codigo").asString()).isEqualTo("total-no-cuadra");
		assertThat(d.path("avisos").get(0).path("datos").path("diferencia").asString()).isEqualTo("190.00");
		assertThat(d.path("lugares").path("total").get(0).path("texto").asString()).isEqualTo("$3,978.56");

		// Con el total mal no se aprueba sin escribir el motivo
		assertThat(json(post("/api/documentos/" + id + "/revision"), "{\"decision\":\"aprobada\"}", 409).path("codigo").asString())
				.isEqualTo("falta-motivo");

		JsonNode corregido = corregir(id, d, "total", "3788.56", "ingredientes");
		assertThat(corregido.path("avisos").size()).isZero();
		assertThat(corregido.path("historial").get(0).path("antes").asString()).isEqualTo("3978.56");
		assertThat(corregido.path("historial").get(1).path("campo").asString()).isEqualTo("categoria");
		assertThat(json(post("/api/documentos/" + id + "/revision"), "{\"decision\":\"aprobada\"}", 200).path("revision").asString()).isEqualTo("aprobada");

		// Ya aprobada, no se cambia sin reabrirla
		assertThat(json(put("/api/documentos/" + id + "/factura"), cuerpo(d, "total", "1.00", null), 409).path("codigo").asString()).isEqualTo("no-editable");

		JsonNode gastos = json(get("/api/gastos"), null, 200);
		assertThat(gastos.path("monedas").get(0).path("total").asString()).isEqualTo("3788.56");
		assertThat(gastos.path("monedas").get(0).path("categorias").get(0).path("nombre").asString()).isEqualTo("ingredientes");

		byte[] excel = mvc.perform(get("/api/exportar/xlsx")).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		try (var libro = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			assertThat(libro.getSheet("Facturas").getRow(1).getCell(16).getNumericCellValue()).isEqualTo(3788.56);
			assertThat(libro.getSheet("Facturas").getRow(1).getCell(3).getLocalDateTimeCellValue().toLocalDate()).isEqualTo("2026-12-05");
			assertThat(libro.getSheet("Conceptos").getLastRowNum()).isEqualTo(2);
			assertThat(libro.getSheet("Facturas").getRow(1).getCell(1).getStringCellValue()).isEqualTo("Aprobada");
			assertThat(libro.getSheet("Conceptos").getRow(1).getCell(10).getStringCellValue()).isEqualTo("Ingredientes");
		}
	}

	@Test
	void elXmlSeLeeAlMomentoYNoSeRepite() throws Exception {
		long id = subir("cfdi/software-usd.xml");
		JsonNode d = json(get("/api/documentos/" + id), null, 200);
		assertThat(d.path("lectura").path("origen").asString()).isEqualTo("cfdi");
		assertThat(d.path("datos").path("moneda").asString()).isEqualTo("USD");
		JsonNode otra = enviar(archivo("cfdi/software-usd.xml", "copia.xml"));
		assertThat(otra.get(0).path("repetido").asBoolean()).isTrue();
		assertThat(otra.get(0).path("id").asLong()).isEqualTo(id);
	}

	// La misma factura en PDF y en XML: se señala el PDF, y al borrar el XML deja de estar repetida
	@Test
	void avisaDeLaFacturaRepetida() throws Exception {
		long pdf = subir("ajuste/01-harina.pdf");
		assertThat(esperar(pdf).path("avisos").size()).isZero();
		long xml = subir("cfdi/harina.xml");
		assertThat(json(get("/api/documentos/" + xml), null, 200).path("avisos").size()).isZero();
		JsonNode aviso = json(get("/api/documentos/" + pdf), null, 200).path("avisos").get(0);
		assertThat(aviso.path("codigo").asString()).isEqualTo("duplicado");
		assertThat(aviso.path("datos").path("documento").asLong()).isEqualTo(xml);
		mvc.perform(delete("/api/documentos/" + xml)).andExpect(status().isNoContent());
		assertThat(json(get("/api/documentos/" + pdf), null, 200).path("avisos").size()).isZero();
		mvc.perform(get("/api/documentos/" + xml)).andExpect(status().isNotFound());
	}

	@Test
	void recuerdaLaCategoriaDelProveedor() throws Exception {
		long id = subir("cfdi/honorarios.xml");
		long esperando = subir("ajuste/03-honorarios.pdf");
		assertThat(esperar(esperando).path("categoria").isNull()).isTrue();
		corregir(id, json(get("/api/documentos/" + id), null, 200), "folio", "331", "honorarios");
		json(post("/api/documentos/" + id + "/revision"), "{\"decision\":\"aprobada\"}", 200);
		assertThat(json(get("/api/documentos/" + esperando), null, 200).path("categoria").asString()).isEqualTo("honorarios");
		mvc.perform(delete("/api/documentos/" + esperando)).andExpect(status().isNoContent());
		assertThat(esperar(subir("ajuste/03-honorarios.pdf")).path("categoria").asString()).isEqualTo("honorarios");
	}

	@Test
	void avisaSiVaANombreDeOtro() throws Exception {
		long antes = subir("cfdi/harina.xml");
		assertThat(json(get("/api/documentos/" + antes), null, 200).path("avisos").size()).isZero();
		json(put("/api/ajustes"), "{\"negocio\":{\"nombre\":\"Otra\",\"idFiscal\":\"otr010101xx1\"},\"categorias\":[\"otros\"]}", 200);
		for (long id : new long[] { antes, subir("cfdi/software-usd.xml") }) {
			assertThat(json(get("/api/documentos/" + id), null, 200).path("avisos").get(0).path("codigo").asString()).isEqualTo("receptor-ajeno");
		}
	}

	@Test
	void unPagoSeApartaYNoSeAprueba() throws Exception {
		long id = subir("cfdi/pago.xml");
		assertThat(json(get("/api/documentos/" + id), null, 200).path("revision").asString()).isEqualTo("apartada");
		assertThat(json(post("/api/documentos/" + id + "/revision"), "{\"decision\":\"aprobada\"}", 400).path("codigo").asString()).isEqualTo("decision-invalida");
	}

	@Test
	void unaNotaDeCreditoResta() throws Exception {
		for (String nombre : new String[] { "cfdi/nota-de-credito.xml", "cfdi/harina.xml" }) {
			json(post("/api/documentos/" + subir(nombre) + "/revision"), "{\"decision\":\"aprobada\"}", 200);
		}
		// 3375.90 menos 273.76
		assertThat(json(get("/api/gastos"), null, 200).path("monedas").get(0).path("total").asString()).isEqualTo("3102.14");
	}

	@Test
	void sinClaveSoloLeeLosEjemplosYLoDice() throws Exception {
		long id = subir("examen/limpio-01.pdf");
		JsonNode d = esperar(id);
		assertThat(d.path("estado").asString()).isEqualTo("error");
		assertThat(d.path("motivo").asString()).isEqualTo("sin-clave");
	}

	@Test
	void unArchivoMaloNoDetieneALosDemas() throws Exception {
		JsonNode r = enviar(new MockMultipartFile("archivos", "virus.pdf", "application/pdf", "MZ".getBytes()), archivo("cfdi/harina.xml", "../../harina.xml"));
		assertThat(r.get(0).path("codigo").asString()).isEqualTo("archivo-tipo");
		assertThat(r.get(1).path("id").asLong()).isPositive();
		assertThat(r.get(1).path("nombre").asString()).isEqualTo("harina.xml");
	}

	@Test
	void unaFormulaSeExportaComoTexto() throws Exception {
		long id = subir("cfdi/harina.xml");
		JsonNode d = json(get("/api/documentos/" + id), null, 200);
		ObjectNode datos = (ObjectNode) d.path("datos").deepCopy();
		((ObjectNode) datos.path("proveedor")).put("nombre", "=HYPERLINK(\"http://malo\",\"ver\")");
		json(put("/api/documentos/" + id + "/factura"), Json.MAPPER.writeValueAsString(java.util.Map.of("datos", datos)), 200);
		String csv = new String(mvc.perform(get("/api/exportar/csv?todas=true")).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		assertThat(csv).contains("\"'=HYPERLINK(\"\"http://malo\"\",\"\"ver\"\")\"");
		byte[] excel = mvc.perform(get("/api/exportar/xlsx?todas=true&idioma=en")).andReturn().getResponse().getContentAsByteArray();
		try (var libro = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
			var celda = libro.getSheet("Invoices").getRow(1).getCell(4);
			assertThat(celda.getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.STRING);
			assertThat(libro.getSheet("Invoices").getRow(1).getCell(1).getStringCellValue()).isEqualTo("Pending");
		}
	}

	@Test
	void rechazaPeticionesDeOtraPagina() throws Exception {
		mvc.perform(get("/api/documentos").header("Origin", "https://malo.example")).andExpect(status().isForbidden());
		mvc.perform(get("/api/documentos").with(r -> {
			r.setServerName("malo.example");
			return r;
		})).andExpect(status().isForbidden());
		mvc.perform(get("/api/documentos").header("Origin", "http://localhost:5210")).andExpect(status().isOk());
	}

	@Test
	void unCuerpoInvalidoNoEsErrorDelServidor() throws Exception {
		long id = subir("cfdi/harina.xml");
		assertThat(json(put("/api/documentos/" + id + "/factura"), "{\"datos\":{\"total\":\"mucho\"}}", 400).path("codigo").asString()).isEqualTo("datos-invalidos");
		assertThat(json(put("/api/documentos/" + id + "/factura"), "{}", 400).path("codigo").asString()).isEqualTo("datos-invalidos");
		mvc.perform(get("/api/documentos/abc")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/documentos/" + id + "/paginas/1")).andExpect(status().isNotFound());
	}

	private JsonNode corregir(long id, JsonNode d, String campo, String valor, String categoria) throws Exception {
		return json(put("/api/documentos/" + id + "/factura"), cuerpo(d, campo, valor, categoria), 200);
	}

	private static String cuerpo(JsonNode d, String campo, String valor, String categoria) {
		ObjectNode datos = (ObjectNode) d.path("datos").deepCopy();
		datos.put(campo, valor);
		ObjectNode cuerpo = Json.MAPPER.createObjectNode();
		cuerpo.set("datos", datos);
		cuerpo.put("categoria", categoria);
		return Json.MAPPER.writeValueAsString(cuerpo);
	}

	private JsonNode json(MockHttpServletRequestBuilder peticion, String cuerpo, int estado) throws Exception {
		if (cuerpo != null) {
			peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
		}
		return Json.MAPPER.readTree(mvc.perform(peticion).andExpect(status().is(estado)).andReturn().getResponse().getContentAsByteArray());
	}

	private long subir(String ruta) throws Exception {
		JsonNode r = enviar(archivo(ruta, Path.of(ruta).getFileName().toString())).get(0);
		assertThat(r.path("codigo").isNull()).as(r.toString()).isTrue();
		return r.path("id").asLong();
	}

	private JsonNode enviar(MockMultipartFile... archivos) throws Exception {
		var peticion = multipart("/api/documentos");
		for (var a : archivos) {
			peticion.file(a);
		}
		return Json.MAPPER.readTree(mvc.perform(peticion).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
	}

	private static MockMultipartFile archivo(String ruta, String nombre) throws IOException {
		return new MockMultipartFile("archivos", nombre, null, Files.readAllBytes(Path.of("../documentos", ruta)));
	}

	private JsonNode esperar(long id) throws Exception {
		for (int i = 0; i < 100; i++) {
			JsonNode d = json(get("/api/documentos/" + id), null, 200);
			String estado = d.path("estado").asString();
			if (estado.equals("leido") || estado.equals("error")) {
				return d;
			}
			Thread.sleep(100);
		}
		throw new AssertionError("El documento " + id + " no se leyó a tiempo");
	}
}
