#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workflow="$repo_root/.github/workflows/dependabot-auto-merge.yml"
tmp_dir="$(mktemp -d "${TMPDIR:-/tmp}/dependabot-update-type.XXXXXX")"
trap 'rm -rf "$tmp_dir"' EXIT

# Fleet standard: both gated steps (rules preflight and merge) carry one
# explicit patch/minor allow-list condition; nothing major-excludes.
python3 - "$workflow" "$tmp_dir" <<'PY'
from pathlib import Path
import sys
import yaml

workflow_path = Path(sys.argv[1])
document = yaml.safe_load(workflow_path.read_text())
steps = document["jobs"]["auto-merge"]["steps"]
by_name = {step.get("name"): step for step in steps}

expected = (
    "steps.metadata.outputs.update-type == 'version-update:semver-patch' "
    "|| steps.metadata.outputs.update-type == 'version-update:semver-minor'"
)
for name in (
    "Verify main requires the aggregate CI check",
    "Enable auto-merge for patch and minor updates",
):
    step = by_name.get(name)
    if step is None:
        raise SystemExit(f"FAIL: fleet workflow is missing the step {name}")
    condition = " ".join(str(step.get("if", "")).split())
    if condition != expected:
        raise SystemExit(f"FAIL: {name} has an ineligible-update condition: {condition}")
print("PASS: preflight and merge require explicit semver-patch/minor")

text = workflow_path.read_text()
if "version-update:semver-major" in text:
    raise SystemExit("FAIL: update types must be allow-listed, not major-excluded")

# The merge run script must refuse an empty AUTO_MERGE_TOKEN before invoking gh.
merge_run = by_name["Enable auto-merge for patch and minor updates"]["run"]
if '[ -z "$GH_TOKEN" ]' not in merge_run:
    raise SystemExit("FAIL: merge must reject an empty automation token")
if "gh pr merge --auto --rebase" not in merge_run:
    raise SystemExit("FAIL: merge must queue the PR with gh pr merge --auto --rebase")
print("PASS: merge guard refuses an empty token and queues with --auto --rebase")
PY

guard="$tmp_dir/merge-guard.sh"
python3 - "$workflow" "$guard" <<'PY'
from pathlib import Path
import sys
import yaml

document = yaml.safe_load(Path(sys.argv[1]).read_text())
step = next(
    step for step in document["jobs"]["auto-merge"]["steps"]
    if step.get("name") == "Enable auto-merge for patch and minor updates"
)
Path(sys.argv[2]).write_text(step["run"])
PY

mkdir -p "$tmp_dir/bin"
cat > "$tmp_dir/bin/gh" <<'EOF'
#!/usr/bin/env bash
set -u
printf '%s\n' "$*" >> "$MOCK_MERGE_LOG"
EOF
chmod +x "$tmp_dir/bin/gh"

log="$tmp_dir/merge.log"
set +e
output="$(
    PATH="$tmp_dir/bin:$PATH" \
    PR_URL='https://example.invalid/pull/1' \
    GH_TOKEN='' \
    MOCK_MERGE_LOG="$log" \
    bash "$guard" 2>&1
)"
status=$?
set -e
printf '%s\n' "$output" | sed 's/^/  /'
if [ "$status" -eq 0 ] || [ -s "$log" ]; then
    echo "FAIL: an empty AUTO_MERGE_TOKEN did not stop the merge" >&2
    exit 1
fi
grep -Fq 'AUTO_MERGE_TOKEN is empty or not configured' <<< "$output" || {
    echo "FAIL: missing-token error is not actionable" >&2
    exit 1
}
echo "PASS: rejected empty token before invoking gh"

log="$tmp_dir/merge-ok.log"
set +e
output="$(
    PATH="$tmp_dir/bin:$PATH" \
    PR_URL='https://example.invalid/pull/1' \
    GH_TOKEN='test-token' \
    MOCK_MERGE_LOG="$log" \
    bash "$guard" 2>&1
)"
status=$?
set -e
printf '%s\n' "$output" | sed 's/^/  /'
if [ "$status" -ne 0 ]; then
    echo "FAIL: a configured token should queue the merge" >&2
    exit 1
fi
grep -Fq 'pr merge --auto --rebase https://example.invalid/pull/1' "$log" || {
    echo "FAIL: merge did not queue auto-merge" >&2
    exit 1
}
echo "PASS: accepted configured token and queued the merge"
