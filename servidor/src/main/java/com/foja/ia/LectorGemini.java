package com.foja.ia;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.foja.config.Json;
import com.foja.config.Opciones;
import com.foja.ia.FallaIA.Clase;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

public class LectorGemini implements LectorIA {

	// Al cambiar las instrucciones se crea otra versión: así cada lectura dice con cuáles se hizo
	public static final String INSTRUCCIONES = "v1";

	private static final Logger log = LoggerFactory.getLogger(LectorGemini.class);
	private static final String REVISION = "2026-05-20";

	private final Opciones.Ia opciones;
	private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final String instrucciones = recurso("ia/instrucciones-" + INSTRUCCIONES + ".txt");
	private final JsonNode esquema = Json.MAPPER.readTree(recurso("ia/esquema-" + INSTRUCCIONES + ".json"));

	public LectorGemini(Opciones.Ia opciones) {
		this.opciones = opciones;
	}

	@Override
	public String origen() {
		return "gemini";
	}

	@Override
	public Lectura leer(String huella, List<Parte> partes) {
		HttpRequest peticion = HttpRequest.newBuilder(URI.create(opciones.base() + "/interactions"))
				.timeout(Duration.ofSeconds(90)).header("x-goog-api-key", opciones.clave())
				.header("Content-Type", "application/json").header("Api-Revision", REVISION)
				.POST(HttpRequest.BodyPublishers.ofString(cuerpo(partes))).build();
		long inicio = System.nanoTime();
		HttpResponse<String> respuesta;
		try {
			respuesta = cliente.send(peticion, HttpResponse.BodyHandlers.ofString());
		} catch (HttpConnectTimeoutException e) {
			throw new FallaIA(Clase.SIN_CONEXION, "sin-conexion");
		} catch (HttpTimeoutException e) {
			// Aquí la petición sí salió, aunque no llegó la respuesta
			throw new FallaIA(Clase.OCUPADA, "ia-ocupada");
		} catch (IOException e) {
			throw new FallaIA(Clase.SIN_CONEXION, "sin-conexion");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new FallaIA(Clase.SIN_CONEXION, "sin-conexion");
		}
		if (respuesta.statusCode() != 200) {
			throw falla(respuesta.statusCode(), respuesta.body());
		}
		return entender(respuesta.body(), (int) ((System.nanoTime() - inicio) / 1_000_000));
	}

	private String cuerpo(List<Parte> partes) {
		ObjectNode cuerpo = Json.MAPPER.createObjectNode();
		cuerpo.put("model", opciones.modelo()).put("store", false).put("system_instruction", instrucciones);
		var entrada = cuerpo.putArray("input");
		for (Parte p : partes) {
			boolean imagen = p.mime().startsWith("image/");
			ObjectNode nodo = entrada.addObject().put("type", imagen ? "image" : "document")
					.put("data", Base64.getEncoder().encodeToString(p.contenido())).put("mime_type", p.mime());
			if (imagen) {
				nodo.put("resolution", "high");
			}
		}
		entrada.addObject().put("type", "text").put("text", "Transcribe this document. It has " + partes.size() + " file(s), in order.");
		cuerpo.putObject("response_format").put("type", "text").put("mime_type", "application/json").set("schema", esquema);
		cuerpo.putObject("generation_config").put("temperature", 0).put("max_output_tokens", 16000);
		return Json.MAPPER.writeValueAsString(cuerpo);
	}

	private Lectura entender(String cuerpo, int milisegundos) {
		JsonNode r;
		try {
			r = Json.MAPPER.readTree(cuerpo);
		} catch (JacksonException e) {
			throw new FallaIA(Clase.OCUPADA, "ia-ocupada");
		}
		if (!"completed".equals(r.path("status").asString(""))) {
			throw new FallaIA(Clase.DEFINITIVA, "respuesta-incompleta");
		}
		StringBuilder texto = new StringBuilder();
		for (JsonNode paso : r.path("steps")) {
			if ("model_output".equals(paso.path("type").asString(""))) {
				for (JsonNode parte : paso.path("content")) {
					texto.append(parte.path("text").asString(""));
				}
			}
		}
		JsonNode uso = r.path("usage");
		return new Lectura(texto.toString(), Respuestas.leer(texto.toString()), opciones.modelo(),
				uso.path("total_input_tokens").asInt(0), uso.path("total_output_tokens").asInt(0), milisegundos);
	}

	private static FallaIA falla(int estado, String cuerpo) {
		log.warn("Gemini respondió {}: {}", estado, cuerpo.length() > 400 ? cuerpo.substring(0, 400) : cuerpo);
		if (estado == 429) {
			// El cupo del día no vuelve hasta medianoche del Pacífico; el del minuto, en segundos
			return cuerpo.contains("PerDay") ? new FallaIA(Clase.CUPO_DEL_DIA, "cupo-dia") : new FallaIA(Clase.CUPO_DEL_MINUTO, "cupo-minuto");
		}
		if (estado == 401 || estado == 403 || (estado == 400 && cuerpo.contains("API_KEY"))) {
			return new FallaIA(Clase.CLAVE_INVALIDA, "clave-invalida");
		}
		return estado >= 500 ? new FallaIA(Clase.OCUPADA, "ia-ocupada") : new FallaIA(Clase.DEFINITIVA, "peticion-rechazada");
	}

	private static String recurso(String ruta) {
		try (InputStream entrada = LectorGemini.class.getClassLoader().getResourceAsStream(ruta)) {
			return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
