package com.foja.ajustes;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.foja.ajustes.Ajustes.Negocio;
import com.foja.config.Opciones;
import com.foja.error.Falla;
import com.foja.ia.Cupo;
import com.foja.ia.LectorIA;

@RestController
@RequestMapping("/api/ajustes")
class ControladorAjustes {

	record EstadoIA(String origen, String modelo, boolean permiso, int usadas, int porDia) {
	}

	record Vista(Negocio negocio, List<String> categorias, EstadoIA ia) {
	}

	record Nuevos(Negocio negocio, List<String> categorias) {
	}

	record Permiso(boolean acepta) {
	}

	private final Ajustes ajustes;
	private final LectorIA lector;
	private final Cupo cupo;
	private final Opciones opciones;

	ControladorAjustes(Ajustes ajustes, LectorIA lector, Cupo cupo, Opciones opciones) {
		this.ajustes = ajustes;
		this.lector = lector;
		this.cupo = cupo;
		this.opciones = opciones;
	}

	@GetMapping
	Vista ver() {
		return new Vista(ajustes.negocio(), ajustes.categorias(), new EstadoIA(lector.origen(), opciones.ia().modelo(),
				ajustes.permisoIA(), cupo.usadas(), cupo.porDia()));
	}

	@PutMapping
	Vista guardar(@RequestBody Nuevos nuevos) {
		if (nuevos.negocio() == null || nuevos.categorias() == null) {
			throw new Falla("datos-invalidos");
		}
		ajustes.categorias(nuevos.categorias());
		ajustes.negocio(nuevos.negocio());
		return ver();
	}

	@PostMapping("/permiso-ia")
	Vista permiso(@RequestBody Permiso permiso) {
		ajustes.permisoIA(permiso.acepta());
		return ver();
	}
}
