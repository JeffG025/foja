package com.foja.documentos;

import java.text.Normalizer;
import java.util.Locale;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.foja.modelo.DatosFactura.Parte;

// Recuerda en qué categoría va cada proveedor
@Component
class Proveedores {

	private final JdbcClient bd;

	Proveedores(JdbcClient bd) {
		this.bd = bd;
	}

	String categoria(Parte proveedor) {
		return bd.sql("SELECT categoria FROM proveedor WHERE clave = ?").param(clave(proveedor)).query(String.class).optional().orElse(null);
	}

	void recordar(Parte proveedor, String categoria) {
		if (categoria == null || clave(proveedor).isEmpty()) {
			return;
		}
		bd.sql("INSERT INTO proveedor (clave, nombre, categoria) VALUES (?, ?, ?) ON CONFLICT (clave) DO UPDATE SET nombre = excluded.nombre, categoria = excluded.categoria")
				.param(clave(proveedor)).param(proveedor.nombre() == null ? proveedor.idFiscal() : proveedor.nombre()).param(categoria).update();
	}

	static String clave(Parte p) {
		return p.idFiscal() != null ? p.idFiscal() : simple(p.nombre());
	}

	static String simple(String texto) {
		return texto == null ? ""
				: Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}
}
