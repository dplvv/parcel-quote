#!/usr/bin/env bash
# Run from the repository root. Only verified public facts go into the artifact.
set -euo pipefail
: "${DEPLOY_HOST:?}" "${DEPLOY_USER:?}" "${DEPLOY_KEY:?}" "${DEPLOY_KNOWN_HOSTS:?}" "${RELEASE:?}"
umask 077
private=$(mktemp -d)
trap 'rm -rf "$private"' EXIT
printf '%s\n' "$DEPLOY_KEY" > "$private/key"
printf '%s\n' "$DEPLOY_KNOWN_HOSTS" > "$private/hosts"
unset DEPLOY_KEY DEPLOY_KNOWN_HOSTS
export ANSIBLE_NOCOLOR=1 ANSIBLE_HOST_KEY_CHECKING=True ANSIBLE_RETRY_FILES_ENABLED=False
export ANSIBLE_SSH_ARGS="-o UserKnownHostsFile=$private/hosts -o ControlMaster=auto -o ControlPersist=60s -o ControlPath=$private/%C"
mkdir -p reports
summary=reports/deploy.txt
printf 'Verified release %s\n' "$RELEASE" > "$summary"

for pass in 1 2; do
    log="$private/play-$pass"
    echo "Ansible pass $pass"
    if ! ansible-playbook -i deploy/inventory.yml deploy/site.yml --private-key "$private/key" > "$log" 2>&1; then
        # The raw log may include the SSH endpoint. Print only task names.
        grep '^TASK \[' "$log" | tail -1 || true
        echo 'Deployment failed. Check the last task with a trusted local connection.' >&2
        exit 1
    fi
    recap=$(grep -E '^quote +: +ok=' "$log")
    grep -Eq 'unreachable=0 +failed=0' <<< "$recap"
    grep -Fq 'HTTP 200 regional 1250 g = 390 RUB' "$log"
    identity=$(grep -oE 'Identity ghcr.io/[^ ]+ [0-9a-f]{64} true [0-9TZ.:-]+' "$log")
    printf 'Pass %d\n%s\n%s\nHTTP 200 regional 1250 g = 390 RUB\n' "$pass" "$recap" "$identity" | tee -a "$summary"
    if [[ $pass == 1 ]]; then
        initial="$identity"
    else
        grep -Eq 'changed=0( |$)' <<< "$recap"
        [[ "$identity" == "$initial" ]]
    fi
done
echo 'PASS: second run made no changes, container ID and start time unchanged.' | tee -a "$summary"
