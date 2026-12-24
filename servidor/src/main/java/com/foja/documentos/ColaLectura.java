package com.foja.documentos;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.foja.ajustes.Ajustes;
import com.foja.archivos.Almacen;
import com.foja.ia.Cupo;
import com.foja.ia.FallaIA;
import com.foja.ia.LectorIA;

// Lee los documentos en espera, uno por uno y sin pasar del cupo
@Component
public class ColaLectura {

	// Tras tantas fallas seguidas se rinde: un solo documento no debe acabarse el cupo del día
	static final int INTENTOS = 10;

	private static final Logger log = LoggerFactory.getLogger(ColaLectura.class);

	// Hasta cuándo no se le pide nada a Gemini, y por qué
	private record Pausa(Instant hasta, String motivo) {
	}

	private final RepositorioDocumentos documentos;
	private final ServicioDocumentos servicio;
	private final LectorIA lector;
	private final Cupo cupo;
	private final Ajustes ajustes;
	private final Almacen almacen;
	private final JdbcClient bd;
	private final Clock reloj;
	// Los que han fallado desde la última lectura buena: si son varios, el problema es Gemini y no un documento
	private final Set<Long> fallaron = new HashSet<>();
	private Pausa pausa = new Pausa(Instant.MIN, null);
	private volatile boolean lista;

	ColaLectura(RepositorioDocumentos documentos, ServicioDocumentos servicio, LectorIA lector, Cupo cupo, Ajustes ajustes,
			Almacen almacen, JdbcClient bd, Clock reloj) {
		this.documentos = documentos;
		this.servicio = servicio;
		this.lector = lector;
		this.cupo = cupo;
		this.ajustes = ajustes;
		this.almacen = almacen;
		this.bd = bd;
		this.reloj = reloj;
	}

	// Lo que se quedó a medias al cerrar vuelve a la fila
	@EventListener(ApplicationReadyEvent.class)
	void retomar() {
		bd.sql("UPDATE documento SET estado = 'en_espera', motivo = NULL WHERE estado = 'leyendo'").update();
		lista = true;
	}

	@Scheduled(fixedDelayString = "${foja.cola.cada}")
	void avanzar() {
		while (lista && leerUno()) {
			Thread.onSpinWait();
		}
	}

	boolean leerUno() {
		Documento d = documentos.findFirstByEstadoOrderByIntentosAscIdAsc(Documento.EN_ESPERA).orElse(null);
		if (d == null) {
			return false;
		}
		boolean conGemini = "gemini".equals(lector.origen());
		if (conGemini && detenida(d)) {
			return false;
		}
		marcar(d.getId(), Documento.LEYENDO, null);
		try {
			List<LectorIA.Parte> partes = almacen.paginas(d.getId(), d.getPaginas()).stream()
					.map(p -> new LectorIA.Parte("image/jpeg", p)).toList();
			if (conGemini) {
				cupo.apuntar();
			}
			servicio.terminar(d.getId(), lector.origen(), lector.leer(d.getHuella(), partes));
			fallaron.clear();
			// Gemini ya contesta: nadie en la fila espera por una falla
			bd.sql("UPDATE documento SET motivo = NULL WHERE estado = 'en_espera' AND motivo IS NOT NULL").update();
		} catch (FallaIA e) {
			return atender(d, e);
		} catch (RuntimeException e) {
			log.error("No se pudo leer el documento {}", d.getId(), e);
			marcar(d.getId(), Documento.ERROR, "inesperado");
		}
		return true;
	}

	// Anota en los que esperan por qué no avanza la fila
	private synchronized boolean detenida(Documento siguiente) {
		String freno = freno(siguiente);
		if (freno != null) {
			esperar(freno);
		}
		return freno != null;
	}

	// Con el permiso dado, nadie en la fila espera ya por eso
	@EventListener(Ajustes.PermisoDado.class)
	synchronized void alPermitir() {
		bd.sql("UPDATE documento SET motivo = NULL WHERE estado = 'en_espera' AND motivo = 'falta-permiso'").update();
	}

	private String freno(Documento siguiente) {
		if (!ajustes.permisoIA()) {
			return "falta-permiso";
		}
		if (!cupo.quedaHoy()) {
			return "cupo-dia";
		}
		// Solo crece la espera cuando Gemini falla; las demás pausas son fijas
		int espera = "ia-ocupada".equals(pausa.motivo()) ? espera(Math.max(siguiente.getIntentos(), fallaron.size())) : 0;
		if (!reloj.instant().isAfter(pausa.hasta().plusSeconds(espera))) {
			return pausa.motivo();
		}
		return cupo.cabeEsteMinuto() ? null : "cupo-minuto";
	}

	private boolean atender(Documento d, FallaIA e) {
		String estado = Documento.EN_ESPERA;
		String motivo = e.getMessage();
		switch (e.clase()) {
			case DEFINITIVA -> estado = Documento.ERROR;
			case CUPO_DEL_DIA -> cupo.agotar();
			case CUPO_DEL_MINUTO -> pausar(60, motivo);
			// La clave se lee al abrir Foja: hasta entonces no hay nada que intentar
			case CLAVE_INVALIDA -> pausar(Integer.MAX_VALUE, motivo);
			case SIN_CONEXION -> {
				cupo.devolver();
				pausar(20, motivo);
			}
			case OCUPADA -> {
				pausar(0, motivo);
				fallaron.add(d.getId());
				// Pasa al final de la fila para no detener a los demás
				bd.sql("UPDATE documento SET intentos = intentos + 1 WHERE id = ?").param(d.getId()).update();
				if (d.getIntentos() + 1 >= INTENTOS) {
					estado = Documento.ERROR;
					motivo = "ia-sin-respuesta";
				}
			}
		}
		marcar(d.getId(), estado, motivo);
		return e.clase() == FallaIA.Clase.DEFINITIVA;
	}

	private void pausar(int segundos, String motivo) {
		pausa = new Pausa(reloj.instant().plusSeconds(segundos), motivo);
	}

	// Tras cada falla se espera más: de 5 segundos a 5 minutos
	static int espera(int fallas) {
		return fallas == 0 ? 0 : Math.min(300, 5 << Math.min(fallas - 1, 6));
	}

	private void marcar(long id, String estado, String motivo) {
		bd.sql("UPDATE documento SET estado = ?, motivo = ? WHERE id = ?").param(estado).param(motivo).param(id).update();
	}

	private void esperar(String motivo) {
		bd.sql("UPDATE documento SET motivo = ? WHERE estado = 'en_espera' AND motivo IS DISTINCT FROM ?").param(motivo).param(motivo).update();
	}
}
