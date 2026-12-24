package com.foja.comprobar;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;

// Revisa los datos con reglas fijas: no se le pregunta nada a la IA
public final class Comprobador {

	private static final BigDecimal CENTAVO = new BigDecimal("0.01");
	private static final BigDecimal MEDIO = new BigDecimal("0.005");
	private static final BigDecimal CIEN = new BigDecimal(100);
	private static final Pattern RFC = Pattern
			.compile("[A-ZÑ&]{3,4}[0-9]{2}(0[1-9]|1[012])(0[1-9]|[12][0-9]|3[01])[A-Z0-9]{2}[0-9A]");

	private Comprobador() {
	}

	public static List<Aviso> revisar(DatosFactura d, LocalDate hoy) {
		if (!d.esGasto()) {
			return List.of(Aviso.nota("no-es-gasto", "tipo"));
		}
		List<Aviso> avisos = new ArrayList<>();
		faltantes(d, avisos);
		renglones(d, avisos);
		sumas(d, avisos);
		impuestos(d, avisos);
		total(d, avisos);
		fiscal(d, avisos);
		fecha(d, hoy, avisos);
		return avisos;
	}

	private static void faltantes(DatosFactura d, List<Aviso> avisos) {
		if (vacio(d.proveedor().nombre())) {
			avisos.add(Aviso.error("falta-campo", "proveedor.nombre", Map.of()));
		}
		if (d.fecha() == null) {
			avisos.add(Aviso.error("falta-campo", "fecha", Map.of()));
		}
		if (d.total() == null) {
			avisos.add(Aviso.error("falta-campo", "total", Map.of()));
		}
		if (vacio(d.moneda())) {
			avisos.add(Aviso.error("falta-campo", "moneda", Map.of()));
		}
		if (vacio(d.folio()) && !"ticket".equals(d.tipo())) {
			avisos.add(Aviso.duda("falta-campo", "folio", Map.of()));
		}
		if (d.conceptos().isEmpty()) {
			avisos.add(Aviso.duda("falta-campo", "conceptos", Map.of()));
		}
	}

	private static void renglones(DatosFactura d, List<Aviso> avisos) {
		for (int i = 0; i < d.conceptos().size(); i++) {
			Concepto c = d.conceptos().get(i);
			String campo = "conceptos." + i + ".importe";
			if (c.importe() == null) {
				avisos.add(Aviso.duda("falta-campo", campo, Map.of()));
			} else if (c.cantidad() != null && c.precio() != null) {
				BigDecimal esperado = c.cantidad().multiply(c.precio());
				// El precio impreso puede venir redondeado: con más piezas crece el margen
				BigDecimal margen = CENTAVO.max(c.cantidad().abs().multiply(MEDIO));
				BigDecimal conDescuento = esperado.subtract(cero(c.descuento()));
				if (lejos(esperado, c.importe(), margen) && lejos(conDescuento, c.importe(), margen)) {
					avisos.add(Aviso.error("renglon-no-cuadra", campo, diferencia(esperado, c.importe())));
				}
			}
		}
	}

	private static void sumas(DatosFactura d, List<Aviso> avisos) {
		if (d.conceptos().isEmpty() || d.conceptos().stream().anyMatch(c -> c.importe() == null)) {
			return;
		}
		BigDecimal suma = d.conceptos().stream().map(Concepto::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal margen = margen(d.conceptos().size());
		BigDecimal meta = d.subtotal() != null ? d.subtotal() : d.total();
		if (meta == null || !lejos(suma, meta, margen)) {
			return;
		}
		// En un ticket los precios ya traen el impuesto, así que suman el total y no el subtotal
		BigDecimal conImpuesto = cero(d.subtotal()).add(trasladados(d));
		if (d.subtotal() != null && !lejos(suma, conImpuesto, margen)) {
			return;
		}
		avisos.add(Aviso.error("conceptos-no-suman", d.subtotal() != null ? "subtotal" : "total", diferencia(suma, meta)));
	}

	private static void impuestos(DatosFactura d, List<Aviso> avisos) {
		if (d.subtotal() == null) {
			return;
		}
		BigDecimal otros = trasladados(d);
		for (int i = 0; i < d.impuestos().size(); i++) {
			Impuesto imp = d.impuestos().get(i);
			String campo = "impuestos." + i + ".importe";
			if (imp.importe() == null) {
				avisos.add(Aviso.duda("falta-campo", campo, Map.of()));
			} else if (imp.tasa() != null) {
				// Lo más que puede ser: la tasa sobre el subtotal con los demás impuestos incluidos
				BigDecimal base = d.subtotal().add(otros).subtract(imp.retenido() ? BigDecimal.ZERO : imp.importe());
				BigDecimal maximo = base.multiply(imp.tasa()).divide(CIEN, 6, RoundingMode.HALF_UP).add(CENTAVO);
				if (imp.importe().compareTo(maximo) > 0) {
					avisos.add(Aviso.error("impuesto-excede", campo, diferencia(maximo.subtract(CENTAVO), imp.importe())));
				}
			}
		}
	}

	private static void total(DatosFactura d, List<Aviso> avisos) {
		if (d.subtotal() == null || d.total() == null) {
			return;
		}
		BigDecimal esperado = d.subtotal().subtract(cero(d.descuento())).add(cero(d.otrosCargos()));
		for (Impuesto i : d.impuestos()) {
			esperado = i.retenido() ? esperado.subtract(cero(i.importe())) : esperado.add(cero(i.importe()));
		}
		if (lejos(esperado, d.total(), margen(d.impuestos().size()))) {
			avisos.add(Aviso.error("total-no-cuadra", "total", diferencia(esperado, d.total())));
		}
	}

	private static void fiscal(DatosFactura d, List<Aviso> avisos) {
		// Solo se exige el formato de RFC cuando el documento parece mexicano
		if (!"MXN".equals(d.moneda()) && vacio(d.uuid())) {
			return;
		}
		if (!vacio(d.proveedor().idFiscal()) && !esRfc(d.proveedor().idFiscal())) {
			avisos.add(Aviso.error("rfc-formato", "proveedor.idFiscal", Map.of()));
		}
		if (!vacio(d.receptor().idFiscal()) && !esRfc(d.receptor().idFiscal())) {
			avisos.add(Aviso.error("rfc-formato", "receptor.idFiscal", Map.of()));
		}
	}

	private static void fecha(DatosFactura d, LocalDate hoy, List<Aviso> avisos) {
		if (d.fecha() == null) {
			return;
		}
		if (d.fecha().isAfter(hoy.plusDays(1))) {
			avisos.add(Aviso.error("fecha-futura", "fecha", Map.of()));
		} else if (d.fecha().isBefore(hoy.minusYears(5))) {
			avisos.add(Aviso.duda("fecha-antigua", "fecha", Map.of()));
		}
		FechaImpresa impresa = FechaImpresa.leer(d.fechaImpresa(), esMexicana(d));
		if (impresa != null && !impresa.fecha().equals(d.fecha())) {
			avisos.add(Aviso.duda(impresa.ambigua() ? "fecha-ambigua" : "fecha-distinta", "fecha",
					Map.of("impresa", d.fechaImpresa(), "leida", d.fecha().toString(), "esperada", impresa.fecha().toString())));
		}
	}

	// En México se escribe primero el día; en Estados Unidos, el mes
	static boolean esMexicana(DatosFactura d) {
		return "MXN".equals(d.moneda()) || !vacio(d.uuid()) || esRfc(d.proveedor().idFiscal());
	}

	static boolean esRfc(String valor) {
		return valor != null && RFC.matcher(valor).matches();
	}

	private static BigDecimal trasladados(DatosFactura d) {
		return d.impuestos().stream().filter(i -> !i.retenido()).map(i -> cero(i.importe())).reduce(BigDecimal.ZERO,
				BigDecimal::add);
	}

	private static BigDecimal margen(int sumandos) {
		return CENTAVO.add(MEDIO.multiply(new BigDecimal(sumandos)));
	}

	private static boolean lejos(BigDecimal a, BigDecimal b, BigDecimal margen) {
		return a.subtract(b).abs().compareTo(margen) > 0;
	}

	private static Map<String, String> diferencia(BigDecimal esperado, BigDecimal leido) {
		BigDecimal redondo = esperado.setScale(2, RoundingMode.HALF_UP);
		return Map.of("esperado", redondo.toPlainString(), "leido", leido.setScale(2, RoundingMode.HALF_UP).toPlainString(),
				"diferencia", leido.subtract(redondo).abs().setScale(2, RoundingMode.HALF_UP).toPlainString());
	}

	private static BigDecimal cero(BigDecimal valor) {
		return valor == null ? BigDecimal.ZERO : valor;
	}

	private static boolean vacio(String valor) {
		return valor == null || valor.isBlank();
	}
}
