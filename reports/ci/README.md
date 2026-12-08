# CI Reports

Saved GitHub Actions runs of `.github/workflows/ci.yml` (`./mvnw -B verify` on JDK 17).
Each folder holds the run summary (`summary.txt`, from `gh run view <id>`) and the full
log (`log.txt`, from `gh run view <id> --log`).

| Folder | Commit | Run | Result |
|---|---|---|---|
| `2026-12-08-main-5a576f5/` | `5a576f5` (merge of #49 into main) | [47966069970](https://github.com/pranmod01/4156-dream-team/actions/runs/47966069970) | Passed: Checkstyle clean; 254 unit, class and API tests and 21 integration tests pass; PMD and SpotBugs report 0 findings |
| `2026-12-08-main-8c48ed5/` | `8c48ed5` (merge of #52 into main) | [47980084595](https://github.com/pranmod01/4156-dream-team/actions/runs/47980084595) | Passed: Checkstyle clean; 254 unit, class and API tests and 21 integration tests pass; PMD and SpotBugs report 0 findings |

To save a run: `gh run view <id> > summary.txt` and `gh run view <id> --log > log.txt`.
