package com.foja;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import org.springframework.util.FileSystemUtils;

// Carpeta de datos nueva en cada corrida, dentro de target para no llenar el disco
public final class CarpetaPruebas {

	private CarpetaPruebas() {
	}

	public static Path nueva(String nombre) {
		Path carpeta = Path.of("target/pruebas", nombre).toAbsolutePath();
		try {
			FileSystemUtils.deleteRecursively(carpeta);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return carpeta;
	}
}
