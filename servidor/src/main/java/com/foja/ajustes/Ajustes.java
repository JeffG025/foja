package com.foja.ajustes;

import java.util.List;
import java.util.Locale;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.foja.config.Json;
import com.foja.error.Falla;

import tools.jackson.core.type.TypeReference;

@Component
public class Ajustes {

	// Las de fábrica son códigos que la pantalla traduce; las del usuario se muestran tal cual
	static final List<String> DE_FABRICA = List.of("ingredientes", "empaque", "equipo", "servicios", "honorarios", "publicidad",
			"transporte", "oficina", "comidas", "otros");

	public record Negocio(String nombre, String idFiscal) {
	}

	// Avisa que hay que volver a mirar a nombre de quién van las facturas
	public record NegocioCambiado() {
	}

	// Avisa que la fila ya puede leer con Gemini
	public record PermisoDado() {
	}

	private final JdbcClient bd;
	private final ApplicationEventPublisher avisos;

	Ajustes(JdbcClient bd, ApplicationEventPublisher avisos) {
		this.bd = bd;
		this.avisos = avisos;
	}

	public Negocio negocio() {
		return new Negocio(leer("negocio.nombre"), leer("negocio.fiscal"));
	}

	public void negocio(Negocio n) {
		Negocio antes = negocio();
		guardar("negocio.nombre", limpio(n.nombre(), 200));
		String fiscal = limpio(n.idFiscal(), 20);
		guardar("negocio.fiscal", fiscal == null ? null : fiscal.toUpperCase(Locale.ROOT));
		if (!negocio().equals(antes)) {
			avisos.publishEvent(new NegocioCambiado());
		}
	}

	public List<String> categorias() {
		String json = leer("categorias");
		return json == null ? DE_FABRICA : Json.MAPPER.readValue(json, new TypeReference<List<String>>() {
		});
	}

	public void categorias(List<String> lista) {
		List<String> limpias = lista.stream().map(c -> limpio(c, 40)).filter(c -> c != null).distinct().toList();
		if (limpias.isEmpty() || limpias.size() > 40) {
			throw new Falla("datos-invalidos");
		}
		guardar("categorias", Json.MAPPER.writeValueAsString(limpias));
	}

	// Sin este permiso no sale ningún documento hacia Google
	public boolean permisoIA() {
		return "si".equals(leer("ia.permiso"));
	}

	public void permisoIA(boolean acepta) {
		guardar("ia.permiso", acepta ? "si" : null);
		if (acepta) {
			avisos.publishEvent(new PermisoDado());
		}
	}

	private String leer(String clave) {
		return bd.sql("SELECT valor FROM ajuste WHERE clave = ?").param(clave).query(String.class).optional().orElse(null);
	}

	private void guardar(String clave, String valor) {
		if (valor == null) {
			bd.sql("DELETE FROM ajuste WHERE clave = ?").param(clave).update();
		} else {
			bd.sql("INSERT INTO ajuste (clave, valor) VALUES (?, ?) ON CONFLICT (clave) DO UPDATE SET valor = excluded.valor")
					.param(clave).param(valor).update();
		}
	}

	private static String limpio(String valor, int largo) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		String corto = valor.replaceAll("\\p{Cntrl}", " ").strip();
		return corto.length() > largo ? corto.substring(0, largo) : corto;
	}
}
