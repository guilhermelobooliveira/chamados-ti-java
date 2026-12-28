#!/bin/sh
set -eu
cd "$(dirname "$0")"
sh ./build.sh >/dev/null
exec java -cp build/classes br.com.guilherme.chamados.ChamadosApp "$@"
