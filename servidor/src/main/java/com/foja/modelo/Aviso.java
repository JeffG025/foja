package com.foja.modelo;

import java.util.Map;

public record Aviso(String codigo, String campo, String gravedad, Map<String, String> datos) {

	public static Aviso error(String codigo, String campo, Map<String, String> datos) {
		return new Aviso(codigo, campo, "error", datos);
	}

	public static Aviso duda(String codigo, String campo, Map<String, String> datos) {
		return new Aviso(codigo, campo, "duda", datos);
	}

	public static Aviso nota(String codigo, String campo) {
		return new Aviso(codigo, campo, "nota", Map.of());
	}
}
