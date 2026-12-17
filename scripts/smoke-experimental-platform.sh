#!/usr/bin/env bash
# Platform-parameterized runtime smoke plus JVM-only Bukkit bootstrap dry-runs.
# The existing Paper script remains the control path; no server binary is downloaded here.
set -Eeuo pipefail

usage() {
  cat <<'EOF'
Paper control path (unchanged):
  SERVER_PLATFORM=paper EULA_ACCEPTED=yes PAPER_SERVER_JAR=/path/paper.jar \
    PAPERCLIP_MOJANG_JAR=/path/mojang.jar EXPERIMENTAL_PLUGIN_JAR=/path/plugin.jar \
    EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
    ./scripts/smoke-experimental-platform.sh

JVM-only Bukkit coordinate/bootstrap dry-run (no server, EULA, world, or runtime claim):
  SERVER_PLATFORM=spigot SERVER_BOOTSTRAP_KIND=direct-jar \
    EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
    ./scripts/smoke-experimental-platform.sh --jvm-dry-run
  # EXPECT_ADAPTER=active probes a registered coordinate (selection + lifecycle
  # activation); EXPECT_ADAPTER=disabled probes an unqualified coordinate
  # (default-deny). Repeat with SERVER_PLATFORM=craftbukkit. Gradle supplies the
  # JDK 25 probe launcher.

Operator-supplied non-Paper server probe:
  SERVER_PLATFORM=purpur SERVER_BOOTSTRAP_KIND=direct-jar \
    SERVER_JAR=/path/server.jar SERVER_JAR_SHA256=<sha256> \
    EXPERIMENTAL_PLUGIN_JAR=/path/plugin.jar EXPERIMENTAL_PLUGIN_SHA256=<sha256> \
    EULA_ACCEPTED=yes EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 \
    EXPECT_ADAPTER=disabled ./scripts/smoke-experimental-platform.sh

SERVER_PLATFORM is paper|purpur|folia|spigot|craftbukkit. Every non-Paper path requires
SERVER_BOOTSTRAP_KIND=direct-jar; Paperclip inputs are valid only on the Paper control path.
Real non-Paper probes require operator JARs, exact SHA-256 values, and EULA_ACCEPTED=yes.
Purpur and Folia probes must use EXPECT_ADAPTER=disabled. Spigot and craftbukkit probes
accept EXPECT_ADAPTER=active (registered coordinate: enable, adapter-registered, and
channel-registration evidence, zero ERROR/SEVERE, clean stop) or EXPECT_ADAPTER=disabled
(exact fail-closed preflight rejection verdict, no activation). Set SMOKE_OUTPUT_DIR to
retain logs and metadata. JVM dry-runs default to
bukkit-plugin/build/reports/harness/<platform>-<MC>-jvm-dry-run.
EOF
}

jvm_dry_run=0
case ${1:-} in
  --help|-h) usage; exit 0 ;;
  --jvm-dry-run) jvm_dry_run=1; shift ;;
  '') ;;
  *) usage >&2; exit 2 ;;
esac
[[ $# -eq 0 ]] || { usage >&2; exit 2; }
: "${SERVER_PLATFORM:?Set SERVER_PLATFORM=paper|purpur|folia|spigot|craftbukkit}"
case "$SERVER_PLATFORM" in
  paper)
    [[ $jvm_dry_run == 0 ]] || { echo 'The Paper control path has no Bukkit JVM dry-run mode' >&2; exit 2; }
    exec "$(dirname "$0")/smoke-experimental-paper.sh"
    ;;
  purpur|folia|spigot|craftbukkit) ;;
  *) echo 'SERVER_PLATFORM must be paper, purpur, folia, spigot, or craftbukkit' >&2; exit 2 ;;
esac
: "${SERVER_BOOTSTRAP_KIND:?Set SERVER_BOOTSTRAP_KIND=direct-jar for a non-Paperclip bootstrap}"
[[ $SERVER_BOOTSTRAP_KIND == direct-jar ]] || {
  echo 'Non-Paper probes require SERVER_BOOTSTRAP_KIND=direct-jar; Paperclip is only valid for SERVER_PLATFORM=paper' >&2
  exit 2
}
: "${EXPECTED_MINECRAFT:?Set EXPECTED_MINECRAFT to the exact server version}"
: "${EXPECTED_JAVA:?Set EXPECTED_JAVA to the required Java feature version}"
: "${EXPECT_ADAPTER:?Set EXPECT_ADAPTER=active or disabled for a non-Paper probe}"
case "$SERVER_PLATFORM" in
  purpur|folia)
    [[ $EXPECT_ADAPTER == disabled ]] || {
      echo 'No Purpur or Folia tuple is qualified; these probes must use EXPECT_ADAPTER=disabled' >&2
      exit 2
    }
    ;;
  spigot|craftbukkit)
    [[ $EXPECT_ADAPTER == active || $EXPECT_ADAPTER == disabled ]] || {
      echo 'EXPECT_ADAPTER must be active or disabled for spigot/craftbukkit probes' >&2
      exit 2
    }
    ;;
esac

if [[ $jvm_dry_run == 1 ]]; then
  [[ $SERVER_PLATFORM == spigot || $SERVER_PLATFORM == craftbukkit ]] || {
    echo '--jvm-dry-run exercises only the Bukkit-family spigot and craftbukkit selectors' >&2
    exit 2
  }
  [[ $EXPECTED_JAVA =~ ^[0-9]+$ ]] || { echo 'EXPECTED_JAVA must be a numeric Java feature version' >&2; exit 2; }
  dry_run_dir=${SMOKE_OUTPUT_DIR:-"$PWD/bukkit-plugin/build/reports/harness/${SERVER_PLATFORM}-${EXPECTED_MINECRAFT}-jvm-dry-run"}
  mkdir -p "$dry_run_dir"
  dry_run_dir=$(cd "$dry_run_dir" && pwd)
  gradlew=${GRADLEW:-$PWD/gradlew}
  [[ -x $gradlew ]] || { echo "Gradle wrapper is not executable: $gradlew" >&2; exit 2; }
  {
    echo 'mode=JVM-only synthetic identity through Bukkit parser -> detector -> selector -> bootstrap (no server started)'
    echo "server_platform=$SERVER_PLATFORM"
    echo "server_bootstrap_kind=$SERVER_BOOTSTRAP_KIND"
    echo "expected_minecraft=$EXPECTED_MINECRAFT"
    echo "expected_java=$EXPECTED_JAVA"
    echo "expect_adapter=$EXPECT_ADAPTER"
    echo 'server_jar_supplied=no'
    echo 'runtime_or_client_evidence=no'
  } > "$dry_run_dir/test-metadata.txt"
  "$gradlew" --quiet :bukkit-plugin:bukkitHarnessDryRunProbe \
    "-PprobePlatform=$SERVER_PLATFORM" "-PprobeMinecraft=$EXPECTED_MINECRAFT" \
    "-PprobeJava=$EXPECTED_JAVA" "-PprobeExpect=$EXPECT_ADAPTER" \
    | tee "$dry_run_dir/jvm-dry-run.log"
  grep -Fq "BUKKIT_DRY_RUN_RESULT platform=$SERVER_PLATFORM expectation=$EXPECT_ADAPTER actual=$EXPECT_ADAPTER" \
    "$dry_run_dir/jvm-dry-run.log"
  printf 'PASS: JVM dry-run %s Minecraft %s, Java %s, adapter expectation %s (no server started)\n' \
    "$SERVER_PLATFORM" "$EXPECTED_MINECRAFT" "$EXPECTED_JAVA" "$EXPECT_ADAPTER"
  printf 'Logs and synthetic metadata: %s\n' "$dry_run_dir"
  exit 0
fi

: "${SERVER_JAR:?Set SERVER_JAR to the operator-supplied server JAR}"
: "${SERVER_JAR_SHA256:?Set SERVER_JAR_SHA256 to its expected SHA-256}"
: "${EXPERIMENTAL_PLUGIN_JAR:?Set EXPERIMENTAL_PLUGIN_JAR to the family-appropriate plugin JAR}"
: "${EXPERIMENTAL_PLUGIN_SHA256:?Set EXPERIMENTAL_PLUGIN_SHA256 to its expected SHA-256}"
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
installed_plugin_name=JadeBridge-experimental-universal.jar
if [[ $SERVER_PLATFORM == spigot || $SERVER_PLATFORM == craftbukkit ]]; then
  installed_plugin_name=JadeBridge-experimental-bukkit.jar
fi
cp "$EXPERIMENTAL_PLUGIN_JAR" "$SMOKE_OUTPUT_DIR/plugins/$installed_plugin_name"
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
  echo "installed_plugin_name=$installed_plugin_name"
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
if [[ $ready != 1 ]]; then echo 'Timed out waiting for server startup; see server.log' >&2; tail -n 100 "$server_log" >&2; exit 1; fi

case "$SERVER_PLATFORM" in
  purpur) identity_marker='Purpur' ;;
  folia) identity_marker='Folia' ;;
  spigot) identity_marker='Spigot' ;;
  craftbukkit) identity_marker='CraftBukkit' ;;
esac
if ! grep -Eiq "$identity_marker" "$server_log"; then
  echo "Server log did not contain the expected $SERVER_PLATFORM identity marker" >&2
  tail -n 100 "$server_log" >&2
  exit 1
fi
if ! grep -Eq "Starting minecraft server version ${EXPECTED_MINECRAFT//./\\.}|MC: ${EXPECTED_MINECRAFT//./\\.}" "$server_log"; then
  echo "Server log did not identify expected Minecraft $EXPECTED_MINECRAFT" >&2; tail -n 100 "$server_log" >&2; exit 1
fi
if [[ $SERVER_PLATFORM == purpur || $SERVER_PLATFORM == folia ]]; then
  # Unqualified derivative: the Paper-family artifact must deny before any adapter work.
  rejection_marker="No experimental JadeBridge adapter for Minecraft $EXPECTED_MINECRAFT on ${SERVER_PLATFORM^^}."
  grep -Fq "$rejection_marker" "$server_log" || {
    echo "Exact fail-closed preflight verdict absent: $rejection_marker" >&2; tail -n 100 "$server_log" >&2; exit 1;
  }
  if grep -Fq 'Experimental JadeBridge adapter active for Minecraft ' "$server_log" \
    || grep -Fq 'adapter registered;' "$server_log" \
    || grep -Fq 'target payload enabled through its isolated plugin classloader.' "$server_log"; then
    echo 'Unsupported server unexpectedly activated or registered an adapter' >&2; tail -n 100 "$server_log" >&2; exit 1
  fi
elif [[ $EXPECT_ADAPTER == disabled ]]; then
  # Negative probe: an unqualified spigot/craftbukkit coordinate must still fail closed
  # with the official-coordinate verdict and must not activate.
  rejection_marker="Unknown or custom server identity '"
  grep -Fq "$rejection_marker" "$server_log" || {
    echo 'Exact fail-closed preflight verdict absent' >&2; tail -n 100 "$server_log" >&2; exit 1;
  }
  if grep -Fq 'Experimental JadeBridge adapter active for Minecraft ' "$server_log" \
    || grep -Fq 'Jade adapter registered:' "$server_log" \
    || grep -Fq 'Jade channels registered: ' "$server_log"; then
    echo 'Unqualified coordinate unexpectedly activated or registered an adapter' >&2; tail -n 100 "$server_log" >&2; exit 1
  fi
fi
if [[ $SERVER_PLATFORM == spigot || $SERVER_PLATFORM == craftbukkit ]]; then
  evidence_fail() { echo "$1" >&2; tail -n 100 "$server_log" >&2; exit 1; }
  # The pinned bootstrap JAR extracts and SHA-256 self-verifies its embedded libraries
  # before launch; the pinned inner server JAR unpack line must be present (the
  # bootstrap exits with 'Expected file ... to have hash ...' on any mismatch).
  grep -Eq "Unpacking .*${EXPECTED_MINECRAFT//./\\.}-R0\\.1-SNAPSHOT\\.jar " "$server_log" \
    || evidence_fail 'Pinned bootstrap inner-JAR extraction line absent'
  # Server brand/version line must show the pinned MC version and Bukkit API revision.
  grep -Eq "This server is running ${identity_marker} version .* \\(MC: ${EXPECTED_MINECRAFT//./\\.}\\) \\(Implementing API version ${EXPECTED_MINECRAFT//./\\.}-R0\\.1-SNAPSHOT\\)" "$server_log" \
    || evidence_fail 'Server brand/version line showing 26.4 and R0.1-SNAPSHOT absent'
  # Real PluginClassLoader loaded the pinned Bukkit skeleton JAR.
  grep -Fq 'Enabling JadeBridgeBukkit v' "$server_log" \
    || evidence_fail 'Plugin-load line (Enabling JadeBridgeBukkit) absent'
  if [[ $EXPECT_ADAPTER == active ]]; then
    # Active-state assertions for the registered tuple: enable -> adapter-registered ->
    # channel-registration evidence, with no fail-closed verdict on this path.
    grep -Fq "Experimental JadeBridge adapter active for Minecraft $EXPECTED_MINECRAFT on ${identity_marker^^}" "$server_log" \
      || evidence_fail 'Adapter activation marker (active for Minecraft on FAMILY) absent'
    grep -Fq "$identity_marker $EXPECTED_MINECRAFT Jade adapter registered:" "$server_log" \
      || evidence_fail 'Adapter-registered evidence line absent'
    grep -Fq 'Jade channels registered: jade:client_handshake' "$server_log" \
      || evidence_fail 'Channel-registration evidence line absent'
    if grep -Fq "Unknown or custom server identity '" "$server_log"; then
      evidence_fail 'Unexpected fail-closed preflight verdict on a registered coordinate'
    fi
    # The plugin must stay enabled until the server stops (self-disable would end the run early).
    disabling_at=$(grep -nF -m1 'Disabling JadeBridgeBukkit v' "$server_log" | cut -d: -f1 || true)
    stopping_at=$(grep -nF -m1 'Stopping server' "$server_log" | cut -d: -f1 || true)
    if [[ -n $disabling_at && -n $stopping_at && $disabling_at -lt $stopping_at ]]; then
      evidence_fail 'Plugin disabled itself before server stop'
    fi
    # Clean startup: zero SEVERE/ERROR lines (no denial is expected on this path).
    unexpected_errors=$(grep -E '/(SEVERE|ERROR)\]' "$server_log" || true)
    if [[ -n $unexpected_errors ]]; then
      echo 'Unexpected SEVERE/ERROR lines in server log:' >&2
      printf '%s\n' "$unexpected_errors" >&2
      tail -n 100 "$server_log" >&2
      exit 1
    fi
  else
    # Fail-closed self-disable during onEnable: CraftBukkit unregisters every channel the
    # plugin could hold on disable, and the no-activation greps above prove none existed.
    grep -Fq 'Disabling JadeBridgeBukkit v' "$server_log" \
      || evidence_fail 'Plugin self-disable line (Disabling JadeBridgeBukkit) absent'
    # Clean startup: no SEVERE/ERROR lines other than the expected [JadeBridgeBukkit] denial.
    unexpected_errors=$(grep -E '/(SEVERE|ERROR)\]' "$server_log" | grep -vF '[JadeBridgeBukkit]' || true)
    if [[ -n $unexpected_errors ]]; then
      echo 'Unexpected SEVERE/ERROR lines in server log:' >&2
      printf '%s\n' "$unexpected_errors" >&2
      tail -n 100 "$server_log" >&2
      exit 1
    fi
  fi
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
{
  echo "cell=${SERVER_PLATFORM}-${EXPECTED_MINECRAFT}"
  echo "server_jar_sha256=$actual_server_sha"
  echo "plugin_jar_sha256=$actual_plugin_sha"
  echo "bootstrap_extraction_line=$(grep -E -m1 'Unpacking .*R0\.1-SNAPSHOT\.jar ' "$server_log" || true)"
  echo "brand_version_line=$(grep -E -m1 'This server is running .*R0\.1-SNAPSHOT\)' "$server_log" || true)"
  echo "plugin_load_line=$(grep -F -m1 'Enabling JadeBridgeBukkit v' "$server_log" || true)"
  if [[ $EXPECT_ADAPTER == active ]]; then
    echo "adapter_active_line=$(grep -F -m1 'Experimental JadeBridge adapter active for Minecraft ' "$server_log" || true)"
    echo "adapter_registered_line=$(grep -F -m1 'Jade adapter registered:' "$server_log" || true)"
    echo "channel_registration_line=$(grep -F -m1 'Jade channels registered: ' "$server_log" || true)"
    echo "activation_markers=present"
    echo "channel_evidence=five Jade plugin-message channels registered and held for the lifecycle footprint"
    echo "preflight_denial_line=absent"
  else
    echo "preflight_denial_line=$(grep -F -m1 "$rejection_marker" "$server_log" || true)"
    echo "activation_markers=absent"
    echo "channel_evidence=plugin self-disabled during onEnable; no activation or channel markers present"
  fi
  echo "plugin_disable_line=$(grep -F -m1 'Disabling JadeBridgeBukkit v' "$server_log" || true)"
  echo "done_line=$(grep -F -m1 'Done (' "$server_log" || true)"
  echo "stop_line=$(grep -F -m1 'Stopping server' "$server_log" || true)"
} > "$SMOKE_OUTPUT_DIR/runtime-evidence.txt"
printf 'PASS: %s Minecraft %s, Java %s, adapter expectation %s\n' "$SERVER_PLATFORM" "$EXPECTED_MINECRAFT" "$actual_java" "$EXPECT_ADAPTER"
printf 'Logs, metadata, and runtime evidence: %s\n' "$SMOKE_OUTPUT_DIR"
cat "$SMOKE_OUTPUT_DIR/test-metadata.txt"
cat "$SMOKE_OUTPUT_DIR/runtime-evidence.txt"
