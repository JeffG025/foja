package com.foja.ia;

import java.util.List;

import com.foja.modelo.DatosFactura;

public interface LectorIA {

	record Lectura(String respuesta, DatosFactura datos, String modelo, int tokensEntrada, int tokensSalida, int milisegundos) {
	}

	// Una parte de lo que se manda: imagen de una página o, en un experimento, el PDF
	record Parte(String mime, byte[] contenido) {
	}

	String origen();

	// La huella identifica el archivo original; el simulador la usa para reconocer los ejemplos
	Lectura leer(String huella, List<Parte> partes);
}
