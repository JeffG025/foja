package com.foja.ejemplos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;

// Arma un documento ficticio y calcula sus importes
final class Hoja {

	static final Parte NEGOCIO = new Parte("Repostería Luna de Azúcar", "RLA190315XX2");
	private static final BigDecimal CIEN = new BigDecimal(100);
	private static final Locale MX = Locale.forLanguageTag("es-MX");

	final String archivo;
	final String plantilla;
	String efecto = "";
	String trampa = "";
	private String tipo = "factura";
	private String idioma = "es";
	private String moneda = "MXN";
	private Parte proveedor;
	private Parte receptor = NEGOCIO;
	private String folio;
	private String uuid;
	private LocalDate fecha;
	private String formato = "dd/MM/yyyy";
	private BigDecimal descuento;
	private BigDecimal otros;
	private BigDecimal totalImpreso;
	private BigDecimal ivaIncluido;
	private final List<Concepto> conceptos = new ArrayList<>();
	private final List<Impuesto> tasas = new ArrayList<>();

	private Hoja(String archivo, String plantilla) {
		this.archivo = archivo;
		this.plantilla = plantilla;
	}

	static Hoja mx(String archivo, String plantilla, String proveedor, String rfc, String folio, String fecha) {
		Hoja h = new Hoja(archivo, plantilla);
		h.proveedor = new Parte(proveedor, rfc);
		h.folio = folio;
		h.fecha = LocalDate.parse(fecha);
		return h;
	}

	static Hoja us(String archivo, String plantilla, String proveedor, String ein, String folio, String fecha) {
		Hoja h = mx(archivo, plantilla, proveedor, ein, folio, fecha);
		h.idioma = "en";
		h.moneda = "USD";
		h.receptor = new Parte(NEGOCIO.nombre(), null);
		h.formato = "MMM d, yyyy";
		return h;
	}

	// Un ticket no dice a nombre de quién va, y sus precios ya traen el IVA
	Hoja ticket(String iva) {
		tipo = "ticket";
		receptor = null;
		ivaIncluido = iva == null ? null : n(iva);
		return this;
	}

	Hoja con(String cantidad, String descripcion, String precio) {
		BigDecimal c = n(cantidad);
		BigDecimal p = n(precio);
		conceptos.add(new Concepto(descripcion, c, null, p, dos(c.multiply(p)), null));
		return this;
	}

	Hoja impuesto(String nombre, String tasa) {
		tasas.add(new Impuesto(nombre, n(tasa), null, false));
		return this;
	}

	Hoja retencion(String nombre, String tasa) {
		tasas.add(new Impuesto(nombre, n(tasa), null, true));
		return this;
	}

	Hoja descuento(String valor) {
		descuento = n(valor);
		return this;
	}

	Hoja otros(String valor) {
		otros = n(valor);
		return this;
	}

	Hoja uuid(String valor) {
		uuid = valor;
		return this;
	}

	Hoja fechaComo(String valor) {
		formato = valor;
		return this;
	}

	Hoja moneda(String valor) {
		moneda = valor;
		return this;
	}

	Hoja para(String nombre, String rfc) {
		receptor = new Parte(nombre, rfc);
		return this;
	}

	// El papel trae un total que no sale de sus propias sumas
	Hoja totalMal(String valor) {
		totalImpreso = n(valor);
		trampa = "total mal";
		return this;
	}

	Hoja trampa(String valor) {
		trampa = valor;
		return this;
	}

	Hoja efecto(String valor) {
		efecto = valor;
		return this;
	}

	String idioma() {
		return idioma;
	}

	DatosFactura datos() {
		BigDecimal suma = conceptos.stream().map(Concepto::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal subtotal = suma;
		List<Impuesto> impuestos = new ArrayList<>();
		if (ivaIncluido != null) {
			subtotal = dos(suma.multiply(CIEN).divide(CIEN.add(ivaIncluido), 6, RoundingMode.HALF_UP));
			impuestos.add(new Impuesto("IVA", ivaIncluido, suma.subtract(subtotal), false));
		}
		BigDecimal base = subtotal.subtract(descuento == null ? BigDecimal.ZERO : descuento);
		BigDecimal total = base.add(otros == null ? BigDecimal.ZERO : otros);
		for (Impuesto i : impuestos) {
			total = total.add(i.importe());
		}
		for (Impuesto t : tasas) {
			// El IVA se cobra también sobre el IEPS
			BigDecimal gravado = impuestos.stream().filter(i -> "IEPS".equals(i.nombre())).map(Impuesto::importe)
					.reduce(base, BigDecimal::add);
			BigDecimal importe = dos(gravado.multiply(t.tasa()).divide(CIEN));
			impuestos.add(new Impuesto(t.nombre(), t.tasa(), importe, t.retenido()));
			total = t.retenido() ? total.subtract(importe) : total.add(importe);
		}
		String impresa = fecha.format(DateTimeFormatter.ofPattern(formato, idioma.equals("es") ? MX : Locale.US));
		return new DatosFactura(tipo, proveedor, receptor, folio, uuid, fecha, impresa, moneda, null, subtotal, descuento,
				otros, totalImpreso == null ? total : totalImpreso, impresos(), impuestos);
	}

	// El recibo solo imprime el importe de cada renglón
	private List<Concepto> impresos() {
		return !plantilla.equals("recibo") ? conceptos
				: conceptos.stream().map(c -> new Concepto(c.descripcion(), c.cantidad(), null, null, c.importe(), null)).toList();
	}

	private static BigDecimal n(String valor) {
		return new BigDecimal(valor);
	}

	private static BigDecimal dos(BigDecimal valor) {
		return valor.setScale(2, RoundingMode.HALF_UP);
	}
}
