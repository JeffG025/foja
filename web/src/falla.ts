export class Falla extends Error {
  codigo: string;
  constructor(codigo: string) { super(codigo); this.codigo = codigo; }
}
