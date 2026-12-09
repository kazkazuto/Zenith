#!/bin/bash
# Publishes the dev branch as a release: copies dev onto main without the
# dev-only files, then pushes to the release and main branches.
# Run from the repo root on dev, after bumping the version and committing.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
ver=$(grep '^mod_version=' gradle.properties | cut -d= -f2)
wt="$(mktemp -d)/relwt"
git push -q origin dev:dev
git fetch -q origin +refs/heads/release:refs/remotes/origin/release +refs/heads/main:refs/remotes/origin/main
git merge-base --is-ancestor origin/release origin/main
git branch -D rel 2>/dev/null || true
git worktree add -q -b rel "$wt" origin/main
cd "$wt"
git rm -rq .
git checkout dev -- .
git checkout origin/release -- build.gradle
git rm -rqf .github/workflows/check.yml src/gametest staff-notes.md CLAUDE.md tools
git commit -qm "Zenith $ver"
git push -q origin rel:release
git push -q origin rel:main
git log -1 --format='%h %s'
cd - >/dev/null
git worktree remove --force "$wt"
git branch -D rel
