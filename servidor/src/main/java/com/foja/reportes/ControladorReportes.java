package com.foja.reportes;

import java.io.IOException;
import java.time.LocalDate;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.foja.config.Opciones;
import com.foja.error.Falla;
import com.foja.examen.Corridas;

@RestController
@RequestMapping("/api")
class ControladorReportes {

	private final Exportador exportador;
	private final Gastos gastos;
	private final Opciones opciones;

	ControladorReportes(Exportador exportador, Gastos gastos, Opciones opciones) {
		this.exportador = exportador;
		this.gastos = gastos;
		this.opciones = opciones;
	}

	@GetMapping("/exportar/{formato}")
	ResponseEntity<byte[]> exportar(@PathVariable String formato, @RequestParam(defaultValue = "false") boolean todas,
			@RequestParam(defaultValue = "es") String idioma) {
		boolean ingles = "en".equals(idioma);
		byte[] archivo = switch (formato) {
			case "xlsx" -> exportador.excel(todas, ingles);
			case "csv" -> exportador.csv(todas, ingles);
			default -> throw new Falla("datos-invalidos");
		};
		String tipo = formato.equals("csv") ? "text/csv; charset=utf-8" : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
		String nombre = "foja-" + LocalDate.now() + "." + formato;
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_TYPE, tipo)
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString()).body(archivo);
	}

	@GetMapping("/gastos")
	Gastos.Resumen gastos(@RequestParam(required = false) LocalDate desde, @RequestParam(required = false) LocalDate hasta) {
		return gastos.resumen(desde, hasta);
	}

	@GetMapping("/precision")
	Corridas.Vista precision() throws IOException {
		return new Corridas(opciones.carpetaExamen()).vista();
	}
}
