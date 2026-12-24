package com.foja.modelo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Lo que dice el documento, sin corregir nada
public record DatosFactura(String tipo, Parte proveedor, Parte receptor, String folio, String uuid, LocalDate fecha,
		String fechaImpresa, String moneda, BigDecimal tipoCambio, BigDecimal subtotal, BigDecimal descuento,
		BigDecimal otrosCargos, BigDecimal total, List<Concepto> conceptos, List<Impuesto> impuestos) {

	public DatosFactura {
		proveedor = proveedor == null ? new Parte(null, null) : proveedor;
		receptor = receptor == null ? new Parte(null, null) : receptor;
		conceptos = conceptos == null ? List.of() : List.copyOf(conceptos);
		impuestos = impuestos == null ? List.of() : List.copyOf(impuestos);
	}

	public record Parte(String nombre, String idFiscal) {
	}

	public record Concepto(String descripcion, BigDecimal cantidad, String unidad, BigDecimal precio,
			BigDecimal importe, BigDecimal descuento) {
	}

	// La tasa va en porcentaje: 16 es 16 %
	public record Impuesto(String nombre, BigDecimal tasa, BigDecimal importe, boolean retenido) {
	}

	// Pago, nómina y traslado se reconocen, pero no son un gasto
	public boolean esGasto() {
		return !"pago".equals(tipo) && !"nomina".equals(tipo) && !"traslado".equals(tipo);
	}
}
