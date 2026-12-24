package com.foja.error;

import org.springframework.http.HttpStatus;

// Error con un código que la pantalla traduce a español o inglés
public class Falla extends RuntimeException {

	private final String codigo;
	private final HttpStatus estado;

	public Falla(String codigo, HttpStatus estado) {
		super(codigo);
		this.codigo = codigo;
		this.estado = estado;
	}

	public Falla(String codigo) {
		this(codigo, HttpStatus.BAD_REQUEST);
	}

	public String codigo() {
		return codigo;
	}

	public HttpStatus estado() {
		return estado;
	}
}
