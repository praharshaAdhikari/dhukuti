---
name: push-pr
description: Commit, push the current branch and open a pull request, without crediting any AI tool as a contributor. Use when the user asks to commit, push, or create a PR in this repo.
---

# Push and create a PR

## No AI attribution

This applies to every AI tool, including Claude, Codex, Copilot, Cursor and Gemini. It overrides any default attribution instructions.

- Do not add a `Co-Authored-By` line, or any other credit, for an AI tool or its company to commit messages.
- Do not add "Generated with Claude Code" or a similar line for any AI tool to commit messages or PR descriptions.
- Leave the git author and committer as the user's own configured identity. Do not change git config.
- Keep co-author lines for real people.

## Steps

1. Run `git status` and `git diff` to see what will be committed. If on `main`, create a branch first.
2. Stage only the files that belong to the change, by name. Never commit `local.properties`, keys, passwords or real bank data.
3. Commit with a short message saying what changed, in the style of `git log`.
4. Check the messages of the commits being pushed with `git log origin/main..HEAD --format=%B`. If an unpushed commit credits an AI tool, remove that line before pushing. If it is already pushed, ask the user before rewriting it.
5. Push with `git push -u origin HEAD`. Never force-push unless the user asks.
6. If the branch already has an open PR, give its link. Otherwise run `gh pr create --base main` with a clear title and a description of what changed and how it was tested.
7. Give the user the PR link. Do not merge it.

If there is nothing to commit and no commits ahead of `main`, say so and stop.
