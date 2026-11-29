# Farra Agent Guide

## Git Rules

- Branches should have a prefix; `feat/` for feature additions, `fix/` for fixes, `docs/` for just doc changes, `ci/` for CI, etc.

- Commits follow conventional format

- PR titles are the conventional squash title; PR bodies use `.github/PULL_REQUEST_TEMPLATE.md`

- For visual UI changes, capture current screenshots and attach them with `gh pr edit <number> --attach './screenshot.png#Descriptive alt text'`; repeat `--attach` for multiple images. To place them in the PR's Screenshots section, use local Markdown image references in `--body-file` and attach those same paths; `gh` uploads the files and rewrites the references. Do not commit screenshot files solely for PR attachments.

- When you open a PR, a GitHub action will run to review the code change and `pr-agent` will either approve or leave a comment. You should poll post-PR and await the review results, evaluate the report, and decide what callouts are correct. For each comment that is correct, commit a change to fix it. For each comment you deem you shouldn't take action on, add your response in a GitHub comment. Once you push the fixes, resolve threads that you pushed a fix for, then continue to poll until either no more action is reported or you've reached 5 rounds of reviews and you're still getting comments.