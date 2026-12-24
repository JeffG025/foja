package com.foja.config;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Impide que otra página abierta en el navegador use la aplicación
@Component
class SoloLocal extends OncePerRequestFilter {

	private static final Set<String> LOCALES = Set.of("localhost", "127.0.0.1", "[::1]");

	@Override
	protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
			throws ServletException, IOException {
		String origen = peticion.getHeader("Origin");
		if (!LOCALES.contains(peticion.getServerName()) || (origen != null && !esLocal(origen))) {
			respuesta.sendError(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		cadena.doFilter(peticion, respuesta);
	}

	private static boolean esLocal(String origen) {
		try {
			String anfitrion = URI.create(origen).getHost();
			return anfitrion != null && LOCALES.contains(anfitrion);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}
}
