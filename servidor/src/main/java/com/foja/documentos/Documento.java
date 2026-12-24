package com.foja.documentos;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Documento {

	public static final String EN_ESPERA = "en_espera";
	public static final String LEYENDO = "leyendo";
	public static final String LEIDO = "leido";
	public static final String ERROR = "error";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private String nombre;
	private String tipo;
	private String huella;
	private int paginas;
	private String estado;
	private String motivo;
	private String palabras;
	private int intentos;
	private Instant creado;

	Documento(String nombre, String tipo, String huella, Instant creado) {
		this.nombre = nombre;
		this.tipo = tipo;
		this.huella = huella;
		this.creado = creado;
		this.estado = EN_ESPERA;
	}

	void pasar(String estado, String motivo) {
		this.estado = estado;
		this.motivo = motivo;
		this.intentos = 0;
	}
}
