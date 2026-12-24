package com.foja.examen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.foja.comprobar.Comprobador;
import com.foja.comprobar.Testigo;
import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;

// Compara lo que leyó la IA con lo que de verdad dice el documento
public final class Calificador {

	// grupo junta celdas del mismo tipo: todos los importes de renglón cuentan en "conceptos.importe"
	public record Fallo(String campo, String grupo, String esperado, String leido, boolean avisado) {
	}

	public record Calificacion(Map<String, int[]> porGrupo, List<Fallo> fallos, List<String> avisosFalsos, boolean conAviso) {

		public int datos() {
			return porGrupo.values().stream().mapToInt(v -> v[1]).sum();
		}

		public int aciertos() {
			return porGrupo.values().stream().mapToInt(v -> v[0]).sum();
		}
	}

	// Se compara la clave, que no distingue acentos ni puntuación; se enseña lo que venía escrito
	private record Valor(String clave, String escrito) {

		static final Valor NADA = new Valor(null, null);
	}

	private record Celda(String campo, String grupo, Valor esperado, Valor leido) {
	}

	private Calificador() {
	}

	public static Calificacion calificar(DatosFactura esperado, DatosFactura leido, Testigo testigo, LocalDate hoy) {
		List<Aviso> avisos = new ArrayList<>(Comprobador.revisar(leido, hoy));
		avisos.addAll(testigo.revisar(leido));
		avisos.removeIf(a -> a.gravedad().equals("nota"));
		Map<String, int[]> porGrupo = new LinkedHashMap<>();
		List<Celda> malas = new ArrayList<>();
		for (Celda c : celdas(esperado, leido)) {
			// Un dato que no viene y tampoco se inventó no cuenta como acierto: inflaría la cifra
			if (c.esperado().clave() == null && c.leido().clave() == null) {
				continue;
			}
			int[] cuenta = porGrupo.computeIfAbsent(c.grupo(), g -> new int[2]);
			cuenta[1]++;
			if (igual(c.esperado(), c.leido())) {
				cuenta[0]++;
			} else {
				malas.add(c);
			}
		}
		List<Fallo> fallos = malas.stream().map(c -> new Fallo(c.campo(), c.grupo(), c.esperado().escrito(), c.leido().escrito(),
				avisos.stream().anyMatch(a -> cubre(a, c.campo())))).toList();
		return new Calificacion(porGrupo, fallos, falsos(esperado, avisos, malas, hoy), !avisos.isEmpty());
	}

	// Un aviso es falso si todo lo que señala está bien leído y el papel no trae ese problema
	private static List<String> falsos(DatosFactura esperado, List<Aviso> avisos, List<Celda> malas, LocalDate hoy) {
		Set<String> delPapel = new HashSet<>();
		Comprobador.revisar(esperado, hoy).forEach(a -> delPapel.add(a.codigo() + a.campo()));
		return avisos.stream().filter(a -> !delPapel.contains(a.codigo() + a.campo()) && malas.stream().noneMatch(c -> cubre(a, c.campo())))
				.map(a -> a.codigo() + " " + a.campo()).toList();
	}

	// Qué datos hace revisar cada aviso
	private static boolean cubre(Aviso a, String campo) {
		return a.campo().equals(campo) || switch (a.codigo()) {
			case "total-no-cuadra" -> Set.of("subtotal", "descuento", "otrosCargos", "total").contains(campo) || campo.matches("impuestos\\..*");
			case "conceptos-no-suman" -> campo.equals("subtotal") || campo.matches("conceptos\\..*\\.importe");
			case "renglon-no-cuadra" -> campo.startsWith(a.campo().replace("importe", ""));
			case "impuesto-excede" -> campo.startsWith(a.campo().replace("importe", ""));
			default -> false;
		};
	}

	private static List<Celda> celdas(DatosFactura e, DatosFactura l) {
		List<Celda> lista = new ArrayList<>();
		una(lista, "proveedor.nombre", texto(e.proveedor().nombre()), texto(l.proveedor().nombre()));
		una(lista, "proveedor.idFiscal", texto(e.proveedor().idFiscal()), texto(l.proveedor().idFiscal()));
		una(lista, "receptor.nombre", texto(e.receptor().nombre()), texto(l.receptor().nombre()));
		una(lista, "receptor.idFiscal", texto(e.receptor().idFiscal()), texto(l.receptor().idFiscal()));
		una(lista, "folio", texto(e.folio()), texto(l.folio()));
		una(lista, "uuid", texto(e.uuid()), texto(l.uuid()));
		una(lista, "fecha", exacto(e.fecha()), exacto(l.fecha()));
		una(lista, "moneda", exacto(e.moneda()), exacto(l.moneda()));
		una(lista, "subtotal", n(e.subtotal()), n(l.subtotal()));
		una(lista, "descuento", n(e.descuento()), n(l.descuento()));
		una(lista, "otrosCargos", n(e.otrosCargos()), n(l.otrosCargos()));
		una(lista, "total", n(e.total()), n(l.total()));
		conceptos(lista, e.conceptos(), l.conceptos());
		impuestos(lista, e.impuestos(), l.impuestos());
		return lista;
	}

	private static void una(List<Celda> lista, String campo, Valor esperado, Valor leido) {
		lista.add(new Celda(campo, campo, esperado, leido));
	}

	private static void conceptos(List<Celda> lista, List<Concepto> esperados, List<Concepto> leidos) {
		int[] pareja = parejas(esperados.size(), leidos.size(), (i, j) -> parecido(esperados.get(i), leidos.get(j)));
		Set<Integer> usados = new HashSet<>();
		Concepto nada = new Concepto(null, null, null, null, null, null);
		for (int i = 0; i < esperados.size(); i++) {
			renglon(lista, pareja[i] < 0 ? "conceptos.falta." + i : "conceptos." + pareja[i], esperados.get(i), pareja[i] < 0 ? nada : leidos.get(pareja[i]));
			usados.add(pareja[i]);
		}
		for (int j = 0; j < leidos.size(); j++) {
			if (!usados.contains(j)) {
				renglon(lista, "conceptos." + j, nada, leidos.get(j));
			}
		}
	}

	private static void renglon(List<Celda> lista, String base, Concepto e, Concepto l) {
		lista.add(new Celda(base + ".descripcion", "conceptos.descripcion", texto(e.descripcion()), texto(l.descripcion())));
		lista.add(new Celda(base + ".cantidad", "conceptos.cantidad", n(e.cantidad()), n(l.cantidad())));
		lista.add(new Celda(base + ".precio", "conceptos.precio", n(e.precio()), n(l.precio())));
		lista.add(new Celda(base + ".importe", "conceptos.importe", n(e.importe()), n(l.importe())));
	}

	private static void impuestos(List<Celda> lista, List<Impuesto> esperados, List<Impuesto> leidos) {
		int[] pareja = parejas(esperados.size(), leidos.size(), (i, j) -> parecido(esperados.get(i), leidos.get(j)));
		Set<Integer> usados = new HashSet<>();
		for (int i = 0; i < esperados.size(); i++) {
			impuesto(lista, pareja[i] < 0 ? "impuestos.falta." + i : "impuestos." + pareja[i], esperados.get(i), pareja[i] < 0 ? null : leidos.get(pareja[i]));
			usados.add(pareja[i]);
		}
		for (int j = 0; j < leidos.size(); j++) {
			if (!usados.contains(j)) {
				impuesto(lista, "impuestos." + j, null, leidos.get(j));
			}
		}
	}

	private static void impuesto(List<Celda> lista, String base, Impuesto e, Impuesto l) {
		lista.add(new Celda(base + ".nombre", "impuestos.nombre", texto(e == null ? null : e.nombre()), texto(l == null ? null : l.nombre())));
		lista.add(new Celda(base + ".tasa", "impuestos.tasa", n(e == null ? null : e.tasa()), n(l == null ? null : l.tasa())));
		lista.add(new Celda(base + ".importe", "impuestos.importe", signo(e), signo(l)));
	}

	// Sumar un impuesto que se retiene cuenta como importe equivocado
	private static Valor signo(Impuesto i) {
		return i == null || i.importe() == null ? Valor.NADA : n(i.retenido() ? i.importe().negate() : i.importe());
	}

	private interface Parecido {
		int entre(int i, int j);
	}

	// Junta cada renglón esperado con el leído que más se le parece, para que uno perdido no arrastre a los demás
	private static int[] parejas(int esperados, int leidos, Parecido parecido) {
		int[] pareja = new int[esperados];
		boolean[] usado = new boolean[leidos];
		java.util.Arrays.fill(pareja, -1);
		for (int minimo = 5; minimo >= 1; minimo--) {
			for (int i = 0; i < esperados; i++) {
				for (int j = 0; pareja[i] < 0 && j < leidos; j++) {
					if (!usado[j] && parecido.entre(i, j) >= minimo) {
						pareja[i] = j;
						usado[j] = true;
					}
				}
			}
		}
		return pareja;
	}

	private static int parecido(Concepto a, Concepto b) {
		return 2 * uno(igual(texto(a.descripcion()), texto(b.descripcion()))) + uno(igual(n(a.importe()), n(b.importe())))
				+ uno(igual(n(a.precio()), n(b.precio()))) + uno(igual(n(a.cantidad()), n(b.cantidad())));
	}

	private static int parecido(Impuesto a, Impuesto b) {
		return 2 * uno(igual(n(a.importe()), n(b.importe()))) + uno(igual(n(a.tasa()), n(b.tasa())))
				+ uno(igual(texto(a.nombre()), texto(b.nombre()))) + uno(a.retenido() == b.retenido());
	}

	private static int uno(boolean si) {
		return si ? 1 : 0;
	}

	private static boolean igual(Valor a, Valor b) {
		return Objects.equals(a.clave(), b.clave());
	}

	// No cuentan mayúsculas, acentos ni puntuación
	private static Valor texto(String valor) {
		String simple = Testigo.simple(valor);
		return simple.isEmpty() ? Valor.NADA : new Valor(simple, valor);
	}

	private static Valor n(BigDecimal valor) {
		return exacto(valor == null ? null : valor.stripTrailingZeros().toPlainString());
	}

	private static Valor exacto(Object valor) {
		return valor == null ? Valor.NADA : new Valor(valor.toString(), valor.toString());
	}
}
