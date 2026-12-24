export type EstadoLectura = 'en_espera' | 'leyendo' | 'leido' | 'error';
export type Revision = 'por_revisar' | 'aprobada' | 'rechazada' | 'apartada';
export type Gravedad = 'error' | 'duda' | 'nota';

// El dinero viaja como texto: un número de JavaScript perdería centavos
export type Dinero = string | null;

export interface Fila {
  id: number; nombre: string; tipo: string; paginas: number; estado: EstadoLectura; motivo: string | null; creado: string;
  clase: string | null; proveedor: string | null; folio: string | null; fecha: string | null; moneda: string | null; total: Dinero;
  categoria: string | null; revision: Revision | null; errores: number; dudas: number;
}
export interface Parte { nombre: string | null; idFiscal: string | null }
export interface Concepto { descripcion: string | null; cantidad: Dinero; unidad: string | null; precio: Dinero; importe: Dinero; descuento: Dinero }
export interface Impuesto { nombre: string | null; tasa: Dinero; importe: Dinero; retenido: boolean }
export interface Datos {
  tipo: string; proveedor: Parte; receptor: Parte; folio: string | null; uuid: string | null; fecha: string | null; fechaImpresa: string | null;
  moneda: string | null; tipoCambio: Dinero; subtotal: Dinero; descuento: Dinero; otrosCargos: Dinero; total: Dinero;
  conceptos: Concepto[]; impuestos: Impuesto[];
}
export interface Aviso { codigo: string; campo: string; gravedad: Gravedad; datos: Record<string, string> }
export interface Entrada { campo: string; antes: string | null; despues: string | null; nota: string | null; creado: string }
// La página cuenta desde 0; lo demás es una fracción de su ancho y alto
export interface Palabra { pagina: number; x: number; y: number; ancho: number; alto: number; texto: string }
export interface Lectura { origen: 'cfdi' | 'gemini' | 'simulador'; modelo: string | null; instrucciones: string | null; tokensEntrada: number; tokensSalida: number; milisegundos: number }
export interface Detalle {
  id: number; nombre: string; tipo: string; paginas: number; estado: EstadoLectura; motivo: string | null; creado: string; datos: Datos | null;
  categoria: string | null; revision: Revision | null; avisos: Aviso[]; historial: Entrada[]; lugares: Record<string, Palabra[]>; lectura: Lectura | null;
}
export interface Recibido { nombre: string; id: number | null; repetido: boolean; codigo: string | null }

export interface Ajustes {
  negocio: Parte; categorias: string[];
  ia: { origen: 'gemini' | 'simulador'; modelo: string; permiso: boolean; usadas: number; porDia: number };
}

export interface Grupo { nombre: string | null; total: string; facturas: number }
export interface PorMoneda { moneda: string; total: string; facturas: number; meses: Grupo[]; categorias: Grupo[]; proveedores: Grupo[] }
export interface Gastos { monedas: PorMoneda[]; porRevisar: number }

export interface Cuenta { bien: number; de: number }
export interface Fallo { campo: string; grupo: string; esperado: string | null; leido: string | null; avisado: boolean }
export interface HojaExamen { archivo: string; grupo: string; error: string | null; datos: number; aciertos: number; fallos: Fallo[]; avisosFalsos: string[]; conAviso: boolean }
export interface Corrida {
  variante: string; modelo: string; instrucciones: string; fecha: string; documentos: HojaExamen[];
  resumen: {
    datos: Cuenta; perfectos: Cuenta; sinLeer: number; erroresSinAviso: number; documentosMalosSinAviso: number; avisosFalsos: number;
    totalesMalDetectados: Cuenta; trampasResistidas: Cuenta; porCampo: Record<string, Cuenta>; porGrupo: Record<string, Cuenta>;
    tokensPorDocumento: number; milisegundosPorDocumento: number; dolaresPorMil: string;
  };
}
export interface Precision { corridas: Corrida[]; cambios: { archivo: string; fallosAntes: number; fallosAhora: number }[] }
