#!/usr/bin/env bash
# Roda os testes das regras do Firestore no emulador (Windows + Git Bash).
# Ajuste JAVA_HOME se o seu JDK estiver em outro lugar (precisa ser JDK 11+; o JBR do Android Studio serve).
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
export PATH="$JAVA_HOME/bin:$PATH"

# Pasta temporária SEM acento: o Java falha com o %TEMP% de usuários com acento no nome.
mkdir -p /c/gtmp/fbcache
export TMP='C:\gtmp' TEMP='C:\gtmp'
export JAVA_TOOL_OPTIONS='-Djdk.net.unixdomain.tmpdir=C:\gtmp -Djava.io.tmpdir=C:\gtmp'
export XDG_CACHE_HOME='C:\gtmp\fbcache'

[ -d node_modules ] || npm install
npm test
