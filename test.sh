#!/bin/sh
set -eu
cd "$(dirname "$0")"
command -v javac >/dev/null 2>&1 || { echo "Erro: JDK 17+ não encontrado (javac ausente)." >&2; exit 1; }
rm -rf build/test-classes
mkdir -p build/test-classes
find src/main/java src/test/java -type f -name '*.java' -print > build/test-sources.txt
javac --release 17 -encoding UTF-8 -d build/test-classes @build/test-sources.txt
java -ea -cp build/test-classes br.com.guilherme.chamados.ChamadosAppTest
