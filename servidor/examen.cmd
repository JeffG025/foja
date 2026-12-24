@echo off
rem Uso: examen leer [imagen|enderezada|pdf]   o   examen repetir [variante]
pushd "%~dp0"
call "%~dp0mvnw.cmd" -B -q compile exec:java "-Dexec.mainClass=com.foja.examen.Examen" "-Dexec.args=%*"
popd
