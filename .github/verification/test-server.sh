#!/usr/bin/env bash
set -euo pipefail
root=$(cd "${1:?Pass the directory containing hydraulic, geyser and floodgate}" && pwd)
server=$(mktemp -d "$root/verification-server.XXXXXX")
log="$root/server.log"
pid=
cleanup() {
  if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT
echo "Isolated server directory: $server"
mkdir -p "$server/mods"
installer=$(curl -fsSL https://meta.fabricmc.net/v2/versions/installer | jq -er 'map(select(.stable))[0].version')
curl -fsSL -o "$server/server.jar" "https://meta.fabricmc.net/v2/versions/loader/26.4.1/0.20.1/$installer/server/jar"
curl -fsSL -o "$server/mods/fabric-api.jar" "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.170.0%2B26.4.1/fabric-api-0.170.0%2B26.4.1.jar"
cp "$root/geyser/bootstrap/mod/fabric/build/libs/Geyser-Fabric.jar" "$server/mods/"
cp "$root/floodgate/fabric/build/libs/floodgate-fabric.jar" "$server/mods/"
cp "$root/hydraulic/fabric/build/libs/hydraulic-fabric.jar" "$server/mods/"
cp "$root/hydraulic/test/build/libs/hydraulic-test-mod-fabric.jar" "$server/mods/"
cd "$server"
echo eula=true > eula.txt
printf 'server-ip=127.0.0.1\nserver-port=0\n' > server.properties
# Bind Geyser to loopback and avoid public signaling discovery in this test.
mkdir -p config/Geyser-Fabric
bedrock_port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1]); s.close()')
cat > config/Geyser-Fabric/config.yml <<CONFIG
bedrock:
  address: 127.0.0.1
  port: $bedrock_port
  signaling:
    advertise-addresses: [127.0.0.1]
    stun-discovery: false
CONFIG
mkfifo console
# Keep the FIFO open so the server can receive its stop command.
exec 3<>console
java -Xmx4G -jar server.jar nogui < console > "$log" 2>&1 &
pid=$!
ready=false
for ((i=0; i<240; i++)); do
  if grep -q 'Run /geyser help' "$log" &&
     grep -q 'boot Floodgate' "$log" &&
     grep -q 'Converted .* packs for mods' "$log"; then ready=true; break; fi
  if ! kill -0 "$pid" 2>/dev/null; then break; fi
  sleep 5
done
if [[ "$ready" == true ]]; then
  sleep 15
  printf 'stop\n' >&3
  for ((i=0; i<180; i++)); do
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
fi
if kill -0 "$pid" 2>/dev/null; then
  echo "Server did not stop within the deadline" >&2
  tail -200 "$log"
  exit 1
fi
status=0
wait "$pid" || status=$?
pid=
cat "$log"
[[ "$ready" == true && "$status" == 0 ]] || { echo "Server failed to start or stop cleanly" >&2; exit 1; }
for mod in geyser-fabric floodgate hydraulic hydraulic_test_mod; do
  grep -Eq "^[[:space:]]*-[[:space:]]+$mod[[:space:]]" "$log" || { echo "Missing loaded mod: $mod" >&2; exit 1; }
done
if grep -E 'ERROR\]|FATAL\]|Exception in thread' "$log"; then
  echo "Server logged errors; inspect server.log" >&2
  exit 1
fi
echo "All mods loaded and the server started and stopped cleanly."
