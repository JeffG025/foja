package com.foja.comprobar;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.foja.config.Json;
import com.foja.modelo.DatosFactura;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

// La demo repite estas reglas en TypeScript: las dos versiones se miden contra el mismo archivo de casos
class ParidadTest {

	private static final Path CASOS = Path.of("../web/pruebas/casos.json");
	private static final LocalDate HOY = LocalDate.parse("2026-12-24");

	@Test
	void elArchivoDeCasosEstaAlDia() throws IOException {
		assertThat(Files.readString(CASOS)).as("Si cambiaste una regla, corre ParidadTest.main y luego pnpm test").isEqualTo(casos());
	}

	public static void main(String[] args) throws IOException {
		Files.createDirectories(CASOS.getParent());
		Files.writeString(CASOS, casos());
	}

	private static String casos() throws IOException {
		List<String> lineas = new ArrayList<>();
		try (var archivos = Files.list(Path.of("../documentos/ajuste"))) {
			for (Path p : archivos.filter(a -> a.toString().endsWith(".json") && !a.toString().contains("dos-paginas")).sorted().toList()) {
				JsonNode datos = Json.MAPPER.readTree(Files.readString(p)).path("datos");
				for (Consumer<ObjectNode> cambio : cambios()) {
					ObjectNode copia = (ObjectNode) datos.deepCopy();
					cambio.accept(copia);
					DatosFactura d = Json.MAPPER.treeToValue(copia, DatosFactura.class);
					ObjectNode caso = Json.MAPPER.createObjectNode();
					caso.set("datos", Json.MAPPER.valueToTree(d));
					caso.set("avisos", Json.MAPPER.valueToTree(ordenados(d)));
					lineas.add(Json.MAPPER.writeValueAsString(caso));
				}
			}
		}
		return "{\"hoy\":\"" + HOY + "\",\"casos\":[\n" + String.join(",\n", lineas) + "\n]}\n";
	}

	// Map.of no tiene orden fijo: se ordenan las claves para que el archivo salga siempre igual
	private static List<Object> ordenados(DatosFactura d) {
		return Comprobador.revisar(d, HOY).stream().map(a -> (Object) new com.foja.modelo.Aviso(a.codigo(), a.campo(), a.gravedad(),
				new java.util.TreeMap<>(a.datos()))).toList();
	}

	private static List<Consumer<ObjectNode>> cambios() {
		List<Consumer<ObjectNode>> lista = new ArrayList<>();
		lista.add(d -> {
		});
		for (String total : List.of("0.01", "0.03", "0.004", "-10", "999999.999999")) {
			lista.add(d -> d.put("total", new java.math.BigDecimal(d.path("total").asString("0")).add(new java.math.BigDecimal(total)).toPlainString()));
		}
		for (String campo : List.of("total", "subtotal", "fecha", "moneda", "folio")) {
			lista.add(d -> d.putNull(campo));
		}
		for (String impresa : List.of("05/12/2026", "12/05/26", "31/02/2026", "5 de diciembre de 2026", "Dec 5th, 2026", "2026-12-05", "24.11.2026", "sin fecha")) {
			lista.add(d -> d.put("fechaImpresa", impresa).put("fecha", "2026-12-05"));
		}
		lista.add(d -> d.put("fecha", "2026-12-26"));
		lista.add(d -> d.put("fecha", "2021-12-23"));
		lista.add(d -> d.put("tipo", "pago"));
		lista.add(d -> d.put("moneda", "USD").put("uuid", "x"));
		lista.add(d -> ((ObjectNode) d.path("proveedor")).put("idFiscal", "XAXX010101").put("nombre", "  "));
		lista.add(d -> d.set("conceptos", Json.MAPPER.createArrayNode()));
		lista.add(d -> primero(d, "conceptos").put("cantidad", "3.333333").put("precio", "7.777777"));
		lista.add(d -> primero(d, "conceptos").put("cantidad", "2").put("precio", "50").put("importe", "90").put("descuento", "10"));
		lista.add(d -> primero(d, "conceptos").putNull("importe"));
		lista.add(d -> d.put("descuento", "15.5").put("otrosCargos", "0.015"));
		lista.add(d -> {
			if (d.path("impuestos").size() > 0) {
				primero(d, "impuestos").put("retenido", true);
			}
		});
		lista.add(d -> {
			if (d.path("impuestos").size() > 0) {
				primero(d, "impuestos").put("tasa", "4.166667");
			}
		});
		lista.add(d -> ((ArrayNode) d.path("impuestos")).addObject().put("nombre", "IVA").put("tasa", "16").putNull("importe").put("retenido", false));
		return lista;
	}

	private static ObjectNode primero(ObjectNode d, String lista) {
		return (ObjectNode) d.path(lista).get(0);
	}
}
