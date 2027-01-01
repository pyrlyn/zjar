// Source of truth for .github/workflows/ci.yml (plan.md section 10). Regenerate with `mise run ci:gen`;
// CI fails if the YAML is stale.
//
// Order: the check of the generated files on Linux, then the macOS build and tests. A failed job
// stops the rest. A pull request starts CI once, when it is opened or marked ready for review;
// drafts and later pushes start nothing. Comment `/ci` or `run ci` on the pull request to run it
// for the last commit. GitHub does not count such a run on the pull request, so `manual-result`
// copies its result to the commit, the required check included.
package ci

import (
	"github.com/pyrlyn/ci/pipeline"
	shared "github.com/pyrlyn/ci/steps"
)

workflows: ci: {
	name: "ci"
	// Pull requests and manual runs only, not pushes to main (section 10).
	on: {
		pull_request: types: pipeline.#PullRequestTypes
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	concurrency: pipeline.#Concurrency
	jobs: generated: pipeline.#Generated & {name: "generated workflows"}
	jobs: "macos-arm64": {
		name:              "macOS arm64 build and tests"
		needs:             ["generated"]
		"runs-on":         "macos-15"
		"timeout-minutes": 90
		// Two computers share the checks. Together they run all of them.
		strategy: matrix: part: [1, 2]
		steps: [
			{uses: shared.#Actions.checkout.ref},
			{
				name: "Install pinned toolchain (mise.toml)"
				uses: shared.#Actions.mise.ref
			},
			{
				name: "Library JAR matches library/"
				if:   "matrix.part == 1"
				run:  "mise run library:check"
			},
			{
				name: "Unit tests"
				if:   "matrix.part == 1"
				run:  "mise run test:unit"
			},
			{
				name: "Fixtures, JVM oracle, native build and negative checks"
				run:  "mise run test:fixtures -- --part ${{ matrix.part }}"
			},
			{
				name: "Bounded fuzz smoke run"
				if:   "matrix.part == 2"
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
					  echo "part: ${{ matrix.part }} of 2"
					  echo "part 1: library JAR, unit tests, the fixtures that later checks use and a quarter of the others (oracle, inspect, native build at --opt none and speed), negative CLI and build checks"
					  echo "part 2: the other fixtures, fuzz smoke (15000 runs)"
					  echo "skipped: none, the two parts together have every check"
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
		if:                "always() && (\(pipeline.#NotDraft))"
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
	jobs: "manual-result": pipeline.#ManualResult & {
		needs: ["generated", "macos-arm64", "gate"]
		with: required: "macOS arm64=gate"
	}
}
