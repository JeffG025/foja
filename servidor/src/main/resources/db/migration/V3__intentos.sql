-- Cuántas veces seguidas Gemini no pudo leerlo
ALTER TABLE documento ADD COLUMN intentos INT NOT NULL DEFAULT 0;
