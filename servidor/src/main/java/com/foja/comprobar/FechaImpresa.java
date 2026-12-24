package com.foja.comprobar;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Entiende la fecha tal como viene en el papel, para compararla con la que dio la IA
public record FechaImpresa(LocalDate fecha, boolean ambigua) {

	private static final Pattern ISO = Pattern.compile("\\b(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})");
	private static final Pattern NUMEROS = Pattern.compile("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b");
	private static final Pattern DIA_MES = Pattern.compile("\\b(\\d{1,2})[\\s/-]+(?:de\\s+)?(\\p{L}{3,})\\.?[\\s/-]+(?:de\\s+|del\\s+)?(\\d{4})");
	private static final Pattern MES_DIA = Pattern.compile("(\\p{L}{3,})\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})");
	private static final List<String> MESES = List.of("ene jan", "feb", "mar", "abr apr", "may", "jun", "jul", "ago aug",
			"sep", "oct", "nov", "dic dec");

	public static FechaImpresa leer(String texto, boolean diaPrimero) {
		if (texto == null) {
			return null;
		}
		try {
			Matcher m = ISO.matcher(texto);
			if (m.find()) {
				return exacta(n(m, 1), n(m, 2), n(m, 3));
			}
			m = NUMEROS.matcher(texto);
			if (m.find()) {
				return numerica(n(m, 1), n(m, 2), n(m, 3), diaPrimero);
			}
			m = DIA_MES.matcher(texto);
			if (m.find()) {
				return exacta(n(m, 3), mes(m.group(2)), n(m, 1));
			}
			m = MES_DIA.matcher(texto);
			if (m.find()) {
				return exacta(n(m, 3), mes(m.group(1)), n(m, 2));
			}
		} catch (DateTimeException e) {
			return null;
		}
		return null;
	}

	private static FechaImpresa numerica(int a, int b, int anio, boolean diaPrimero) {
		int completo = anio < 100 ? 2000 + anio : anio;
		boolean ambigua = a <= 12 && b <= 12 && a != b;
		boolean dia = ambigua ? diaPrimero : a > 12 || (b <= 12 && diaPrimero);
		return new FechaImpresa(dia ? LocalDate.of(completo, b, a) : LocalDate.of(completo, a, b), ambigua);
	}

	private static FechaImpresa exacta(int anio, int mes, int dia) {
		return new FechaImpresa(LocalDate.of(anio, mes, dia), false);
	}

	private static int mes(String nombre) {
		String corto = nombre.toLowerCase(Locale.ROOT).substring(0, 3);
		for (int i = 0; i < MESES.size(); i++) {
			if (MESES.get(i).contains(corto)) {
				return i + 1;
			}
		}
		return 0;
	}

	private static int n(Matcher m, int grupo) {
		return Integer.parseInt(m.group(grupo));
	}
}
