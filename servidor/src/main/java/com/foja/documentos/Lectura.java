package com.foja.documentos;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Lo que respondió el lector, tal cual, para poder revisarlo después
@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
class Lectura {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private Long documentoId;
	private String origen;
	private String modelo;
	private String instrucciones;
	private String respuesta;
	private int tokensEntrada;
	private int tokensSalida;
	private int milisegundos;
	private Instant creado;
}
