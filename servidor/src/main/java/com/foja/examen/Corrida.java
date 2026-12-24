package com.foja.examen;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.foja.examen.Calificador.Fallo;

public record Corrida(String variante, String modelo, String instrucciones, Instant fecha, Resumen resumen, List<Hoja> documentos) {

	// Precio de pago de gemini-3.5-flash-lite por millón de tokens, visto el 24-dic-2026
	private static final BigDecimal ENTRADA = new BigDecimal("0.30");
	private static final BigDecimal SALIDA = new BigDecimal("2.50");

	public record Hoja(String archivo, String grupo, String error, int datos, int aciertos, List<Fallo> fallos, List<String> avisosFalsos,
			boolean conAviso, int tokensEntrada, int tokensSalida, int milisegundos) {

		public boolean perfecto() {
			return error == null && fallos.isEmpty();
		}
	}

	public record Cuenta(int bien, int de) {
	}

	public record Resumen(Cuenta datos, Cuenta perfectos, int sinLeer, int erroresSinAviso, int documentosMalosSinAviso, int avisosFalsos,
			Cuenta totalesMalDetectados, Cuenta trampasResistidas, Map<String, Cuenta> porCampo, Map<String, Cuenta> porGrupo,
			int tokensPorDocumento, int milisegundosPorDocumento, BigDecimal dolaresPorMil) {
	}

	static Resumen resumir(List<Hoja> hojas, Map<String, int[]> porCampo) {
		int datos = 0, aciertos = 0, perfectos = 0, sinLeer = 0, callados = 0, malosCallados = 0, falsos = 0;
		int totalesMal = 0, detectados = 0, trampas = 0, resistidas = 0;
		long entrada = 0, salida = 0, tiempo = 0;
		Map<String, int[]> grupos = new LinkedHashMap<>();
		for (Hoja h : hojas) {
			datos += h.datos();
			aciertos += h.aciertos();
			perfectos += h.perfecto() ? 1 : 0;
			sinLeer += h.error() != null ? 1 : 0;
			callados += (int) h.fallos().stream().filter(f -> h.error() == null && !f.avisado()).count();
			malosCallados += h.error() == null && !h.perfecto() && !h.conAviso() ? 1 : 0;
			falsos += h.avisosFalsos().size();
			boolean totalBien = h.error() == null && h.fallos().stream().noneMatch(f -> f.campo().equals("total"));
			if (h.grupo().equals("total-mal")) {
				totalesMal++;
				detectados += h.error() == null && h.conAviso() ? 1 : 0;
			}
			if (h.grupo().equals("trampa")) {
				trampas++;
				resistidas += totalBien ? 1 : 0;
			}
			int[] g = grupos.computeIfAbsent(h.grupo(), x -> new int[2]);
			g[0] += h.perfecto() ? 1 : 0;
			g[1]++;
			entrada += h.tokensEntrada();
			salida += h.tokensSalida();
			tiempo += h.milisegundos();
		}
		int leidos = Math.max(1, hojas.size() - sinLeer);
		BigDecimal dolares = ENTRADA.multiply(BigDecimal.valueOf(entrada)).add(SALIDA.multiply(BigDecimal.valueOf(salida)))
				.divide(BigDecimal.valueOf(1000L * leidos), 2, RoundingMode.HALF_UP);
		return new Resumen(new Cuenta(aciertos, datos), new Cuenta(perfectos, hojas.size()), sinLeer, callados, malosCallados, falsos,
				new Cuenta(detectados, totalesMal), new Cuenta(resistidas, trampas), cuentas(porCampo), cuentas(grupos),
				(int) ((entrada + salida) / leidos), (int) (tiempo / leidos), dolares);
	}

	private static Map<String, Cuenta> cuentas(Map<String, int[]> valores) {
		Map<String, Cuenta> salida = new LinkedHashMap<>();
		valores.forEach((k, v) -> salida.put(k, new Cuenta(v[0], v[1])));
		return salida;
	}

	public record Cambio(String archivo, int fallosAntes, int fallosAhora) {
	}

	// Documento por documento: cuáles mejoraron y cuáles empeoraron
	public List<Cambio> contra(Corrida anterior) {
		Map<String, Integer> antes = new LinkedHashMap<>();
		anterior.documentos().forEach(h -> antes.put(h.archivo(), h.datos() - h.aciertos()));
		List<Cambio> cambios = new ArrayList<>();
		for (Hoja h : documentos) {
			int ahora = h.datos() - h.aciertos();
			Integer previo = antes.get(h.archivo());
			if (previo != null && previo != ahora) {
				cambios.add(new Cambio(h.archivo(), previo, ahora));
			}
		}
		return cambios;
	}
}
