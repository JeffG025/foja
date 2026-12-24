package com.foja.comprobar;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.Palabra;

// Busca en el texto del PDF lo que dijo la IA: si no está ahí, el dato es dudoso
public final class Testigo {

	private final List<Palabra> palabras;
	private final Set<String> numeros = new HashSet<>();
	private final Set<String> sueltas = new HashSet<>();
	private final String todo;

	public Testigo(List<Palabra> palabras) {
		this.palabras = palabras;
		StringBuilder junto = new StringBuilder();
		for (Palabra p : palabras) {
			junto.append(simple(p.texto()));
			sueltas.add(simple(p.texto()));
			BigDecimal n = numero(p.texto());
			if (n != null) {
				numeros.add(clave(n));
			}
		}
		todo = junto.toString();
	}

	// Un PDF escaneado casi no trae texto, y entonces no sirve de testigo
	public boolean sirve() {
		return numeros.size() >= 3 && palabras.size() >= 15;
	}

	public List<Aviso> revisar(DatosFactura d) {
		List<Aviso> avisos = new ArrayList<>();
		if (!sirve() || !d.esGasto()) {
			return avisos;
		}
		importe(avisos, "subtotal", d.subtotal());
		importe(avisos, "descuento", d.descuento());
		importe(avisos, "otrosCargos", d.otrosCargos());
		importe(avisos, "total", d.total());
		for (int i = 0; i < d.impuestos().size(); i++) {
			importe(avisos, "impuestos." + i + ".importe", d.impuestos().get(i).importe());
		}
		for (int i = 0; i < d.conceptos().size(); i++) {
			var c = d.conceptos().get(i);
			importe(avisos, "conceptos." + i + ".cantidad", c.cantidad());
			importe(avisos, "conceptos." + i + ".precio", c.precio());
			importe(avisos, "conceptos." + i + ".importe", c.importe());
			texto(avisos, "conceptos." + i + ".descripcion", c.descripcion());
		}
		texto(avisos, "proveedor.nombre", d.proveedor().nombre());
		texto(avisos, "proveedor.idFiscal", d.proveedor().idFiscal());
		texto(avisos, "receptor.nombre", d.receptor().nombre());
		texto(avisos, "receptor.idFiscal", d.receptor().idFiscal());
		texto(avisos, "folio", d.folio());
		texto(avisos, "uuid", d.uuid());
		texto(avisos, "fecha", d.fechaImpresa());
		return avisos;
	}

	// Dónde está cada dato en la página, para señalarlo en la pantalla
	public Map<String, List<Palabra>> ubicar(DatosFactura d) {
		Map<String, List<Palabra>> lugares = new LinkedHashMap<>();
		if (palabras.isEmpty()) {
			return lugares;
		}
		poner(lugares, "proveedor.nombre", frase(d.proveedor().nombre(), 0));
		poner(lugares, "proveedor.idFiscal", frase(d.proveedor().idFiscal(), 0));
		poner(lugares, "receptor.nombre", frase(d.receptor().nombre(), 0));
		poner(lugares, "receptor.idFiscal", frase(d.receptor().idFiscal(), 0));
		poner(lugares, "folio", frase(d.folio(), 0));
		poner(lugares, "uuid", frase(d.uuid(), 0));
		poner(lugares, "fecha", frase(d.fechaImpresa(), 0));
		int desde = 0;
		for (int i = 0; i < d.conceptos().size(); i++) {
			var c = d.conceptos().get(i);
			List<Palabra> renglon = frase(c.descripcion(), desde);
			if (renglon.isEmpty()) {
				continue;
			}
			desde = palabras.indexOf(renglon.getLast()) + 1;
			Palabra guia = renglon.getFirst();
			poner(lugares, "conceptos." + i + ".descripcion", renglon);
			poner(lugares, "conceptos." + i + ".cantidad", cerca(c.cantidad(), guia, false));
			poner(lugares, "conceptos." + i + ".precio", cerca(c.precio(), guia, false));
			poner(lugares, "conceptos." + i + ".importe", cerca(c.importe(), guia, true));
		}
		// Los totales van al final: se busca de abajo hacia arriba
		poner(lugares, "total", ultimo(d.total()));
		poner(lugares, "subtotal", despues(d.subtotal(), desde));
		poner(lugares, "descuento", despues(d.descuento(), desde));
		poner(lugares, "otrosCargos", despues(d.otrosCargos(), desde));
		for (int i = 0; i < d.impuestos().size(); i++) {
			poner(lugares, "impuestos." + i + ".importe", despues(d.impuestos().get(i).importe(), desde));
		}
		return lugares;
	}

	private static void poner(Map<String, List<Palabra>> lugares, String campo, List<Palabra> encontrado) {
		if (!encontrado.isEmpty()) {
			lugares.put(campo, encontrado);
		}
	}

	private void importe(List<Aviso> avisos, String campo, BigDecimal valor) {
		if (valor != null && !numeros.contains(clave(valor))) {
			avisos.add(Aviso.duda("no-esta-en-pdf", campo, Map.of()));
		}
	}

	private void texto(List<Aviso> avisos, String campo, String valor) {
		if (valor != null && !simple(valor).isEmpty() && !todo.contains(simple(valor)) && !partido(valor)) {
			avisos.add(Aviso.duda("no-esta-en-pdf", campo, Map.of()));
		}
	}

	// Un nombre en dos líneas de una columna angosta queda mezclado con la columna de al lado
	private boolean partido(String valor) {
		String[] partes = valor.strip().split("\\s+");
		return partes.length > 1 && Arrays.stream(partes).allMatch(p -> simple(p).isEmpty() || sueltas.contains(simple(p)));
	}

	private List<Palabra> frase(String valor, int desde) {
		String meta = simple(valor);
		if (meta.isEmpty()) {
			return List.of();
		}
		for (int i = desde; i < palabras.size(); i++) {
			if (simple(palabras.get(i).texto()).isEmpty()) {
				continue;
			}
			StringBuilder junto = new StringBuilder();
			for (int j = i; j < palabras.size() && junto.length() < meta.length(); j++) {
				String parte = simple(palabras.get(j).texto());
				if (parte.isEmpty()) {
					continue;
				}
				junto.append(parte);
				if (!meta.startsWith(junto.toString())) {
					break;
				}
				if (junto.length() == meta.length()) {
					return List.copyOf(palabras.subList(i, j + 1));
				}
			}
		}
		return List.of();
	}

	// El importe de un renglón está a su altura, o justo debajo en un ticket
	private List<Palabra> cerca(BigDecimal valor, Palabra guia, boolean derecha) {
		Palabra mejor = null;
		double distancia = 0.045;
		for (Palabra p : palabras) {
			if (p.pagina() == guia.pagina() && igual(p, valor)) {
				double d = Math.abs(p.y() - guia.y());
				if (d < distancia - 0.002 || (mejor != null && derecha && Math.abs(d - distancia) <= 0.002 && p.x() > mejor.x())) {
					mejor = p;
					distancia = d;
				}
			}
		}
		return mejor == null ? List.of() : List.of(mejor);
	}

	private List<Palabra> ultimo(BigDecimal valor) {
		for (int i = palabras.size() - 1; i >= 0; i--) {
			if (igual(palabras.get(i), valor)) {
				return List.of(palabras.get(i));
			}
		}
		return List.of();
	}

	private List<Palabra> despues(BigDecimal valor, int desde) {
		for (int i = desde; i < palabras.size(); i++) {
			// Con decimales a la vista: el 16 de "IVA 16%" no es un importe
			if (igual(palabras.get(i), valor) && palabras.get(i).texto().indexOf('.') >= 0 && !palabras.get(i).texto().endsWith("%")) {
				return List.of(palabras.get(i));
			}
		}
		return List.of();
	}

	private static boolean igual(Palabra p, BigDecimal valor) {
		BigDecimal n = valor == null ? null : numero(p.texto());
		return n != null && clave(n).equals(clave(valor));
	}

	static BigDecimal numero(String texto) {
		String limpio = texto.replaceAll("[^0-9.]", "").replaceAll("^\\.+|\\.+$", "");
		if (limpio.isEmpty() || limpio.length() > 18 || limpio.indexOf('.') != limpio.lastIndexOf('.')) {
			return null;
		}
		return new BigDecimal(limpio);
	}

	private static String clave(BigDecimal n) {
		return n.abs().stripTrailingZeros().toPlainString();
	}

	public static String simple(String texto) {
		return texto == null ? ""
				: Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
						.replaceAll("[^a-z0-9]", "");
	}
}
