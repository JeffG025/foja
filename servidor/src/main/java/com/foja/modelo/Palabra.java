package com.foja.modelo;

// Palabra del PDF y su lugar en la página, de 0 a 1
public record Palabra(int pagina, double x, double y, double ancho, double alto, String texto) {
}
