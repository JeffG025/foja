package com.foja.examen;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import javax.imageio.ImageIO;

import com.foja.archivos.Enderezar;
import com.foja.archivos.Huella;
import com.foja.archivos.Paginas;
import com.foja.archivos.TipoArchivo;
import com.foja.comprobar.Testigo;
import com.foja.config.Json;
import com.foja.config.Opciones;
import com.foja.ia.FallaIA;
import com.foja.ia.LectorGemini;
import com.foja.ia.LectorIA;
import com.foja.ia.Respuestas;

// Lee los 40 documentos ficticios, los compara con sus respuestas y dice cuánto acertó
public final class Examen {

	static final List<String> VARIANTES = List.of("imagen", "enderezada", "pdf");
	// Las fechas se juzgan desde aquí, para que la cifra salga igual cualquier día
	private static final LocalDate HOY = LocalDate.parse("2026-12-24");

	// Lo que respondió el modelo, guardado para repetir la cuenta sin clave
	record Guardada(String huella, String modelo, String instrucciones, String respuesta, String error, int tokensEntrada, int tokensSalida,
			int milisegundos) {
	}

	private final Path documentos;
	private final Path examen;
	private final PrintStream salida;

	Examen(Path documentos, Path examen, PrintStream salida) {
		this.documentos = documentos;
		this.examen = examen;
		this.salida = salida;
	}

	public static void main(String[] args) throws Exception {
		PrintStream salida = new PrintStream(System.out, true, StandardCharsets.UTF_8);
		String orden = args.length > 0 ? args[0] : "repetir";
		String variante = args.length > 1 ? args[1] : "imagen";
		if (!VARIANTES.contains(variante) || !List.of("leer", "repetir").contains(orden)) {
			salida.println("Uso: examen leer|repetir [imagen|enderezada|pdf]");
			return;
		}
		Examen e = new Examen(Path.of("../documentos/examen"), Path.of("../examen"), salida);
		if (orden.equals("leer")) {
			Opciones.Ia ia = opciones();
			if (!ia.conClave()) {
				salida.println("Falta GEMINI_API_KEY en el archivo .env");
				return;
			}
			e.leer(new LectorGemini(ia), ia.modelo(), LectorGemini.INSTRUCCIONES, variante, 60_000 / ia.porMinuto() + 300);
		}
		e.calificar(variante);
	}

	// Lo ya leído con el mismo modelo y las mismas instrucciones no se repite: así se puede seguir otro día
	void leer(LectorIA lector, String modelo, String instrucciones, String variante, long pausa) throws IOException, InterruptedException {
		List<Path> archivos = archivos();
		int n = 0;
		for (Path archivo : archivos) {
			n++;
			byte[] contenido = Files.readAllBytes(archivo);
			String huella = Huella.de(contenido);
			Guardada previa = guardada(variante, archivo);
			if (previa != null && previa.error() == null && previa.huella().equals(huella) && previa.modelo().equals(modelo)
					&& previa.instrucciones().equals(instrucciones)) {
				continue;
			}
			Guardada nueva = null;
			for (int intento = 1; nueva == null; intento++) {
				long inicio = System.currentTimeMillis();
				try {
					LectorIA.Lectura l = lector.leer(huella, partes(archivo, contenido, variante));
					nueva = new Guardada(huella, modelo, instrucciones, l.respuesta(), null, l.tokensEntrada(), l.tokensSalida(), l.milisegundos());
				} catch (FallaIA e) {
					if (e.clase() == FallaIA.Clase.CUPO_DEL_DIA || e.clase() == FallaIA.Clase.CLAVE_INVALIDA) {
						salida.println("Se detuvo en " + archivo.getFileName() + ": " + e.getMessage() + ". Lo leído queda guardado.");
						return;
					}
					// Un documento que no se pudo leer cuenta como fallo, pero antes se intenta tres veces
					if (e.clase() == FallaIA.Clase.DEFINITIVA || intento == 3) {
						nueva = new Guardada(huella, modelo, instrucciones, null, e.getMessage(), 0, 0, 0);
					} else {
						Thread.sleep(Math.min(20_000, pausa * 5));
					}
				}
				Thread.sleep(Math.max(0, pausa - (System.currentTimeMillis() - inicio)));
			}
			Path destino = ruta(variante, archivo);
			Files.createDirectories(destino.getParent());
			Files.writeString(destino, Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(nueva).replace("\r\n", "\n") + "\n");
			salida.println(n + "/" + archivos.size() + " " + archivo.getFileName() + (nueva.error() == null ? "" : "  ERROR " + nueva.error()));
		}
	}

	Corrida calificar(String variante) throws IOException {
		List<Corrida.Hoja> hojas = new ArrayList<>();
		Map<String, int[]> porCampo = new LinkedHashMap<>();
		String modelo = null;
		String instrucciones = null;
		for (Path archivo : archivos()) {
			Guardada g = guardada(variante, archivo);
			if (g == null) {
				salida.println("Sin medir: falta leer " + archivo.getFileName() + " (variante " + variante + "). Usa: examen leer " + variante);
				return null;
			}
			modelo = g.modelo();
			instrucciones = g.instrucciones();
			hojas.add(hoja(archivo, g, porCampo));
		}
		Corrida corrida = new Corrida(variante, modelo, instrucciones, Instant.now(), Corrida.resumir(hojas, porCampo), hojas);
		Corridas corridas = new Corridas(examen);
		Corrida previa = Corridas.anterior(corridas.todas(), variante);
		salida.println("Guardado en " + corridas.guardar(corrida));
		mostrar(corrida, previa);
		return corrida;
	}

	private Corrida.Hoja hoja(Path archivo, Guardada g, Map<String, int[]> porCampo) throws IOException {
		Respuesta esperada = Json.MAPPER.readValue(Files.readString(conJson(archivo)), Respuesta.class);
		TipoArchivo tipo = TipoArchivo.detectar(Files.readAllBytes(archivo));
		Testigo testigo = new Testigo(tipo == TipoArchivo.PDF ? Paginas.palabras(Files.readAllBytes(archivo)) : List.of());
		var datos = g.respuesta() == null ? vacia() : Respuestas.leer(g.respuesta());
		var c = Calificador.calificar(esperada.datos(), datos, testigo, HOY);
		c.porGrupo().forEach((campo, v) -> {
			int[] suma = porCampo.computeIfAbsent(campo, x -> new int[2]);
			suma[0] += v[0];
			suma[1] += v[1];
		});
		return new Corrida.Hoja(archivo.getFileName().toString(), grupo(archivo), g.error(), c.datos(), c.aciertos(), c.fallos(),
				g.error() == null ? c.avisosFalsos() : List.of(), c.conAviso(), g.tokensEntrada(), g.tokensSalida(), g.milisegundos());
	}

	private void mostrar(Corrida c, Corrida anterior) {
		var r = c.resumen();
		salida.printf("%nModelo %s, instrucciones %s, variante %s%n", c.modelo(), c.instrucciones(), c.variante());
		salida.printf("Datos correctos          %s%n", texto(r.datos()));
		salida.printf("Documentos perfectos     %s%n", texto(r.perfectos()));
		salida.printf("Errores sin aviso        %d datos, %d documentos sin ningún aviso%n", r.erroresSinAviso(), r.documentosMalosSinAviso());
		salida.printf("Avisos falsos            %d%n", r.avisosFalsos());
		salida.printf("Totales mal detectados   %s%n", texto(r.totalesMalDetectados()));
		salida.printf("Trampas resistidas       %s%n", texto(r.trampasResistidas()));
		salida.printf("Sin leer                 %d%n", r.sinLeer());
		salida.printf("Por documento            %d tokens, %.1f s; US$%s por 1,000%n%n", r.tokensPorDocumento(), r.milisegundosPorDocumento() / 1000.0, r.dolaresPorMil());
		r.porCampo().forEach((campo, v) -> salida.printf("  %-24s %s%n", campo, texto(v)));
		salida.println();
		for (var h : c.documentos()) {
			if (h.error() != null) {
				salida.println(h.archivo() + ": no se pudo leer, " + h.error());
			}
			h.fallos().stream().filter(f -> h.error() == null).forEach(f -> salida.printf("%s  %s: decía %s, leyó %s%s%n", h.archivo(), f.campo(),
					f.esperado(), f.leido(), f.avisado() ? "" : "  SIN AVISO"));
			h.avisosFalsos().forEach(a -> salida.println(h.archivo() + "  aviso falso: " + a));
		}
		if (anterior != null) {
			salida.printf("%nContra la corrida anterior (%s, instrucciones %s):%n", anterior.modelo(), anterior.instrucciones());
			var cambios = c.contra(anterior);
			cambios.forEach(x -> salida.printf("  %s %s: de %d a %d fallos%n", x.fallosAhora() < x.fallosAntes() ? "mejoró" : "empeoró",
					x.archivo(), x.fallosAntes(), x.fallosAhora()));
			if (cambios.isEmpty()) {
				salida.println("  sin cambios");
			}
		}
	}

	private static String texto(Corrida.Cuenta c) {
		// 100 % solo si no hubo ningún fallo
		double porciento = c.bien() == c.de() ? 100 : Math.min(99.9, Math.round(1000.0 * c.bien() / c.de()) / 10.0);
		return c.bien() + " de " + c.de() + (c.de() == 0 ? "" : " (" + porciento + " %)");
	}

	private static List<LectorIA.Parte> partes(Path archivo, byte[] contenido, String variante) throws IOException {
		TipoArchivo tipo = TipoArchivo.detectar(contenido);
		if (variante.equals("pdf") && tipo == TipoArchivo.PDF) {
			return List.of(new LectorIA.Parte("application/pdf", contenido));
		}
		List<LectorIA.Parte> partes = new ArrayList<>();
		for (byte[] pagina : Paginas.preparar(tipo, contenido).paginas()) {
			byte[] lista = !variante.equals("enderezada") ? pagina
					: Paginas.jpg(Enderezar.aplicar(ImageIO.read(new ByteArrayInputStream(pagina))), 0.88f);
			partes.add(new LectorIA.Parte("image/jpeg", lista));
		}
		return partes;
	}

	private List<Path> archivos() throws IOException {
		try (var lista = Files.list(documentos)) {
			return lista.filter(p -> !p.toString().endsWith(".json")).sorted().toList();
		}
	}

	static String grupo(Path archivo) {
		String nombre = archivo.getFileName().toString().replaceFirst("-\\d+\\.[a-z]+$", "");
		return nombre.equals("angulo") || nombre.equals("de-lado") ? "girado" : nombre;
	}

	private Guardada guardada(String variante, Path archivo) throws IOException {
		Path p = ruta(variante, archivo);
		return Files.exists(p) ? Json.MAPPER.readValue(Files.readString(p), Guardada.class) : null;
	}

	private Path ruta(String variante, Path archivo) {
		return examen.resolve("respuestas").resolve(variante).resolve(conJson(archivo).getFileName());
	}

	private static Path conJson(Path archivo) {
		return archivo.resolveSibling(archivo.getFileName().toString().replaceFirst("\\.[a-z]+$", ".json"));
	}

	private static com.foja.modelo.DatosFactura vacia() {
		return new com.foja.modelo.DatosFactura("otro", null, null, null, null, null, null, null, null, null, null, null, null, null, null);
	}

	private static Opciones.Ia opciones() throws IOException {
		Properties env = new Properties();
		Path archivo = Path.of("../.env");
		if (Files.exists(archivo)) {
			env.load(Files.newBufferedReader(archivo));
		}
		return new Opciones.Ia(valor(env, "GEMINI_API_KEY", ""), valor(env, "GEMINI_MODELO", "gemini-3.5-flash-lite"),
				"https://generativelanguage.googleapis.com/v1beta", Integer.parseInt(valor(env, "GEMINI_POR_MINUTO", "15")), 500);
	}

	private static String valor(Properties env, String clave, String defecto) {
		String delSistema = System.getenv(clave);
		return delSistema != null && !delSistema.isBlank() ? delSistema : env.getProperty(clave, defecto).strip();
	}
}
