// Source of truth for .github/workflows/ci.yml (plan.md section 10).
// Regenerate with `mise run ci:gen`; CI fails if the YAML is stale.
package ci

workflow: {
	name: "ci"
	// Pull requests and manual runs only, not pushes to main (section 10).
	on: {
		pull_request: {}
		workflow_dispatch: {}
	}
	permissions: contents: "read"
	concurrency: {
		group:                "ci-${{ github.ref }}"
		"cancel-in-progress": true
	}
	jobs: "macos-arm64": {
		name:              "macOS arm64"
		"runs-on":         "macos-15"
		"timeout-minutes": 30
		steps: [
			// Pinned to full commit SHAs (SonarCloud githubactions:S7637).
			{uses: "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1"},
			{
				name: "Install pinned toolchain (mise.toml)"
				uses: "jdx/mise-action@138657d3802327733c2c415677eb495ff96a46ca"
			},
			{
				name: "Generated workflow matches ci/ci.cue"
				run:  "mise run ci:check"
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
					  echo "ran: unit tests, fixture oracle, inspect, native build at --opt none and speed, negative CLI and build checks, fuzz smoke (15000 runs)"
					  echo "skipped: none in this job"
					  echo '```'
					} >> "$GITHUB_STEP_SUMMARY"
					"""
			},
		]
	}
}
