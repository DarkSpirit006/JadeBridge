#!/usr/bin/env bash
# B3 pass-2b operator harness: hash-gated, interactive server run for the single
# spigot-26.4 client-slice cell. Standalone companion to scripts/smoke-experimental-
# platform.sh (which stays the CI assertion path); this script does not modify it.
#
# Flow: verify both pinned SHA-256 values -> boot -> require the three activation
# markers and a clean startup -> HOLD for the operator's client session -> stop
# cleanly -> re-verify both hashes are unchanged -> collect the evidence bundle.
#
# Interactive by design: requires a TTY, waits for Enter before stopping the server.
# Fails closed on any hash mismatch, Java mismatch, or missing marker.
set -Eeuo pipefail

usage() {
  cat <<'EOF'
Usage (from an interactive terminal, repo root):

  EULA_ACCEPTED=yes \
  SERVER_JAR=/path/to/spigot-26.4.jar \
  EXPERIMENTAL_PLUGIN_JAR=/path/to/JadeBridge-experimental-bukkit-b1-skeleton.jar \
  ./scripts/operator-slice.sh

Required env:
  EULA_ACCEPTED=yes              you accept the Minecraft EULA
  SERVER_JAR                     pinned spigot-26.4.jar path
  EXPERIMENTAL_PLUGIN_JAR        pinned skeleton JAR path

Optional env:
  JAVA_BIN                       java launcher (default: java; must be JDK 25)
  OPERATOR_ARTIFACTS             artifact root (default: $HOME/jadebridge-operator-slice)

The script verifies both JARs against the pass-2a pins before boot and again after
stop. Client-session steps: docs/B3_OPERATOR_CLIENT_SLICE.md (Phase 3).
EOF
}

case ${1:-} in
  --help|-h) usage; exit 0 ;;
  '') ;;
  *) usage >&2; exit 2 ;;
esac

: "${EULA_ACCEPTED:?Set EULA_ACCEPTED=yes only if you accept the Minecraft EULA.}"
[[ $EULA_ACCEPTED == yes ]] || { echo 'Set EULA_ACCEPTED=yes only if you accept the Minecraft EULA.' >&2; exit 2; }
: "${SERVER_JAR:?Set SERVER_JAR to the pinned spigot-26.4.jar}"
: "${EXPERIMENTAL_PLUGIN_JAR:?Set EXPERIMENTAL_PLUGIN_JAR to the pinned skeleton JAR}"
[[ -t 0 ]] || { echo 'This harness is interactive (it holds the server for your client session); run it in a TTY.' >&2; exit 2; }

EXPECTED_MINECRAFT=26.4
EXPECTED_JAVA=25
EXPECTED_SERVER_SHA256=779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028
EXPECTED_PLUGIN_SHA256=6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe
JAVA_BIN=${JAVA_BIN:-java}
OPERATOR_ARTIFACTS=${OPERATOR_ARTIFACTS:-"$HOME/jadebridge-operator-slice"}

[[ -f $SERVER_JAR && -f $EXPERIMENTAL_PLUGIN_JAR ]] || { echo 'Server or plugin JAR path does not exist' >&2; exit 2; }

actual_java=$("$JAVA_BIN" -XshowSettings:properties -version 2>&1 | awk '/java.specification.version =/ {print $3; exit}')
[[ $actual_java == "$EXPECTED_JAVA" ]] || { echo "Expected Java $EXPECTED_JAVA, found ${actual_java:-unknown} using $JAVA_BIN" >&2; exit 2; }

server_before=$(sha256sum "$SERVER_JAR" | awk '{print $1}')
plugin_before=$(sha256sum "$EXPERIMENTAL_PLUGIN_JAR" | awk '{print $1}')
[[ ${server_before,,} == "$EXPECTED_SERVER_SHA256" ]] || { echo "Server JAR SHA-256 mismatch: expected $EXPECTED_SERVER_SHA256, got $server_before" >&2; exit 2; }
[[ ${plugin_before,,} == "$EXPECTED_PLUGIN_SHA256" ]] || { echo "Skeleton JAR SHA-256 mismatch: expected $EXPECTED_PLUGIN_SHA256, got $plugin_before" >&2; exit 2; }
echo "PASS hash-before: spigot-26.4.jar = $server_before"
echo "PASS hash-before: skeleton        = $plugin_before"

run_dir="$OPERATOR_ARTIFACTS/$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$run_dir/plugins"
run_dir=$(cd "$run_dir" && pwd)
cp "$SERVER_JAR" "$run_dir/server.jar"
cp "$EXPERIMENTAL_PLUGIN_JAR" "$run_dir/plugins/JadeBridge-experimental-bukkit.jar"
printf 'eula=true\n' > "$run_dir/eula.txt"
cat > "$run_dir/server.properties" <<'EOF'
server-port=25565
server-ip=127.0.0.1
enable-query=false
enable-rcon=false
online-mode=false
motd=JadeBridge B3 pass-2b operator slice (spigot-26.4)
level-name=world
view-distance=2
simulation-distance=2
spawn-protection=0
EOF

console_fifo="$run_dir/server-console.fifo"
rm -f "$console_fifo"
mkfifo "$console_fifo"
server_log="$run_dir/server.log"
cd "$run_dir"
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
fail() { echo "FAIL: $1" >&2; tail -n 100 "$server_log" >&2 || true; exit 1; }

ready=0
for _ in $(seq 1 600); do
  if grep -Fq 'Done (' "$server_log"; then ready=1; break; fi
  if ! kill -0 "$server_pid" 2>/dev/null; then
    fail 'server exited before reaching Done'
  fi
  sleep 1
done
[[ $ready == 1 ]] || fail 'timed out waiting for server startup'

grep -Fq "Experimental JadeBridge adapter active for Minecraft $EXPECTED_MINECRAFT on SPIGOT" "$server_log" \
  || fail 'adapter activation marker absent'
grep -Fq "Spigot $EXPECTED_MINECRAFT Jade adapter registered: lifecycle evidence only; no Jade-client verification" "$server_log" \
  || fail 'adapter-registered evidence line absent'
grep -Fq 'Jade channels registered: jade:client_handshake, jade:request_block, jade:request_entity, jade:server_handshake, jade:receive_data' "$server_log" \
  || fail 'channel-registration evidence line absent'
if grep -Fq "Unknown or custom server identity '" "$server_log"; then
  fail 'unexpected fail-closed preflight verdict on the registered coordinate'
fi
if grep -Eq '/(SEVERE|ERROR)\]' "$server_log"; then
  fail 'SEVERE/ERROR lines present during startup'
fi

{
  echo "run_dir=$run_dir"
  echo "cell=spigot-26.4 (ACTIVE, lifecycle-only)"
  echo "started_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "java_feature=$actual_java"
  echo "server_sha256_before=$server_before"
  echo "plugin_sha256_before=$plugin_before"
} > "$run_dir/run-metadata.txt"

cat > "$run_dir/report-stub.md" <<EOF
# B3 pass-2b evidence report — spigot-26.4 (fill each row; keep NOT_RUN until observed)

- Run directory: \`$run_dir\`
- Server log: \`$run_dir/server.log\`
- Run metadata (hashes before/after): \`$run_dir/run-metadata.txt\`
- Client log (copy the profile's logs/latest.log here): \`$run_dir/client.log\`
- Screenshots (create the dir): \`$run_dir/screenshots/\`
- Filled report: edit this file in place.

| Row | Verdict (fill) | Evidence |
|---|---|---|
| Build/tests | NOT_RUN | CI run 50073978364, commit c682065, hashes unchanged (agent-verified) |
| Startup/adapter activation | NOT_RUN | server.log line: \`Experimental JadeBridge adapter active for Minecraft 26.4 on SPIGOT\` (+ the two lines below it) |
| Shutdown | NOT_RUN | server.log: \`Stopping server\` + script exit 0 |
| Jade handshake | NOT_RUN | client.log + screenshots/ — expected on this build: unanswered handshake (lifecycle-only), see JADE_CLIENT_VALIDATION.md §Bukkit-kind |
| Block request | NOT_RUN | screenshots/ — Quarry Chest hover; request/provider key if observed |
| Entity request | NOT_RUN | screenshots/ — baby cow + Speed hover; request/provider key if observed |
| Visible tooltip | NOT_RUN | screenshots/ — exact displayed data |

Expected negative-control outcomes (record after each): no new server SEVERE/ERROR lines,
no Jade-triggered chunk load, clean disconnect/rejoin with channels still registered.
EOF

echo
echo '================================================================'
echo "SERVER READY — spigot-26.4 ACTIVE (lifecycle-only), $EXPECTED_MINECRAFT / Java $actual_java"
echo "  listen: 127.0.0.1:25565   log: $server_log"
echo '  Join with the Fabric 0.20.1 / MC 26.4 client (Jade 26.4.2 pinned).'
echo '  Session steps: docs/B3_OPERATOR_CLIENT_SLICE.md Phase 3.'
echo '  When finished, return here and press Enter to stop the server.'
echo '================================================================'
read -r -p 'Press Enter to stop the server... ' _

printf 'stop\n' >&3
exec 3>&-
set +e
wait "$server_pid"
server_status=$?
set -e
trap - EXIT
[[ $server_status == 0 ]] || fail "server exited with status $server_status"
grep -Fq 'Stopping server' "$server_log" || fail 'normal server shutdown marker absent'

server_after=$(sha256sum "$SERVER_JAR" | awk '{print $1}')
plugin_after=$(sha256sum "$EXPERIMENTAL_PLUGIN_JAR" | awk '{print $1}')
[[ ${server_after,,} == "$EXPECTED_SERVER_SHA256" ]] || fail "server JAR changed during the run: $server_after"
[[ ${plugin_after,,} == "$EXPECTED_PLUGIN_SHA256" ]] || fail "skeleton JAR changed during the run: $plugin_after"
echo "PASS hash-after: spigot-26.4.jar unchanged = $server_after"
echo "PASS hash-after: skeleton unchanged        = $plugin_after"

{
  echo "stopped_utc=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "server_exit_status=$server_status"
  echo "server_sha256_after=$server_after"
  echo "plugin_sha256_after=$plugin_after"
  echo "hashes_unchanged=yes"
  echo "activation_markers=present"
} >> "$run_dir/run-metadata.txt"

echo
echo "PASS: operator slice run complete (activation markers present, hashes unchanged)."
echo "Evidence bundle: $run_dir"
echo "  server.log | run-metadata.txt | report-stub.md"
echo "Next: copy client.log + screenshots/ into that directory and fill report-stub.md."
