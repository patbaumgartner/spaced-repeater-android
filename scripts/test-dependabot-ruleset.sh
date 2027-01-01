#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
workflow="$repo_root/.github/workflows/dependabot-auto-merge.yml"
tmp_dir="$(mktemp -d "${TMPDIR:-/tmp}/dependabot-ruleset.XXXXXX")"
trap 'rm -rf "$tmp_dir"' EXIT

# Fleet standard: one fail-closed preflight step ("Verify main requires the
# aggregate CI check") reads only the paginated branch-rules metadata with
# GITHUB_TOKEN, and the merge step uses the guarded AUTO_MERGE_TOKEN.
python3 - "$workflow" "$tmp_dir" <<'PY'
import json
from pathlib import Path
import sys
import yaml

workflow_path = Path(sys.argv[1])
out = Path(sys.argv[2])
document = yaml.safe_load(workflow_path.read_text())
steps = document["jobs"]["auto-merge"]["steps"]
by_name = {step.get("name"): step for step in steps}

preflight = by_name.get("Verify main requires the aggregate CI check")
merge = by_name.get("Enable auto-merge for patch and minor updates")
if preflight is None or merge is None:
    raise SystemExit("FAIL: fleet workflow is missing the preflight or merge step")
if preflight.get("env", {}).get("GH_TOKEN") != "${{ secrets.GITHUB_TOKEN }}":
    raise SystemExit("FAIL: branch-rules preflight must keep GITHUB_TOKEN")
if merge.get("env", {}).get("GH_TOKEN") != "${{ secrets.AUTO_MERGE_TOKEN }}":
    raise SystemExit("FAIL: only the actual merge must use AUTO_MERGE_TOKEN")
fetch = by_name["Fetch Dependabot metadata"]
if fetch.get("with", {}).get("github-token") != "${{ secrets.GITHUB_TOKEN }}":
    raise SystemExit("FAIL: metadata fetching must keep GITHUB_TOKEN")

expected_condition = (
    "steps.metadata.outputs.update-type == 'version-update:semver-patch' "
    "|| steps.metadata.outputs.update-type == 'version-update:semver-minor'"
)
for name in ("Verify main requires the aggregate CI check", "Enable auto-merge for patch and minor updates"):
    condition = " ".join(str(by_name[name].get("if", "")).split())
    if condition != expected_condition:
        raise SystemExit(f"FAIL: {name} has an ineligible-update condition: {condition}")
if "version-update:semver-major" in workflow_path.read_text():
    raise SystemExit("FAIL: update types must be allow-listed, not major-excluded")
print("PASS: preflight and merge carry the canonical patch/minor condition and token discipline")

run = preflight["run"]
if run.count("gh api ") != 1:
    raise SystemExit("FAIL: preflight must make exactly one branch-rules API call")
if 'repos/$GITHUB_REPOSITORY/rules/branches/main?per_page=100' not in run:
    raise SystemExit("FAIL: paginated main branch-rules endpoint is missing")
if "--paginate --slurp" not in run:
    raise SystemExit("FAIL: main branch rules must be read with pagination")
for forbidden in ("branches/main/protection", "/rulesets"):
    if forbidden in run:
        raise SystemExit(f"FAIL: removed protection endpoint is still referenced: {forbidden}")
print("PASS: only the paginated main branch-rules endpoint is used")
(out / "preflight.sh").write_text(run)

required_rule = {
    "type": "required_status_checks",
    "parameters": {
        "required_status_checks": [{"context": "Test, lint, and package"}],
    },
}
fixtures = {
    "valid-main": [[required_rule]],
    "valid-second-page": [[{"type": "pull_request", "parameters": {}}], [required_rule]],
    "missing-context": [[{
        "type": "required_status_checks",
        "parameters": {"required_status_checks": [{"context": "Build and unit tests"}]},
    }]],
    "wrong-type": [[required_rule | {"type": "pull_request"}]],
    "empty": [[]],
}
for name, fixture in fixtures.items():
    (out / f"{name}.json").write_text(json.dumps(fixture))
PY

mkdir -p "$tmp_dir/bin"
cat > "$tmp_dir/bin/gh" <<'EOF'
#!/usr/bin/env bash
set -u
if [ "${MOCK_GH_MODE:-}" = 'api-failure' ]; then
    echo 'mock GitHub API failure' >&2
    exit 1
fi
case " $* " in
    *'/rules/branches/main?per_page=100'*)
        cat "$MOCK_RULES"
        ;;
    *)
        printf 'Unexpected mock gh invocation: %s\n' "$*" >&2
        exit 2
        ;;
esac
EOF
chmod +x "$tmp_dir/bin/gh"

run_preflight() {
    local fixture="$1"
    local mode="${2:-rules}"
    local case_dir
    case_dir="$(mktemp -d "${TMPDIR:-/tmp}/dependabot-case.XXXXXX")"
    set +e
    PATH="$tmp_dir/bin:$PATH" \
    GITHUB_REPOSITORY='owner/repo' \
    RUNNER_TEMP="$case_dir" \
    REQUIRED_CONTEXT='Test, lint, and package' \
    GH_TOKEN='test-token' \
    MOCK_GH_MODE="$mode" \
    MOCK_RULES="$fixture" \
    bash "$tmp_dir/preflight.sh" > "$case_dir/output" 2>&1
    local status=$?
    set -e
    cat "$case_dir/output"
    rm -rf "$case_dir"
    return "$status"
}

expect() {
    local name="$1"
    local expected="$2"
    local fixture="${3:-$tmp_dir/$name.json}"
    local mode="${4:-rules}"
    set +e
    local output
    output="$(run_preflight "$fixture" "$mode")"
    local status=$?
    set -e
    printf '%s\n' "$output" | sed 's/^/  /'
    if [ "$expected" = 'success' ] && [ "$status" -ne 0 ]; then
        echo "FAIL: $name should be accepted" >&2
        return 1
    fi
    if [ "$expected" = 'failure' ] && [ "$status" -eq 0 ]; then
        echo "FAIL: $name should be rejected by the real inline predicate" >&2
        return 1
    fi
    echo "PASS: $name"
}

expect valid-main success
expect valid-second-page success
expect missing-context failure
expect wrong-type failure
expect empty failure
expect api-failure failure "$tmp_dir/valid-main.json" api-failure
