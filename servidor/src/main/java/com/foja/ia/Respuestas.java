package com.foja.ia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

import com.foja.config.Json;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

// Pasa el JSON del modelo a datos propios sin confiar en que venga bien
public final class Respuestas {

	private static final int LARGO = 300;
	private static final BigDecimal TOPE = new BigDecimal("1000000000");

	private Respuestas() {
	}

	public static DatosFactura leer(String json) {
		JsonNode r;
		try {
			r = Json.MAPPER.readTree(json);
		} catch (JacksonException e) {
			throw new FallaIA(FallaIA.Clase.DEFINITIVA, "respuesta-invalida");
		}
		if (!r.isObject() || !r.has("total") || !r.path("lines").isArray()) {
			throw new FallaIA(FallaIA.Clase.DEFINITIVA, "respuesta-invalida");
		}
		List<Concepto> conceptos = new ArrayList<>();
		for (JsonNode c : r.path("lines")) {
			if (conceptos.size() < 200) {
				conceptos.add(new Concepto(texto(c, "description"), numero(c, "quantity"), null, numero(c, "unit_price"),
						numero(c, "amount"), null));
			}
		}
		List<Impuesto> impuestos = new ArrayList<>();
		for (JsonNode i : r.path("taxes")) {
			if (impuestos.size() < 20) {
				impuestos.add(new Impuesto(texto(i, "name"), positivo(i, "rate"), positivo(i, "amount"),
						i.path("withheld").asBoolean(false)));
			}
		}
		String tipo = texto(r, "type");
		return new DatosFactura(tipo != null && List.of("factura", "ticket", "nota_credito").contains(tipo) ? tipo : "otro",
				new Parte(texto(r, "supplier"), fiscal(r, "supplier_tax_id")),
				new Parte(texto(r, "customer"), fiscal(r, "customer_tax_id")), texto(r, "number"), mayusculas(texto(r, "uuid")),
				fecha(texto(r, "date")), texto(r, "date_printed"), moneda(texto(r, "currency")), null, numero(r, "subtotal"),
				sinCero(positivo(r, "discount")), sinCero(positivo(r, "other_charges")), numero(r, "total"), conceptos, impuestos);
	}

	// El camino contrario, para el simulador y las pruebas
	public static String escribir(DatosFactura d) {
		ObjectNode r = Json.MAPPER.createObjectNode();
		r.put("type", d.tipo()).put("supplier", d.proveedor().nombre()).put("supplier_tax_id", d.proveedor().idFiscal());
		r.put("customer", d.receptor().nombre()).put("customer_tax_id", d.receptor().idFiscal());
		r.put("number", d.folio()).put("uuid", d.uuid()).put("date_printed", d.fechaImpresa());
		r.put("date", d.fecha() == null ? null : d.fecha().toString()).put("currency", d.moneda());
		var lineas = r.putArray("lines");
		for (Concepto c : d.conceptos()) {
			lineas.addObject().put("description", c.descripcion()).put("quantity", c.cantidad()).put("unit_price", c.precio())
					.put("amount", c.importe());
		}
		r.put("subtotal", d.subtotal()).put("discount", d.descuento()).put("other_charges", d.otrosCargos());
		var impuestos = r.putArray("taxes");
		for (Impuesto i : d.impuestos()) {
			impuestos.addObject().put("name", i.nombre()).put("rate", i.tasa()).put("amount", i.importe()).put("withheld", i.retenido());
		}
		r.put("total", d.total());
		return Json.MAPPER.writeValueAsString(r);
	}

	private static String texto(JsonNode nodo, String campo) {
		JsonNode valor = nodo.path(campo);
		if (!valor.isString()) {
			return null;
		}
		// A veces el modelo escribe los acentos como código HTML: Consultor&iacute;a
		String limpio = HtmlUtils.htmlUnescape(valor.asString()).replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").strip();
		if (limpio.isEmpty() || limpio.equalsIgnoreCase("null")) {
			return null;
		}
		return limpio.length() > LARGO ? limpio.substring(0, LARGO) : limpio;
	}

	private static BigDecimal numero(JsonNode nodo, String campo) {
		JsonNode valor = nodo.path(campo);
		if (!valor.isNumber()) {
			return null;
		}
		BigDecimal n = valor.decimalValue();
		// Un número absurdo no cabe en la base y no es un importe
		if (n.abs().compareTo(TOPE) >= 0) {
			return null;
		}
		return n.scale() > 6 ? n.setScale(6, java.math.RoundingMode.HALF_UP) : n;
	}

	private static BigDecimal positivo(JsonNode nodo, String campo) {
		BigDecimal n = numero(nodo, campo);
		return n == null ? null : n.abs();
	}

	private static BigDecimal sinCero(BigDecimal n) {
		return n == null || n.signum() == 0 ? null : n;
	}

	private static LocalDate fecha(String valor) {
		try {
			return valor == null ? null : LocalDate.parse(valor);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	private static String moneda(String valor) {
		return valor != null && valor.matches("[A-Za-z]{3}") ? valor.toUpperCase(Locale.ROOT) : null;
	}

	private static String fiscal(JsonNode nodo, String campo) {
		String valor = mayusculas(texto(nodo, campo));
		return valor == null ? null : valor.replaceFirst("^(R\\.?F\\.?C\\.?|EIN|TAX ID)[:\\s]+", "").replace(" ", "");
	}

	private static String mayusculas(String valor) {
		return valor == null ? null : valor.toUpperCase(Locale.ROOT);
	}
}
