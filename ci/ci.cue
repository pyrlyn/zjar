// Source of truth for .github/workflows/ci.yml and ci-command.yml (plan.md section 10).
// Regenerate with `mise run ci:gen`; CI fails if the YAML is stale.
//
// Order: the check of the generated files on Linux, then the macOS build and tests. A failed job
// stops the rest. A pull request starts CI once, when it is opened or marked ready for review;
// drafts and later pushes start nothing. Comment `/ci` or `run ci` on the pull request to run it
// for the last commit. GitHub does not count such a run on the pull request, so `manual-result`
// copies its result to the commit, the required check included.
package ci

// Shared workflows of pyrlyn/ci, at one commit.
_ciSha: "6ef9d2e4bb1b1e1bcd3b33fad962d0de7e29d106"

_notDraft: "github.event_name != 'pull_request' || !github.event.pull_request.draft"

// Pinned to full commit SHAs (SonarCloud githubactions:S7637).
_checkout: "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1"
_mise:     "jdx/mise-action@138657d3802327733c2c415677eb495ff96a46ca"

workflow: {
	name: "ci"
	// Pull requests and manual runs only, not pushes to main (section 10).
	on: {
		pull_request: types: ["opened", "reopened", "ready_for_review"]
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	// A pull request and the manual runs of its branch share a group, so a new run replaces the old.
	concurrency: {
		group:                "ci-${{ github.event.pull_request.head.label || format('{0}:{1}', github.repository_owner, github.ref_name) }}"
		"cancel-in-progress": true
	}
	jobs: generated: {
		name:              "generated workflows"
		if:                _notDraft
		"runs-on":         "ubuntu-latest"
		"timeout-minutes": 10
		steps: [
			{uses: _checkout},
			{
				name: "Install cue (mise.toml)"
				uses: _mise
				with: install_args: "cue"
			},
			{
				name: "Generated workflows match ci/ci.cue"
				// Only cue is installed; the task must not pull the rest of mise.toml.
				env: MISE_TASK_RUN_AUTO_INSTALL: "false"
				run: "mise run ci:check"
			},
		]
	}
	jobs: "macos-arm64": {
		name:              "macOS arm64 build and tests"
		needs:             ["generated"]
		"runs-on":         "macos-15"
		"timeout-minutes": 30
		steps: [
			{uses: _checkout},
			{
				name: "Install pinned toolchain (mise.toml)"
				uses: _mise
			},
			{
				name: "Library JAR matches library/"
				run:  "mise run library:check"
			},
			{
				name: "Unit tests"
				run:  "mise run test:unit"
			},
			{
				name: "Fixtures, JVM oracle, native build and negative checks"
				run:  "mise run test:fixtures"
			},
			{
				name: "Bounded fuzz smoke run"
				run:  "mise run test:fuzz"
			},
			{
				name: "Record commit, target, toolchain and coverage"
				if:   "always()"
				run: """
					{
					  echo "### zjar CI record"
					  echo '```'
					  echo "commit: $(git rev-parse HEAD)"
					  echo "host: $(uname -sm)"
					  echo "zig: $(zig version)"
					  echo "java: $(java -version 2>&1 | head -n 1)"
					  echo "cue: $(cue version | head -n 1)"
					  echo "ran: library JAR, unit tests, fixture oracle, inspect, native build at --opt none and speed, negative CLI and build checks, fuzz smoke (15000 runs)"
					  echo "skipped: none in this job"
					  echo '```'
					} >> "$GITHUB_STEP_SUMMARY"
					"""
			},
		]
	}
	// The check that the branch protection of main requires, by this name. GitHub counts a skipped
	// job as passed, so the build job cannot carry the name: it is skipped when `generated` fails.
	jobs: gate: {
		name:              "macOS arm64"
		needs:             ["generated", "macos-arm64"]
		if:                "always() && (\(_notDraft))"
		"runs-on":         "ubuntu-latest"
		"timeout-minutes": 5
		steps: [{
			name: "Required jobs passed"
			env: RESULTS: "${{ join(needs.*.result, ' ') }}"
			run: """
				for r in $RESULTS; do
				  [ "$r" = success ] || { echo "::error::a required job ended with: $r"; exit 1; }
				done
				"""
		}]
	}
	jobs: "manual-result": {
		name:  "manual result"
		needs: ["generated", "macos-arm64", "gate"]
		if:    "always() && github.event_name == 'workflow_dispatch'"
		permissions: statuses: "write"
		uses: "pyrlyn/ci/.github/workflows/ci-report.yml@\(_ciSha)"
		with: {
			needs:    "${{ toJSON(needs) }}"
			required: "macOS arm64=gate"
		}
	}
}

// Comment `/ci`, `run ci` or `запусти ci` on a pull request to run ci.yml for its last commit.
// Needs write access to the repository. GitHub starts this workflow from the default branch. The
// shared workflow checks the author's access and never runs code of the pull request.
command: {
	name: "CI command"
	on: issue_comment: types: ["created"]
	permissions: {}
	// One group per comment, so that a later comment never drops the command.
	concurrency: {
		group:                "ci-command-${{ github.event.comment.id }}"
		"cancel-in-progress": true
	}
	jobs: command: {
		permissions: {
			actions:         "write"
			contents:        "read"
			"pull-requests": "write"
			statuses:        "write"
		}
		uses: "pyrlyn/ci/.github/workflows/ci-command.yml@\(_ciSha)"
	}
}
