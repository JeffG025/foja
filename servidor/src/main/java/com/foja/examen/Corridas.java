package com.foja.examen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.foja.config.Json;

// Guarda cada corrida del examen en un archivo y las vuelve a leer
public class Corridas {

	private static final DateTimeFormatter NOMBRE = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

	public record Vista(List<Corrida> corridas, List<Corrida.Cambio> cambios) {
	}

	private final Path carpeta;

	public Corridas(Path examen) {
		carpeta = examen.resolve("corridas");
	}

	Path guardar(Corrida c) throws IOException {
		Files.createDirectories(carpeta);
		Path archivo = carpeta.resolve(NOMBRE.format(c.fecha()) + "-" + c.variante() + ".json");
		Files.writeString(archivo, Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(c).replace("\r\n", "\n") + "\n");
		return archivo;
	}

	// De la más nueva a la más vieja
	List<Corrida> todas() throws IOException {
		if (!Files.isDirectory(carpeta)) {
			return List.of();
		}
		try (var archivos = Files.list(carpeta)) {
			List<Corrida> lista = new ArrayList<>();
			for (Path p : archivos.filter(a -> a.toString().endsWith(".json")).sorted(Comparator.reverseOrder()).limit(20).toList()) {
				lista.add(Json.MAPPER.readValue(Files.readString(p), Corrida.class));
			}
			return lista;
		}
	}

	public Vista vista() throws IOException {
		List<Corrida> todas = todas();
		Corrida previa = todas.isEmpty() ? null : anterior(todas.subList(1, todas.size()), todas.getFirst().variante());
		return new Vista(todas, previa == null ? List.of() : todas.getFirst().contra(previa));
	}

	// Solo se compara con una corrida hecha de la misma manera
	static Corrida anterior(List<Corrida> previas, String variante) {
		return previas.stream().filter(c -> c.variante().equals(variante)).findFirst().orElse(null);
	}
}
