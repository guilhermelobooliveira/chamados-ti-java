#!/bin/sh
set -eu
cd "$(dirname "$0")"
command -v javac >/dev/null 2>&1 || { echo "Erro: JDK 17+ não encontrado (javac ausente)." >&2; exit 1; }
rm -rf build/classes
mkdir -p build/classes
find src/main/java -type f -name '*.java' -print > build/main-sources.txt
javac --release 17 -encoding UTF-8 -d build/classes @build/main-sources.txt
jar --create --file build/chamados-ti.jar --main-class br.com.guilherme.chamados.ChamadosApp -C build/classes .
echo "Build concluído: build/chamados-ti.jar"
