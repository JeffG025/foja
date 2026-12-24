package com.foja.ia;

public class FallaIA extends RuntimeException {

	public enum Clase {
		// Gemini está saturado o tardó demasiado: se intenta otra vez
		OCUPADA,
		// Esperar un minuto
		CUPO_DEL_MINUTO,
		// Esperar al día siguiente
		CUPO_DEL_DIA,
		// No salió nada de la computadora
		SIN_CONEXION,
		// Nada se puede leer hasta cambiar la clave
		CLAVE_INVALIDA,
		// Repetir no sirve con este documento
		DEFINITIVA
	}

	private final Clase clase;

	public FallaIA(Clase clase, String codigo) {
		super(codigo);
		this.clase = clase;
	}

	public Clase clase() {
		return clase;
	}
}
