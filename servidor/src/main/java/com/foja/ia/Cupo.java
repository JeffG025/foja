package com.foja.ia;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.foja.config.Opciones;

// Cuenta las peticiones para no pasar del cupo gratis
@Component
public class Cupo {

	private static final ZoneId PACIFICO = ZoneId.of("America/Los_Angeles");

	private final JdbcClient bd;
	private final Opciones.Ia opciones;
	private final Clock reloj;
	private final Deque<Instant> recientes = new ArrayDeque<>();

	Cupo(JdbcClient bd, Opciones opciones, Clock reloj) {
		this.bd = bd;
		this.opciones = opciones.ia();
		this.reloj = reloj;
	}

	public synchronized boolean cabeEsteMinuto() {
		Instant limite = reloj.instant().minusSeconds(60);
		while (!recientes.isEmpty() && recientes.peek().isBefore(limite)) {
			recientes.poll();
		}
		return recientes.size() < opciones.porMinuto();
	}

	public boolean quedaHoy() {
		return usadas() < opciones.porDia();
	}

	public synchronized void apuntar() {
		recientes.add(reloj.instant());
		bd.sql("INSERT INTO uso_ia (dia, peticiones) VALUES (?, 1) ON CONFLICT (dia) DO UPDATE SET peticiones = uso_ia.peticiones + 1")
				.param(hoy()).update();
	}

	// Sin conexión no se gastó nada
	public synchronized void devolver() {
		recientes.pollLast();
		bd.sql("UPDATE uso_ia SET peticiones = peticiones - 1 WHERE dia = ? AND peticiones > 0").param(hoy()).update();
	}

	// Google dijo que se acabó: vale más que nuestra cuenta
	public void agotar() {
		bd.sql("INSERT INTO uso_ia (dia, peticiones) VALUES (?, ?) ON CONFLICT (dia) DO UPDATE SET peticiones = greatest(uso_ia.peticiones, excluded.peticiones)")
				.param(hoy()).param(opciones.porDia()).update();
	}

	public int usadas() {
		return bd.sql("SELECT peticiones FROM uso_ia WHERE dia = ?").param(hoy()).query(Integer.class).optional().orElse(0);
	}

	public int porDia() {
		return opciones.porDia();
	}

	private LocalDate hoy() {
		return LocalDate.ofInstant(reloj.instant(), PACIFICO);
	}
}
