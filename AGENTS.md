# Farra Agent Guide

## Git Rules

- Branches should have a prefix; `feat/` for feature additions, `fix/` for fixes, `docs/` for just doc changes, `ci/` for CI, etc.

- Commits follow conventional format

- PR titles are the conventional squash title; PR bodies use `.github/PULL_REQUEST_TEMPLATE.md`

- For visual UI changes, capture current screenshots and attach them with `gh pr edit <number> --attach './screenshot.png#Descriptive alt text'`; repeat `--attach` for multiple images. To place them in the PR's Screenshots section, use local Markdown image references in `--body-file` and attach those same paths; `gh` uploads the files and rewrites the references. Do not commit screenshot files solely for PR attachments.

- When you open a PR, a GitHub action will run to review the code change and `pr-agent` will either approve or leave a comment. You should poll post-PR and await the review results, evaluate the report, and decide what callouts are correct. For each comment that is correct, commit a change to fix it. For each comment you deem you shouldn't take action on, add your response in a GitHub comment. Every review thread must have a concise reply comment before it is resolved: `Fixed in <sha>: <1-line summary>` for fixes, or the reason it was not acted on. Once you push the fixes, reply to and resolve threads that you pushed a fix for, then continue to poll until either no more action is reported or you've reached 5 rounds of reviews and you're still getting comments.

## Comment Rules

- Default to zero comments. Omit narration, banners, commented-out code, and workaround justifications; when unsure, delete.

- Keep only:
  - License or legal headers.
  - Non-obvious constraints forced by an external dependency, OS, hardware, or protocol we cannot change (verified live).
  - KDoc defining a public API contract.
  - Issue, spec, or RFC links explaining constraints code cannot express.
  - Style-only or faulty formatter/lint suppressions (never suppress correctness or safety checks).

- Fix surprising code instead of explaining it: rename, extract, type, or refactor the root cause.

- Encode invariants we control with types, runtime checks, tests, or lint instead of `IMPORTANT` or `do not remove` comments.

- Audit the diff before committing or opening a PR; remove any comment outside the keep list and refactor code that relied on it.

## Documentation Rules

- Before opening or updating a PR, assess whether the change affects `docs/` and whether a doc update is needed.

- Be conservative with doc additions (same bar as comments): prefer updating an existing doc over creating a new one, and skip doc edits when code and types already express the change.

- Document only verified behavior present in the repository today; omit roadmap items, planned features, and unconfirmed hypotheses.

- Limit prose and avoid filler: prefer concise tables, structured specs, and diagrams over narration.

- Keep machine-specific paths, device quirks, and scratch notes out of tracked docs.
