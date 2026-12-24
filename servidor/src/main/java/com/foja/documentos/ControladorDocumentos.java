package com.foja.documentos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.foja.archivos.Almacen;
import com.foja.config.Opciones;
import com.foja.documentos.ServicioDocumentos.Detalle;
import com.foja.documentos.ServicioDocumentos.Fila;
import com.foja.documentos.ServicioDocumentos.Recibido;
import com.foja.error.Falla;
import com.foja.modelo.DatosFactura;

@RestController
@RequestMapping("/api")
class ControladorDocumentos {

	private static final int POR_TANDA = 20;

	record Correccion(DatosFactura datos, String categoria) {
	}

	record Decision(String decision, String nota) {
	}

	private final ServicioDocumentos servicio;
	private final Almacen almacen;
	private final Opciones opciones;

	ControladorDocumentos(ServicioDocumentos servicio, Almacen almacen, Opciones opciones) {
		this.servicio = servicio;
		this.almacen = almacen;
		this.opciones = opciones;
	}

	@GetMapping("/documentos")
	List<Fila> listar() {
		return servicio.listar();
	}

	@PostMapping("/documentos")
	List<Recibido> subir(@RequestParam("archivos") List<MultipartFile> archivos) throws IOException {
		if (archivos.size() > POR_TANDA) {
			throw new Falla("demasiados-archivos");
		}
		List<Recibido> recibidos = new ArrayList<>();
		for (MultipartFile archivo : archivos) {
			recibidos.add(servicio.recibir(archivo.getOriginalFilename(), archivo.getBytes()));
		}
		return recibidos;
	}

	@PostMapping("/ejemplos")
	List<Recibido> ejemplos() throws IOException {
		List<Recibido> recibidos = new ArrayList<>();
		for (String carpeta : List.of("ajuste", "cfdi")) {
			Path origen = opciones.carpetaEjemplos().resolve(carpeta);
			if (!Files.isDirectory(origen)) {
				throw new Falla("sin-ejemplos", HttpStatus.NOT_FOUND);
			}
			try (var archivos = Files.list(origen)) {
				for (Path p : archivos.filter(a -> !a.toString().endsWith(".json")).sorted().toList()) {
					recibidos.add(servicio.recibir(p.getFileName().toString(), Files.readAllBytes(p)));
				}
			}
		}
		return recibidos;
	}

	@GetMapping("/documentos/{id}")
	Detalle ver(@PathVariable long id) {
		return servicio.ver(id);
	}

	@DeleteMapping("/documentos/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void borrar(@PathVariable long id) {
		servicio.borrar(id);
	}

	@GetMapping("/documentos/{id}/paginas/{numero}")
	ResponseEntity<byte[]> pagina(@PathVariable long id, @PathVariable int numero) {
		return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
				.header("X-Content-Type-Options", "nosniff").body(almacen.pagina(id, numero));
	}

	@PostMapping("/documentos/{id}/releer")
	Detalle releer(@PathVariable long id) {
		return servicio.releer(id);
	}

	@PutMapping("/documentos/{id}/factura")
	Detalle corregir(@PathVariable long id, @RequestBody Correccion correccion) {
		return servicio.corregir(id, correccion.datos(), correccion.categoria());
	}

	@PostMapping("/documentos/{id}/revision")
	Detalle decidir(@PathVariable long id, @RequestBody Decision decision) {
		return servicio.decidir(id, decision.decision(), decision.nota());
	}
}
