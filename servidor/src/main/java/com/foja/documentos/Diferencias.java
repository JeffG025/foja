package com.foja.documentos;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.foja.modelo.DatosFactura;

// Compara dos versiones de la misma factura campo por campo
public final class Diferencias {

	public record Diferencia(String campo, String antes, String despues) {
	}

	private Diferencias() {
	}

	public static List<Diferencia> entre(DatosFactura antes, DatosFactura despues) {
		Map<String, String> a = plano(antes);
		Map<String, String> b = plano(despues);
		Set<String> campos = new LinkedHashSet<>(a.keySet());
		campos.addAll(b.keySet());
		List<Diferencia> lista = new ArrayList<>();
		for (String campo : campos) {
			if (!Objects.equals(a.get(campo), b.get(campo))) {
				lista.add(new Diferencia(campo, a.get(campo), b.get(campo)));
			}
		}
		return lista;
	}

	public static Map<String, String> plano(DatosFactura d) {
		Map<String, String> m = new LinkedHashMap<>();
		m.put("tipo", d.tipo());
		m.put("proveedor.nombre", d.proveedor().nombre());
		m.put("proveedor.idFiscal", d.proveedor().idFiscal());
		m.put("receptor.nombre", d.receptor().nombre());
		m.put("receptor.idFiscal", d.receptor().idFiscal());
		m.put("folio", d.folio());
		m.put("uuid", d.uuid());
		m.put("fecha", d.fecha() == null ? null : d.fecha().toString());
		m.put("moneda", d.moneda());
		m.put("subtotal", n(d.subtotal()));
		m.put("descuento", n(d.descuento()));
		m.put("otrosCargos", n(d.otrosCargos()));
		m.put("total", n(d.total()));
		for (int i = 0; i < d.conceptos().size(); i++) {
			var c = d.conceptos().get(i);
			String base = "conceptos." + i + ".";
			m.put(base + "descripcion", c.descripcion());
			m.put(base + "cantidad", n(c.cantidad()));
			m.put(base + "precio", n(c.precio()));
			m.put(base + "importe", n(c.importe()));
		}
		for (int i = 0; i < d.impuestos().size(); i++) {
			var imp = d.impuestos().get(i);
			String base = "impuestos." + i + ".";
			m.put(base + "nombre", imp.nombre());
			m.put(base + "tasa", n(imp.tasa()));
			m.put(base + "importe", n(imp.importe()));
			m.put(base + "retenido", String.valueOf(imp.retenido()));
		}
		return m;
	}

	private static String n(BigDecimal valor) {
		return valor == null ? null : valor.stripTrailingZeros().toPlainString();
	}
}
