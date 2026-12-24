package com.foja.config;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Las rutas llegan como texto porque Spring no acepta una que empiece con ".."
@ConfigurationProperties("foja")
public record Opciones(String datos, String ejemplos, String examen, Bd bd, Ia ia) {

	public Path carpetaDatos() {
		return Path.of(datos);
	}

	public Path carpetaEjemplos() {
		return Path.of(ejemplos);
	}

	public Path carpetaExamen() {
		return Path.of(examen);
	}

	public record Bd(boolean embebida, int puerto) {
	}

	public record Ia(String clave, String modelo, String base, int porMinuto, int porDia) {

		public boolean conClave() {
			return clave != null && !clave.isBlank();
		}
	}
}
