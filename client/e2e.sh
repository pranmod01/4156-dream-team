#!/usr/bin/env bash
# AI-generated (Claude, Claude Opus 5.5), reviewed by Rob
#
# End-to-end test and demo of the lab client against a running service.
# Two labs (two clients of the service) and three people: lab A's admin,
# a lab A member, and lab B's admin. Checks what each command prints and
# returns, that the labs can't see each other's jobs or machines, and that
# both labs submitting jobs at the same time get the right results.
#
# Usage:
#   client/e2e.sh                      # service at http://localhost:8080
#   client/e2e.sh https://<cloud-url>  # any other deployment
#   PAUSE=1 client/e2e.sh              # wait for Enter between steps (demo)
#
# Each run registers new labs with unique names, so it can be run again and
# again against the same database. Profiles go in a temporary folder, so
# your own ~/.labcli is untouched.

set -uo pipefail
url="${1:-${LAB_URL:-http://localhost:8080}}"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
lab_cmd="$here/lab"
export LAB_URL="$url"
LAB_HOME="$(mktemp -d)"
export LAB_HOME
trap 'rm -rf "$LAB_HOME"' EXIT

run_id="$(date +%s)-$$"
lab_a="lab-a-$run_id"
lab_b="lab-b-$run_id"
passed=0
failed=0
out=""
status=0

# lab <args...>: run the client, echo it, keep its output and exit status.
lab() {
  echo
  echo "\$ lab $*"
  out="$("$lab_cmd" "$@" 2>&1 | grep -v '^Picked up')"
  status=${PIPESTATUS[0]}
  echo "$out" | sed 's/^/    /'
}

check() { # check <description> <condition...>
  local what="$1"; shift
  if "$@"; then
    echo "  PASS: $what"; passed=$((passed + 1))
  else
    echo "  FAIL: $what"; failed=$((failed + 1))
  fi
}
exit_is() { [ "$status" -eq "$1" ]; }
says() { grep -q -- "$1" <<<"$out"; }
step() {
  echo
  echo "=== $* ==="
  if [ -n "${PAUSE:-}" ]; then read -r -p "(Enter to continue)" _; fi
}
job_id() { sed -n 's/^Job \([0-9][0-9]*\) is.*/\1/p' <<<"$out" | head -1; }
totals() { sed -n 's/^Lab totals: \([0-9]*\) queued, \([0-9]*\) running.*/\1 \2/p' <<<"$out"; }

echo "Testing the lab client against $url"
if ! "$lab_cmd" help >/dev/null 2>&1; then
  echo "The client did not compile or run. Is a JDK (17+) installed?"; exit 2
fi

step "1. Lab A's admin registers the lab and adds a GPU and a CPU"
lab register "$lab_a" --max-cpus 4 --max-gpus 1 --name Alice --profile a-admin
check "register succeeds" exit_is 0
check "register prints the API key" says "Lab API key"
key_a="$(sed -n 's/^apiKey=//p' "$LAB_HOME/a-admin.properties")"
lab add gpu --mem 80 --profile a-admin
check "add GPU succeeds" exit_is 0
gpu_a="$(sed -n 's/.* as resource \([0-9]*\)\./\1/p' <<<"$out")"
lab add cpu --mem 64 --cores 8 --profile a-admin
check "add CPU succeeds" exit_is 0

step "2. A lab member joins with the lab's key"
lab join "$lab_a" --key "$key_a" --name Bob --profile a-bob
check "join succeeds" exit_is 0
lab join "$lab_a" --key not-a-real-key --profile a-nobody
check "join with a wrong key is refused (401)" says "Error 401"
lab add gpu --mem 80 --profile a-bob
check "a member can't add machines" says "Only the lab admin"

step "3. The member submits two GPU jobs: one runs, one waits"
lab submit gpu --mem 40 --hours 2 --profile a-bob
check "first job runs on the GPU" says "RUNNING on resource(s) \[$gpu_a\]"
job_running="$(job_id)"
lab submit gpu --mem 40 --hours 2 --profile a-bob
check "second job is queued" says "is QUEUED"
job_queued="$(job_id)"
lab queue --profile a-bob
check "queue shows why the second job waits" says "waiting: lab is at its usage limit"
check "queue marks the member's own jobs" says "^$job_running\*"
lab status "$job_running" --profile a-admin
check "admin sees the member's job (same lab)" says "Job $job_running: RUNNING"

step "4. Bad requests get clear errors"
lab submit gpu --units 5 --mem 40 --hours 1 --profile a-bob
check "too many units is refused (400)" says "Error 400"
lab submit cpu --mem 32 --hours 1 --profile a-bob
check "CPU job without --cores is refused (400)" says "minCores is required"
lab cancel "$job_running" --profile a-bob
check "a running job can't be cancelled (409)" says "Error 409"
lab remove "$gpu_a" --profile a-admin
check "a GPU in use can't be removed (409)" says "Error 409"
lab offline "$gpu_a" --profile a-admin
check "a GPU in use can't go offline (409)" says "Error 409"

step "5. Lab B is a separate client: it can't see or touch lab A"
lab register "$lab_b" --max-cpus 2 --max-gpus 1 --profile b-admin
check "lab B registers" exit_is 0
lab queue --profile b-admin
check "lab B's queue is empty" says "0 queued, 0 running"
lab status "$job_running" --profile b-admin
check "lab B gets 404 for lab A's job" says "Error 404"
lab cancel "$job_queued" --profile b-admin
check "lab B can't cancel lab A's job (404)" says "Error 404"
lab remove "$gpu_a" --profile b-admin
check "lab B can't remove lab A's GPU (404)" says "Error 404"
lab resources --profile b-admin
check "lab B sees none of lab A's machines" says "No resources yet"

step "6. Both labs submit jobs at the same time"
lab add gpu --mem 80 --profile b-admin
for i in 1 2 3; do
  "$lab_cmd" submit gpu --mem 40 --hours 1 --profile a-bob >/dev/null 2>&1 &
  "$lab_cmd" submit gpu --mem 40 --hours 1 --profile b-admin >/dev/null 2>&1 &
done
wait
lab queue --profile a-admin
read -r a_queued a_running <<<"$(totals)"
check "lab A: still exactly 1 running job (one GPU, limit 1)" [ "${a_running:-x}" = 1 ]
check "lab A: its 1 earlier + 3 new jobs are queued" [ "${a_queued:-x}" = 4 ]
lab queue --profile b-admin
read -r b_queued b_running <<<"$(totals)"
check "lab B: 1 running, 2 queued, none of lab A's" \
  [ "${b_running:-x}/${b_queued:-x}" = "1/2" ]

step "7. Cleaning up a queued job and lab limits"
lab cancel "$job_queued" --profile a-bob
check "a queued job can be cancelled" says "Cancelled job $job_queued"
lab status "$job_queued" --profile a-bob
check "the cancelled job is gone (404)" says "Error 404"
lab limits --max-gpus 2 --profile a-admin
check "admin raises the GPU limit" says "2 GPUs at a time"
lab resources --profile a-admin
check "resources show the new limit" says "GPU: 1 of 2 in use"

echo
echo "=== $passed passed, $failed failed ==="
[ "$failed" -eq 0 ]
