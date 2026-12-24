package com.foja.ia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.foja.archivos.Huella;
import com.foja.config.Json;
import com.foja.examen.Respuesta;
import com.foja.modelo.DatosFactura;

// Sin clave solo reconoce los documentos ficticios de ejemplo y devuelve su respuesta guardada
public class LectorSimulado implements LectorIA {

	private final Map<String, DatosFactura> conocidos = new HashMap<>();

	public LectorSimulado(Path ejemplos) {
		Path carpeta = ejemplos.resolve("ajuste");
		if (!Files.isDirectory(carpeta)) {
			return;
		}
		try (var archivos = Files.list(carpeta)) {
			for (Path archivo : archivos.filter(p -> !p.toString().endsWith(".json")).toList()) {
				Path respuesta = Path.of(archivo.toString().replaceFirst("\\.[a-z]+$", ".json"));
				conocidos.put(Huella.de(Files.readAllBytes(archivo)),
						Json.MAPPER.readValue(Files.readString(respuesta), Respuesta.class).datos());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public String origen() {
		return "simulador";
	}

	@Override
	public Lectura leer(String huella, List<Parte> partes) {
		DatosFactura datos = conocidos.get(huella);
		if (datos == null) {
			throw new FallaIA(FallaIA.Clase.DEFINITIVA, "sin-clave");
		}
		String respuesta = Respuestas.escribir(datos);
		return new Lectura(respuesta, Respuestas.leer(respuesta), "simulador", 0, 0, 0);
	}
}
