# Testing Morphe pull requests in this fork

For PR testing, review or upstream readiness, start with
[PR preflight](.agents/skills/morphe-pr-preflight/SKILL.md). Use
[patch validation](.agents/skills/morphe-patch-validation/SKILL.md) for code, builds and compatibility
and [runtime regression](.agents/skills/morphe-runtime-regression/SKILL.md) for device tests.
Read the target branch's `CONTRIBUTING.md`, PR template and CI workflow before deciding coverage.

Keep these files on the fork. If a feature branch starts at upstream `dev`, read the skills
from a separate checkout of this fork's `main` and run their scripts **in the PR checkout**.
For example, with `FORK` set to the absolute path of that separate checkout, run

```sh
python3 "$FORK/.agents/skills/morphe-pr-preflight/scripts/plan.py" --base upstream/dev --head HEAD
```

Check the remote and refresh the base first. Report exact revisions, tests, failures and gaps.
Keep private APKs, credentials, device data and identifying evidence out of commits and PRs.
Testing alone does not authorize publishing a PR or changing account data.
