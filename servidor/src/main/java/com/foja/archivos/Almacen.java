package com.foja.archivos;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import com.foja.config.Opciones;
import com.foja.error.Falla;

@Component
public class Almacen {

	private final Path carpeta;

	Almacen(Opciones opciones) {
		carpeta = opciones.carpetaDatos().resolve("archivos").toAbsolutePath().normalize();
	}

	// Las fotos no se guardan enteras, porque pueden traer la ubicación
	public void guardarOriginal(long id, byte[] contenido) {
		escribir(de(id).resolve("original"), contenido);
	}

	public void guardarPaginas(long id, List<byte[]> paginas) {
		for (int i = 0; i < paginas.size(); i++) {
			escribir(de(id).resolve("pagina-" + (i + 1) + ".jpg"), paginas.get(i));
		}
	}

	public byte[] pagina(long id, int numero) {
		return leer(de(id).resolve("pagina-" + numero + ".jpg"));
	}

	public List<byte[]> paginas(long id, int total) {
		List<byte[]> lista = new ArrayList<>();
		for (int i = 1; i <= total; i++) {
			lista.add(pagina(id, i));
		}
		return lista;
	}

	public void borrar(long id) {
		try {
			FileSystemUtils.deleteRecursively(de(id));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Path de(long id) {
		return carpeta.resolve(Long.toString(id));
	}

	private static void escribir(Path destino, byte[] contenido) {
		try {
			Files.createDirectories(destino.getParent());
			Files.write(destino, contenido);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static byte[] leer(Path origen) {
		try {
			return Files.readAllBytes(origen);
		} catch (IOException e) {
			throw new Falla("no-existe", HttpStatus.NOT_FOUND);
		}
	}
}
