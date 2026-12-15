#!/usr/bin/env bash
# Platform-parameterized runtime smoke. The existing Paper script remains the control path.
# Non-Paper fixtures are supplied by operators; this script never downloads a server binary.
set -Eeuo pipefail

usage() {
  cat <<'EOF'
Paper control path (unchanged):
  SERVER_PLATFORM=paper EULA_ACCEPTED=yes PAPER_SERVER_JAR=/path/paper.jar \
    PAPERCLIP_MOJANG_JAR=/path/mojang.jar EXPERIMENTAL_PLUGIN_JAR=/path/plugin.jar \
    EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
    ./scripts/smoke-experimental-platform.sh

Operator-supplied non-Paper negative probe:
  SERVER_PLATFORM=purpur SERVER_BOOTSTRAP_KIND=direct-jar \
    SERVER_JAR=/path/server.jar SERVER_JAR_SHA256=<sha256> \
    EXPERIMENTAL_PLUGIN_JAR=/path/plugin.jar EXPERIMENTAL_PLUGIN_SHA256=<sha256> \
    EULA_ACCEPTED=yes EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 \
    EXPECT_ADAPTER=disabled ./scripts/smoke-experimental-platform.sh

SERVER_PLATFORM is paper|purpur|folia|spigot|craftbukkit. Non-Paper probes require
SERVER_BOOTSTRAP_KIND=direct-jar, which explicitly identifies the supplied executable JAR
bootstrap; Paperclip Mojang input/hash validation is performed only by the Paperclip control
path. EXPECT_ADAPTER=disabled requires the exact selector rejection marker and forbids adapter
activation. Set SMOKE_OUTPUT_DIR to retain each cell's server files, log, hashes, and metadata.
EOF
}

if [[ ${1:-} == --help || $# -gt 0 ]]; then usage; exit 0; fi
: "${SERVER_PLATFORM:?Set SERVER_PLATFORM=paper|purpur|folia|spigot|craftbukkit}"
case "$SERVER_PLATFORM" in
  paper)
    exec "$(dirname "$0")/smoke-experimental-paper.sh"
    ;;
  purpur|folia|spigot|craftbukkit) ;;
  *) echo 'SERVER_PLATFORM must be paper, purpur, folia, spigot, or craftbukkit' >&2; exit 2 ;;
esac
: "${SERVER_BOOTSTRAP_KIND:?Set SERVER_BOOTSTRAP_KIND=direct-jar for a non-Paperclip bootstrap}"
[[ $SERVER_BOOTSTRAP_KIND == direct-jar || $SERVER_BOOTSTRAP_KIND == paperclip ]] || {
  echo 'Set SERVER_BOOTSTRAP_KIND=direct-jar or paperclip explicitly; unsupported bootstrap kinds are not guessed' >&2
  exit 2
}
if [[ $SERVER_BOOTSTRAP_KIND == paperclip ]]; then
  : "${PAPERCLIP_MOJANG_JAR:?Paperclip bootstrap requires PAPERCLIP_MOJANG_JAR}"
fi
: "${SERVER_JAR:?Set SERVER_JAR to the operator-supplied server JAR}"
: "${SERVER_JAR_SHA256:?Set SERVER_JAR_SHA256 to its expected SHA-256}"
: "${EXPERIMENTAL_PLUGIN_JAR:?Set EXPERIMENTAL_PLUGIN_JAR to the combined plugin JAR}"
: "${EXPERIMENTAL_PLUGIN_SHA256:?Set EXPERIMENTAL_PLUGIN_SHA256 to its expected SHA-256}"
: "${EXPECTED_MINECRAFT:?Set EXPECTED_MINECRAFT to the exact server version}"
: "${EXPECTED_JAVA:?Set EXPECTED_JAVA to the required Java feature version}"
: "${EXPECT_ADAPTER:?Set EXPECT_ADAPTER=disabled for an unqualified-family negative probe}"
[[ $EXPECT_ADAPTER == disabled ]] || {
  echo 'No non-Paper tuple is qualified; non-Paper probes must use EXPECT_ADAPTER=disabled' >&2
  exit 2
}
[[ ${EULA_ACCEPTED:-} == yes ]] || { echo 'Set EULA_ACCEPTED=yes only if you accept the Minecraft EULA.' >&2; exit 2; }
[[ -f $SERVER_JAR && -f $EXPERIMENTAL_PLUGIN_JAR ]] || { echo 'Server or plugin JAR path does not exist' >&2; exit 2; }
[[ $SERVER_JAR_SHA256 =~ ^[[:xdigit:]]{64}$ && $EXPERIMENTAL_PLUGIN_SHA256 =~ ^[[:xdigit:]]{64}$ ]] || {
  echo 'Expected SHA-256 values must contain exactly 64 hexadecimal characters' >&2; exit 2;
}

JAVA_BIN=${JAVA_BIN:-java}
SMOKE_OUTPUT_DIR=${SMOKE_OUTPUT_DIR:-"$PWD/build/smoke/${SERVER_PLATFORM}-${EXPECTED_MINECRAFT}"}
mkdir -p "$SMOKE_OUTPUT_DIR/plugins"
SMOKE_OUTPUT_DIR=$(cd "$SMOKE_OUTPUT_DIR" && pwd)
actual_server_sha=$(sha256sum "$SERVER_JAR" | awk '{print $1}')
actual_plugin_sha=$(sha256sum "$EXPERIMENTAL_PLUGIN_JAR" | awk '{print $1}')
[[ ${actual_server_sha,,} == ${SERVER_JAR_SHA256,,} ]] || { echo "Server SHA-256 mismatch: expected $SERVER_JAR_SHA256, got $actual_server_sha" >&2; exit 2; }
[[ ${actual_plugin_sha,,} == ${EXPERIMENTAL_PLUGIN_SHA256,,} ]] || { echo "Plugin SHA-256 mismatch: expected $EXPERIMENTAL_PLUGIN_SHA256, got $actual_plugin_sha" >&2; exit 2; }
cp "$SERVER_JAR" "$SMOKE_OUTPUT_DIR/server.jar"
cp "$EXPERIMENTAL_PLUGIN_JAR" "$SMOKE_OUTPUT_DIR/plugins/JadeBridge-experimental-universal.jar"
if [[ $SERVER_BOOTSTRAP_KIND == paperclip ]]; then
  [[ -f $PAPERCLIP_MOJANG_JAR ]] || { echo 'Paperclip Mojang JAR path does not exist' >&2; exit 2; }
  python3 - "$SMOKE_OUTPUT_DIR/server.jar" "$PAPERCLIP_MOJANG_JAR" "$SMOKE_OUTPUT_DIR" <<'PY'
import hashlib
import os
import shutil
import sys
import zipfile
server_path, supplied_path, output_dir = sys.argv[1:]
with zipfile.ZipFile(server_path) as server:
    lines = server.read('META-INF/download-context').decode('utf-8').splitlines()
records = [line.split('\t') for line in lines if line.strip()]
if len(records) != 1 or len(records[0]) != 3:
    raise SystemExit(f'Expected one Paperclip download-context record, found {len(records)}')
expected, _url, filename = records[0]
if os.path.basename(supplied_path) != filename:
    raise SystemExit(f'Expected Paperclip Mojang file {filename}, got {os.path.basename(supplied_path)}')
with open(supplied_path, 'rb') as source:
    actual = hashlib.sha256(source.read()).hexdigest()
if actual.lower() != expected.lower():
    raise SystemExit(f'Paperclip Mojang SHA-256 mismatch for {filename}: expected {expected}, got {actual}')
cache_dir = os.path.join(output_dir, 'cache')
os.makedirs(cache_dir, exist_ok=True)
shutil.copyfile(supplied_path, os.path.join(cache_dir, filename))
with open(os.path.join(output_dir, 'paperclip-metadata.txt'), 'w', encoding='utf-8') as metadata:
    metadata.write(f'paperclip_mojang_filename={filename}\n')
    metadata.write(f'paperclip_expected_sha256={expected}\n')
    metadata.write(f'paperclip_actual_sha256={actual}\n')
    metadata.write(f'paperclip_cache_path=cache/{filename}\n')
PY
fi
printf 'eula=true\n' > "$SMOKE_OUTPUT_DIR/eula.txt"

actual_java=$($JAVA_BIN -XshowSettings:properties -version 2>&1 | awk '/java.specification.version =/ {print $3; exit}')
[[ $actual_java == "$EXPECTED_JAVA" ]] || { echo "Expected Java $EXPECTED_JAVA, found ${actual_java:-unknown} using $JAVA_BIN" >&2; exit 2; }
{
  echo "server_platform=$SERVER_PLATFORM"
  echo "server_bootstrap_kind=$SERVER_BOOTSTRAP_KIND"
  echo "expected_minecraft=$EXPECTED_MINECRAFT"
  echo "expected_java=$EXPECTED_JAVA"
  echo "expect_adapter=$EXPECT_ADAPTER"
  echo "server_jar_sha256=$actual_server_sha"
  echo "plugin_jar_sha256=$actual_plugin_sha"
  if [[ $SERVER_BOOTSTRAP_KIND == paperclip ]]; then
    cat "$SMOKE_OUTPUT_DIR/paperclip-metadata.txt"
    echo "mojang_jar_source=$PAPERCLIP_MOJANG_JAR"
  fi
  echo "server_jar_source=$SERVER_JAR"
  echo "plugin_jar_source=$EXPERIMENTAL_PLUGIN_JAR"
  echo "java_bin=$JAVA_BIN"
  "$JAVA_BIN" -version 2>&1
} > "$SMOKE_OUTPUT_DIR/test-metadata.txt"
cat > "$SMOKE_OUTPUT_DIR/server.properties" <<'EOF'
server-port=25565
server-ip=127.0.0.1
enable-query=false
enable-rcon=false
online-mode=false
motd=JadeBridge experimental platform smoke test
level-name=world
view-distance=2
simulation-distance=2
spawn-protection=0
EOF

console_fifo="$SMOKE_OUTPUT_DIR/server-console.fifo"
rm -f "$console_fifo"
mkfifo "$console_fifo"
server_log="$SMOKE_OUTPUT_DIR/server.log"
cd "$SMOKE_OUTPUT_DIR"
"$JAVA_BIN" -Xms1G -Xmx1G -jar server.jar --nogui < "$console_fifo" > "$server_log" 2>&1 &
server_pid=$!
exec 3> "$console_fifo"
cleanup() {
  if kill -0 "$server_pid" 2>/dev/null; then
    printf 'stop\n' >&3 2>/dev/null || true
    sleep 1
    kill "$server_pid" 2>/dev/null || true
    wait "$server_pid" 2>/dev/null || true
  fi
  exec 3>&- || true
}
trap cleanup EXIT
ready=0
for _ in $(seq 1 600); do
  if grep -Fq 'Done (' "$server_log"; then ready=1; break; fi
  if ! kill -0 "$server_pid" 2>/dev/null; then
    echo "$SERVER_PLATFORM server exited before reaching Done; see server.log" >&2
    tail -n 100 "$server_log" >&2 || true
    exit 1
  fi
  sleep 1
done
if [[ $ready != 1 ]]; then echo 'Timed out waiting for server startup; see server.log' >&2; tail -n 100 "$server_log" >&2 || true; exit 1; fi

case "$SERVER_PLATFORM" in
  purpur) identity_marker='Purpur' ;;
  folia) identity_marker='Folia' ;;
  spigot) identity_marker='Spigot' ;;
  craftbukkit) identity_marker='CraftBukkit' ;;
esac
if ! grep -Eiq "$identity_marker" "$server_log"; then
  echo "Server log did not contain the expected $SERVER_PLATFORM identity marker" >&2
  tail -n 100 "$server_log" >&2 || true
  exit 1
fi
if ! grep -Eq "Starting minecraft server version ${EXPECTED_MINECRAFT//./\\.}|MC: ${EXPECTED_MINECRAFT//./\\.}" "$server_log"; then
  echo "Server log did not identify expected Minecraft $EXPECTED_MINECRAFT" >&2; tail -n 100 "$server_log" >&2; exit 1
fi
rejection_marker="No experimental JadeBridge adapter for Minecraft $EXPECTED_MINECRAFT on ${SERVER_PLATFORM^^}."
grep -Fq "$rejection_marker" "$server_log" || {
  echo "Exact fail-closed rejection marker absent: $rejection_marker" >&2; tail -n 100 "$server_log" >&2; exit 1;
}
if grep -Fq 'Experimental JadeBridge adapter active for Minecraft ' "$server_log" \
  || grep -Fq 'adapter registered;' "$server_log" \
  || grep -Fq 'target payload enabled through its isolated plugin classloader.' "$server_log"; then
  echo 'Unsupported server unexpectedly activated or registered an adapter' >&2; tail -n 100 "$server_log" >&2; exit 1
fi
printf 'stop\n' >&3
exec 3>&-
set +e
wait "$server_pid"
server_status=$?
set -e
trap - EXIT
[[ $server_status == 0 ]] || { echo "Server exited with status $server_status" >&2; tail -n 100 "$server_log" >&2; exit 1; }
grep -Fq 'Stopping server' "$server_log" || { echo 'Normal server shutdown marker absent' >&2; tail -n 100 "$server_log" >&2; exit 1; }
printf 'PASS: %s Minecraft %s, Java %s, adapter expectation %s\n' "$SERVER_PLATFORM" "$EXPECTED_MINECRAFT" "$actual_java" "$EXPECT_ADAPTER"
printf 'Logs and metadata: %s\n' "$SMOKE_OUTPUT_DIR"
cat "$SMOKE_OUTPUT_DIR/test-metadata.txt"
