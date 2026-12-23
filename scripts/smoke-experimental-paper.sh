#!/usr/bin/env bash
# Run the universal plugin on a locally supplied, real Paper server JAR.
# Does not download server binaries; see the usage block below for inputs.
set -Eeuo pipefail

usage() {
  cat <<'EOF'
Usage:
  EULA_ACCEPTED=yes PAPER_SERVER_JAR=/path/to/paper.jar \
  PAPERCLIP_MOJANG_JAR=/path/to/mojang_26.4.jar \
  EXPERIMENTAL_PLUGIN_JAR=/path/to/JadeBridge-universal.jar \
  EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
  ./scripts/smoke-experimental-paper.sh

EXPECT_ADAPTER is either 'active' (26.1.2/26.2/26.3/26.4/26.4.1 Paper / Java 25+,
or 1.21/1.21.1/1.21.3-1.21.11 Paper / Java 21+) or 'unsupported' (the plugin must log a fail-closed diagnostic
and never load an adapter). Set SMOKE_OUTPUT_DIR to preserve server files/logs.
EXPECT_PLATFORM optionally names the server family marker in the adapter-active assertion
(PAPER, PURPUR, or FOLIA); it defaults to PAPER, which is byte-identical for Paper cells.
EOF
}

if [[ ${1:-} == --help || $# -gt 0 ]]; then usage; exit 0; fi
: "${PAPER_SERVER_JAR:?Set PAPER_SERVER_JAR to a locally obtained real Paper server JAR}"
: "${PAPERCLIP_MOJANG_JAR:?Set PAPERCLIP_MOJANG_JAR to the matching Paperclip Mojang server JAR}"
: "${EXPERIMENTAL_PLUGIN_JAR:?Set EXPERIMENTAL_PLUGIN_JAR to the combined plugin JAR}"
: "${EXPECTED_MINECRAFT:?Set EXPECTED_MINECRAFT, e.g. 26.4 or 1.21.1}"
: "${EXPECTED_JAVA:?Set EXPECTED_JAVA, e.g. 25 or 21}"
: "${EXPECT_ADAPTER:?Set EXPECT_ADAPTER=active or unsupported}"
[[ ${EULA_ACCEPTED:-} == yes ]] || { echo 'Refusing to accept the Minecraft EULA implicitly; set EULA_ACCEPTED=yes only if you accept it.' >&2; exit 2; }
[[ $EXPECT_ADAPTER == active || $EXPECT_ADAPTER == unsupported ]] || { echo 'EXPECT_ADAPTER must be active or unsupported' >&2; exit 2; }
# Optional server-family marker for the adapter-active assertion. Paper is the default
# and keeps every existing Paper cell's assertion byte-identical; derivative cells pass
# PURPUR or Folia's marker (PAPER/PURPUR/FOLIA) to match selection.platform().
EXPECT_PLATFORM=${EXPECT_PLATFORM:-PAPER}
[[ $EXPECT_PLATFORM == PAPER || $EXPECT_PLATFORM == PURPUR || $EXPECT_PLATFORM == FOLIA ]] || {
  echo 'EXPECT_PLATFORM must be PAPER, PURPUR, or FOLIA' >&2; exit 2
}
[[ -f $PAPER_SERVER_JAR && -f $PAPERCLIP_MOJANG_JAR && -f $EXPERIMENTAL_PLUGIN_JAR ]] || {
  echo 'Paper server, Paperclip Mojang, or plugin JAR path does not exist' >&2; exit 2;
}

JAVA_BIN=${JAVA_BIN:-java}
SMOKE_OUTPUT_DIR=${SMOKE_OUTPUT_DIR:-"$PWD/build/smoke/paper-${EXPECTED_MINECRAFT}"}
mkdir -p "$SMOKE_OUTPUT_DIR/plugins"
SMOKE_OUTPUT_DIR=$(cd "$SMOKE_OUTPUT_DIR" && pwd)
cp "$PAPER_SERVER_JAR" "$SMOKE_OUTPUT_DIR/server.jar"
cp "$EXPERIMENTAL_PLUGIN_JAR" "$SMOKE_OUTPUT_DIR/plugins/JadeBridge-universal.jar"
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
with open(supplied_path, 'rb') as mojang_file:
    actual = hashlib.sha256(mojang_file.read()).hexdigest()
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
mkdir -p "$SMOKE_OUTPUT_DIR/plugins/JadeBridge"
cat > "$SMOKE_OUTPUT_DIR/plugins/JadeBridge/config.yml" <<'EOF'
enabled: true
debug: true
bstats:
  enabled: false
rate-limit:
  block-requests: 20
  entity-requests: 20
max-position-deviation: 21
config-overrides: {}
EOF
# Payload-era cells (26.1.2/26.2/26.3) run the embedded JadeBridgeRuntime
# plugin, which reads its own config folder; without debug:true there the
# HandshakeHandler session line never reaches the log and the post-session
# marker check can never pass.
mkdir -p "$SMOKE_OUTPUT_DIR/plugins/JadeBridgeRuntime"
cat > "$SMOKE_OUTPUT_DIR/plugins/JadeBridgeRuntime/config.yml" <<'EOF'
enabled: true
debug: true
bstats:
  enabled: false
rate-limit:
  block-requests: 20
  entity-requests: 20
max-position-deviation: 21
config-overrides: {}
EOF
python3 - "$SMOKE_OUTPUT_DIR/plugins/JadeBridge-universal.jar" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as jar:
    descriptor = jar.read('plugin.yml').decode('utf-8')
    if 'main: com.darkspirit69.jadebridge.universal.JadeBridgeUniversalPlugin' not in descriptor:
        print('::error title=Smoke failure::Universal JAR plugin.yml does not point at the JavaPlugin bootstrap')
        raise SystemExit('Universal JAR plugin.yml does not point at the JavaPlugin bootstrap')
    if 'paper-plugin.yml' in jar.namelist():
        print('::error title=Smoke failure::Universal JAR must use plugin.yml only')
        raise SystemExit('Universal JAR must use plugin.yml only')
    entry = jar.read('com/darkspirit69/jadebridge/universal/JadeBridgeUniversalPlugin.class')
    major = int.from_bytes(entry[6:8], 'big')
    if major != 65:
        print(f'::error title=Smoke failure::JavaPlugin entry point must be Java 21 classfile 65, found {major}')
        raise SystemExit(f'JavaPlugin entry point must be Java 21 classfile 65, found {major}')
PY
printf 'eula=true\n' > "$SMOKE_OUTPUT_DIR/eula.txt"
cat > "$SMOKE_OUTPUT_DIR/server.properties" <<'EOF'
server-port=25565
server-ip=127.0.0.1
enable-query=false
enable-rcon=false
online-mode=false
motd=JadeBridge universal runtime smoke test
level-name=world
level-type=minecraft\:normal
view-distance=2
simulation-distance=2
spawn-protection=0
white-list=false
EOF
if [[ "${WIRE_VALIDATION:-0}" == 1 ]]; then
  # Wire-validation cell only: expose RCON so the protocol bot can place the
  # run-book fixtures, and disable transport compression so the login state
  # machine stays deterministic for the protocol client (compression is not
  # part of the Jade wire contract being validated). Default smoke runs keep
  # enable-rcon=false above.
  cat >> "$SMOKE_OUTPUT_DIR/server.properties" <<EOF
enable-rcon=true
rcon.port=25575
rcon.password=${WIRE_RCON_PASSWORD:-wirebot}
network-compression-threshold=-1
EOF
fi

actual_java=$($JAVA_BIN -XshowSettings:properties -version 2>&1 | awk '/java.specification.version =/ {print $3; exit}')
[[ $actual_java == "$EXPECTED_JAVA" ]] || { echo "Expected Java $EXPECTED_JAVA, found ${actual_java:-unknown} using $JAVA_BIN" >&2; exit 2; }
{
  echo "expected_minecraft=$EXPECTED_MINECRAFT"
  echo "expected_java=$EXPECTED_JAVA"
  echo "expect_adapter=$EXPECT_ADAPTER"
  echo "server_jar_sha256=$(sha256sum "$PAPER_SERVER_JAR" | awk '{print $1}')"
  echo "plugin_jar_sha256=$(sha256sum "$EXPERIMENTAL_PLUGIN_JAR" | awk '{print $1}')"
  cat "$SMOKE_OUTPUT_DIR/paperclip-metadata.txt"
  echo "server_jar_source=$PAPER_SERVER_JAR"
  echo "mojang_jar_source=$PAPERCLIP_MOJANG_JAR"
  echo "plugin_jar_source=$EXPERIMENTAL_PLUGIN_JAR"
  echo "java_bin=$JAVA_BIN"
  "$JAVA_BIN" -version 2>&1
} > "$SMOKE_OUTPUT_DIR/test-metadata.txt"

console_fifo="$SMOKE_OUTPUT_DIR/server-console.fifo"
rm -f "$console_fifo"
mkfifo "$console_fifo"
server_log="$SMOKE_OUTPUT_DIR/server.log"
REPO_ROOT=$PWD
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

# Paper needs to generate its world and finish loading plugins before the smoke assertions.
ready=0
for _ in $(seq 1 600); do
  if grep -Fq 'Done (' "$server_log"; then ready=1; break; fi
  if ! kill -0 "$server_pid" 2>/dev/null; then
    echo '::error title=Smoke failure::Paper exited before reaching Done; see server.log' >&2
    tail -n 100 "$server_log" >&2 || true
    exit 1
  fi
  sleep 1
done
if [[ $ready != 1 ]]; then
  echo '::error title=Smoke failure::timed out waiting for Paper startup; see server.log' >&2
  tail -n 100 "$server_log" >&2 || true
  exit 1
fi

if ! grep -Eq "Starting minecraft server version ${EXPECTED_MINECRAFT//./\\.}|MC: ${EXPECTED_MINECRAFT//./\\.}" "$server_log"; then
  echo "::error title=Smoke failure::server log did not identify expected Minecraft $EXPECTED_MINECRAFT" >&2
  tail -n 100 "$server_log" >&2 || true
  exit 1
fi

if [[ $EXPECT_ADAPTER == active ]]; then
  grep -Fq "JadeBridge adapter active for Minecraft $EXPECTED_MINECRAFT on $EXPECT_PLATFORM" "$server_log" || {
    echo "::error title=Smoke failure::adapter activation marker absent (expected 'JadeBridge adapter active for Minecraft $EXPECTED_MINECRAFT on $EXPECT_PLATFORM')" >&2; tail -n 100 "$server_log" >&2; exit 1;
  }
  if [[ $EXPECTED_MINECRAFT == 26.4 || $EXPECTED_MINECRAFT == 26.4.1 ]]; then
    grep -Fq 'Paper 26.4 Jade adapter registered:' "$server_log" || {
      echo 'Paper 26.4 adapter registration marker absent (possible mapping/classloading failure)' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 26.1.2 || $EXPECTED_MINECRAFT == 26.2 || $EXPECTED_MINECRAFT == 26.3 ]]; then
    grep -Fq "Paper $EXPECTED_MINECRAFT target payload enabled through its isolated plugin classloader." "$server_log" || {
      echo "Paper $EXPECTED_MINECRAFT nested runtime payload did not enable" >&2; tail -n 120 "$server_log" >&2; exit 1;
    }
    grep -Fq "JadeBridge enabled for Minecraft $EXPECTED_MINECRAFT:" "$server_log" || {
      echo "JadeBridge target entrypoint did not complete enable on Paper $EXPECTED_MINECRAFT" >&2; tail -n 120 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21 ]]; then
    grep -Fq 'Paper 1.21 shearable lookup uses MinecraftServer.reloadableRegistries()' "$server_log" || {
      echo 'Paper 1.21 reloadable loot-table registry diagnostic absent' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
    grep -Fq 'Paper 1.21.0 Jade 15.1.5 adapter registered;' "$server_log" || {
      echo 'Paper 1.21.0 Jade 15.1.5 adapter registration marker absent (possible mapping/classloading failure)' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
    grep -Eq 'Collected [1-9][0-9]* Jade 15.1.5 shearable blocks from active loot tables\.' "$server_log" || {
      echo 'Paper 1.21.0 did not produce a non-empty live shearable-block registry list' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.1 ]]; then
    grep -Fq 'Paper 1.21.1/Jade 15.11.1 adapter active; runtime compatibility is not yet verified.' "$server_log" || {
      echo 'Paper 1.21.1 adapter registration marker absent (possible mapping/classloading failure)' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.3 ]]; then
    grep -Fq 'Paper 1.21.3 Jade 16.0.4 adapter registered;' "$server_log" || {
      echo 'Paper 1.21.3 adapter registration marker absent (possible mapping/classloading failure)' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.4 || $EXPECTED_MINECRAFT == 1.21.5 || \
      $EXPECTED_MINECRAFT == 1.21.6 || $EXPECTED_MINECRAFT == 1.21.7 || \
      $EXPECTED_MINECRAFT == 1.21.8 || $EXPECTED_MINECRAFT == 1.21.9 || \
      $EXPECTED_MINECRAFT == 1.21.10 || $EXPECTED_MINECRAFT == 1.21.11 ]]; then
    grep -Fq "Paper $EXPECTED_MINECRAFT Jade " "$server_log" && \
      grep -Fq 'adapter registered;' "$server_log" || {
        echo "Paper $EXPECTED_MINECRAFT adapter registration marker absent (possible mapping/classloading failure)" >&2
        tail -n 100 "$server_log" >&2
        exit 1
      }
  else
    echo "No active smoke expectation implemented for Minecraft $EXPECTED_MINECRAFT" >&2
    exit 2
  fi
else
  if ! grep -Eq 'No JadeBridge adapter for Minecraft |The Minecraft .* Paper adapter' "$server_log"; then
    echo 'Expected unsupported-combination diagnostic absent' >&2; tail -n 100 "$server_log" >&2; exit 1;
  fi
  if grep -Fq 'JadeBridge adapter active for Minecraft ' "$server_log" || grep -Fq 'Paper 26.4 Jade adapter registered:' "$server_log" || grep -Fq 'target payload enabled through its isolated plugin classloader.' "$server_log" || grep -Fq 'Paper 1.21.1 legacy adapter stopped.' "$server_log" || grep -Fq 'Paper 1.21.3 Jade 16.0.4 adapter registered;' "$server_log" || grep -Fq 'Paper 1.21.1/Jade 15.11.1 adapter active;' "$server_log" || grep -Fq 'Could not load the selected JadeBridge adapter' "$server_log"; then
    echo 'Unsupported server unexpectedly reached adapter registration/loading' >&2; tail -n 100 "$server_log" >&2; exit 1
  fi
fi

# C9 console-command gate: on every supported cell the admin command tree must
# answer — `jadebridge version` returns the running plugin version and
# `jadebridge status` returns the text form — fail-closed.
if [[ $EXPECT_ADAPTER == active ]]; then
  version_expected=$(python3 - "$EXPERIMENTAL_PLUGIN_JAR" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as archive:
    text = archive.read("plugin.yml").decode("utf-8")
for line in text.splitlines():
    if line.startswith("version:"):
        # plugin.yml keeps YAML quotes after expand(): version: 'pr.7'
        print(line.split(":", 1)[1].strip().strip("'\""))
        break
PY
)
  # The emitted command text carries the unquoted meta version (Bukkit strips
  # YAML quotes), so drop any quotes here too before grepping for it.
  version_expected=${version_expected//\'/}
  version_expected=${version_expected//\"/}
  [[ -n "$version_expected" ]] || {
    echo "Could not read the plugin version from $EXPERIMENTAL_PLUGIN_JAR" >&2
    exit 1
  }
  echo "=== console command gate (jadebridge version / status) ==="
  gate_offset=$(wc -c < "$server_log")
  list_seen=0
  version_seen=0
  status_seen=0
  # Console stdin is serviced with high latency on these builds (outputs have
  # been observed arriving a minute or more after the write): resend each
  # pending command every few seconds inside a long window.
  for _ in $(seq 1 180); do
    [[ $list_seen == 1 ]] || printf 'list\n' >&3
    [[ $version_seen == 1 ]] || printf 'jadebridge version\n' >&3
    [[ $status_seen == 1 ]] || printf 'jadebridge status\n' >&3
    sleep 1
    tail -c +"$((gate_offset + 1))" "$server_log" > "$SMOKE_OUTPUT_DIR/command-gate.log" || true
    if [[ $list_seen == 0 ]] && grep -Fq "There are" "$SMOKE_OUTPUT_DIR/command-gate.log"; then
      list_seen=1
    fi
    if [[ $version_seen == 0 ]] && grep -Fq "JadeBridge $version_expected (Minecraft $EXPECTED_MINECRAFT" "$SMOKE_OUTPUT_DIR/command-gate.log"; then
      version_seen=1
    fi
    if [[ $status_seen == 0 ]] && grep -Fq "JadeBridge $version_expected — Minecraft $EXPECTED_MINECRAFT" "$SMOKE_OUTPUT_DIR/command-gate.log"; then
      status_seen=1
    fi
    [[ $version_seen == 1 && $status_seen == 1 ]] && break
  done
  gate_fail() {
    local msg="$1"
    local gate_tail
    gate_tail=$(tail -c 4000 "$SMOKE_OUTPUT_DIR/command-gate.log" 2>/dev/null | tr '\n' '\v' | sed 's/%/%25/g' || true)
    echo "::error title=Smoke failure::${msg}"
    if [[ -n "$gate_tail" ]]; then
      echo "::error title=command-gate::${gate_tail}"
    fi
    exit 1
  }
  [[ $list_seen == 1 ]] || gate_fail "console dispatch probe 'list' produced no output — FIFO console input is not reaching the command dispatcher"
  [[ $version_seen == 1 ]] || gate_fail "jadebridge version did not return the running version $version_expected (expected a line containing: JadeBridge $version_expected (Minecraft $EXPECTED_MINECRAFT)"
  [[ $status_seen == 1 ]] || gate_fail "jadebridge status did not return the text form with Minecraft $EXPECTED_MINECRAFT (expected a line containing: JadeBridge $version_expected — Minecraft $EXPECTED_MINECRAFT)"
  echo "command gate passed: version=$version_expected, status text form observed"
fi

if [[ "${WIRE_VALIDATION:-0}" == 1 ]]; then
  wire_cell="${WIRE_CELL:-paper-26.4}"
  echo "=== wire bot phase ($wire_cell automated protocol validation) ==="
  command -v node >/dev/null || { echo 'node is required for wire validation' >&2; exit 2; }
  [[ -d "$REPO_ROOT/tools/wire-bot/node_modules" ]] || { echo 'tools/wire-bot/node_modules missing; run npm ci first' >&2; exit 2; }
  if [[ "$wire_cell" == "paper-26.4" ]]; then
    # The 26.4 cell speaks the pinned overlay data; native minecraft-data covers
    # the 1.21.1 cell, so the overlay presence check applies to 26.4 only.
    [[ -f "$REPO_ROOT/tools/wire-bot/node_modules/minecraft-data/minecraft-data/data/pc/26.4/protocol.json" ]] || {
      echo 'pinned 26.4 minecraft-data overlay missing' >&2; exit 2;
    }
  fi
  wire_status=0
  (cd "$REPO_ROOT/tools/wire-bot" && SMOKE_OUTPUT_DIR="$SMOKE_OUTPUT_DIR" WIRE_CELL="$wire_cell" node bot.js) 2>&1 \
    | tee "$SMOKE_OUTPUT_DIR/wire-bot-output.txt" || wire_status=$?
  if [[ $wire_status -ne 0 ]]; then
    # Job logs are not retrievable from every environment; surface the failure
    # through the annotation channel so CI results stay diagnosable.
    echo "::error title=Wire bot failed (exit $wire_status)::$(tr '\n' '\v' < "$SMOKE_OUTPUT_DIR/wire-bot-output.txt" | tail -c 6000 | sed 's/%/%25/g' | tr '\v' ' ')"
    echo 'Wire bot failed; see wire-results.json and server.log' >&2
    tail -n 150 "$server_log" >&2 || true
    exit 1
  fi
  [[ -f "$SMOKE_OUTPUT_DIR/wire-results.json" ]] || { echo 'wire-results.json missing after bot run' >&2; exit 1; }
  # Post-session marker: which line this era's adapter logs once the bot's
  # session is up. status-only cells never open a session (status pin is the
  # whole evidence), so no handshake marker is expected there.
  if [[ "${WIRE_STATUS_ONLY:-0}" == "1" ]]; then
    echo 'status-pinning cell: no session handshake marker expected (status pin is the evidence)'
  else
    case "${WIRE_ERA:-}" in
      legacy-ping-*)
        # Paper1210LegacyAdapter / Paper1216PingAdapter log the ping push.
        wire_markers=('server_ping_v1 to WireBot')
        ;;
      protocol9-26x)
        # src/main HandshakeHandler logs the protocol-9 handshake.
        wire_markers=('Jade handshake with WireBot (protocol 9)')
        ;;
      *)
        # protocol7/8/9-jade20/9-jade21 adapters log the announcement-channel
        # handshake (Paper1216Adapter); accept the src/main line as well in
        # case this build routes through HandshakeHandler.
        wire_markers=('server_handshake to WireBot' 'Jade handshake with WireBot')
        ;;
    esac
    wire_marker_ok=0
    for wire_m in "${wire_markers[@]}"; do
      if grep -Fq "$wire_m" "$server_log"; then wire_marker_ok=1; break; fi
    done
    if [[ $wire_marker_ok != 1 ]]; then
      echo "::error title=Smoke failure::post-session marker absent (expected one of: ${wire_markers[*]}; wire_era=${WIRE_ERA:-unset}, wire_cell=${wire_cell})" >&2
      tail -n 150 "$server_log" >&2
      exit 1
    fi
  fi
  echo '=== wire bot phase complete ==='
fi

printf 'stop\n' >&3
exec 3>&-
set +e
wait "$server_pid"
server_status=$?
set -e
trap - EXIT
[[ $server_status == 0 ]] || { echo "::error title=Smoke failure::Paper exited with status $server_status" >&2; tail -n 100 "$server_log" >&2; exit 1; }
grep -Fq 'Stopping server' "$server_log" || { echo '::error title=Smoke failure::normal Paper shutdown marker absent' >&2; tail -n 100 "$server_log" >&2; exit 1; }
if [[ $EXPECT_ADAPTER == active ]]; then
  if [[ $EXPECTED_MINECRAFT == 26.4 || $EXPECTED_MINECRAFT == 26.4.1 ]]; then
    grep -Fq 'Paper 26.4 Jade adapter stopped; channels and listeners unregistered.' "$server_log" || {
      echo 'Paper 26.4 adapter cleanup marker absent on shutdown' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 26.1.2 || $EXPECTED_MINECRAFT == 26.2 || $EXPECTED_MINECRAFT == 26.3 ]]; then
    grep -Fq 'Embedded JadeBridge target payload shutdown completed.' "$server_log" || {
      echo 'Nested Paper target plugin was not disabled cleanly' >&2; tail -n 120 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21 ]]; then
    grep -Fq 'Paper 1.21.0 Jade 15.1.5 adapter stopped.' "$server_log" || {
      echo 'Paper 1.21.0 adapter cleanup marker absent on shutdown' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.1 ]]; then
    grep -Fq 'Paper 1.21.1 legacy adapter stopped.' "$server_log" || {
      echo 'Paper 1.21.1 adapter cleanup marker absent on shutdown' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.3 ]]; then
    grep -Fq 'Paper 1.21.3 Jade 16.0.4 adapter stopped; channels and listeners unregistered.' "$server_log" || {
      echo 'Paper 1.21.3 adapter cleanup marker absent on shutdown' >&2; tail -n 100 "$server_log" >&2; exit 1;
    }
  elif [[ $EXPECTED_MINECRAFT == 1.21.4 || $EXPECTED_MINECRAFT == 1.21.5 || \
      $EXPECTED_MINECRAFT == 1.21.6 || $EXPECTED_MINECRAFT == 1.21.7 || \
      $EXPECTED_MINECRAFT == 1.21.8 || $EXPECTED_MINECRAFT == 1.21.9 || \
      $EXPECTED_MINECRAFT == 1.21.10 || $EXPECTED_MINECRAFT == 1.21.11 ]]; then
    grep -Fq "Paper $EXPECTED_MINECRAFT Jade " "$server_log" && \
      grep -Fq 'adapter stopped; channels and listeners unregistered.' "$server_log" || {
        echo "Paper $EXPECTED_MINECRAFT adapter cleanup marker absent on shutdown" >&2
        tail -n 100 "$server_log" >&2
        exit 1
      }
  fi
  grep -Fq 'JadeBridge adapter shutdown completed.' "$server_log" || {
    echo 'Bootstrap shutdown completion marker absent' >&2; tail -n 100 "$server_log" >&2; exit 1;
  }
fi

printf 'PASS: Minecraft %s, Java %s, adapter expectation %s\n' "$EXPECTED_MINECRAFT" "$actual_java" "$EXPECT_ADAPTER"
printf 'Logs and metadata: %s\n' "$SMOKE_OUTPUT_DIR"
printf '\nTest metadata:\n'
cat "$SMOKE_OUTPUT_DIR/test-metadata.txt"
printf '\nServer identity/build lines:\n'
grep -E 'Starting minecraft server version|This server is running|MC: |Java version:|Done \(' "$server_log" || true
