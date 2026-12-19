#!/usr/bin/env bash
# Validate the server identity before sending credentials to the deployment job.
set -euo pipefail
umask 077
private=$(mktemp -d)
trap 'rm -rf "$private"' EXIT
cd "$private"
port=${DEPLOY_PORT:-22}
printf '%s\n' "$DEPLOY_KNOWN_HOSTS" > trusted
target="$DEPLOY_HOST"
if [[ "$port" != 22 ]]; then target="[$DEPLOY_HOST]:$port"; fi

# Fetch the public host key only. Never accept a key from the network automatically.
for attempt in 1 2 3; do
    if ssh-keyscan -T 10 -t ed25519 -p "$port" "$DEPLOY_HOST" 2>/dev/null \
        | awk '$2=="ssh-ed25519" {print $2, $3}' > observed && [[ -s observed ]]; then
        break
    fi
    sleep 3
done
if [[ ! -s observed ]]; then
    echo '::error::SSH did not return an Ed25519 host key.'
    exit 1
fi
ssh-keygen -F "$target" -f trusted 2>/dev/null | awk '$2=="ssh-ed25519" {print $2, $3}' > expected || true
if grep -Fxf expected observed >/dev/null; then
    echo 'SSH host key matches the pinned identity.' | tee -a "$GITHUB_STEP_SUMMARY"
    exit 0
fi
echo '::error::Host identity changed or not configured. Deployment blocked.'
# Allow the operator to compare the public key after a server rebuild.
# The encrypted copy has no address, login or private credentials.
if [[ -n "${DEPLOY_AUDIT_PUBLIC:-}" ]]; then
    printf '%s\n' "$DEPLOY_AUDIT_PUBLIC" > audit.pub
    openssl pkeyutl -encrypt -pubin -inkey audit.pub -in observed \
        -pkeyopt rsa_padding_mode:oaep -pkeyopt rsa_oaep_md:sha256 -out sealed
    echo "Encrypted identity: $(base64 -w0 sealed)"
fi
exit 1
