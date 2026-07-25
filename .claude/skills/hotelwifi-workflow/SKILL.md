---
name: hotelwifi-workflow
description: >-
  Change and issue-tracking discipline for this repo. Use before committing, pushing, opening a PR, or
  filing a GitHub issue. Covers the never-touch-main rule, branch → commit → PR for everything, when
  something should be a (high-level, what-not-how) issue, and the exact git/PR/issue commands — via the
  GitHub API since `gh` is not assumed to be installed.
---

# HotelWifi — workflow

## 1. Never commit or push to `main`
`main` is currently unprotected, so the rule is **convention, enforced by you**. Every change — code,
docs, tooling — goes on a branch and lands via PR.
```bash
git checkout -b <type>/<short-desc>   # feat/… fix/… chore/… docs/…
# … make changes …
git add -A && git commit
git push -u origin <branch>            # routes through the session's git proxy
```
If a push fails on a network error, retry up to 4× with backoff (2s, 4s, 8s, 16s).

## 2. Commit trailers
End every commit body with:
```
Co-Authored-By: Claude <noreply@anthropic.com>
```
Keep messages about *what changed and why*. Never put model identifiers, tokens, or internal hostnames
in commits, PR text, or code.

## 3. Opening a PR
Prefer the `gh` CLI when it is available and authenticated (`gh auth status`) — it is the simplest path:
```bash
gh pr create --base main --head <branch> --title "…" --body "…"
gh pr checks <n>     # watch CI
gh run watch <id> --exit-status
```
If `gh` is **not** installed (e.g. a headless session), fall back to the GitHub REST API with the session
token, and note that pushes route through the session's git proxy:
```bash
curl -sS -X POST \
  -H "Authorization: Bearer $GH_TOKEN" -H "Accept: application/vnd.github+json" \
  https://api.github.com/repos/<owner>/<repo>/pulls \
  -d '{"title":"…","head":"<branch>","base":"main","body":"…"}'
```
If the API returns *"GitHub access to this repository is not enabled for this session"*, the repo has to
be attached with push access first (an `add_repo`/session-permission step the user performs) — surface
that to the user rather than routing around it. Do **not** create a PR unless the user asked for one.

## 4. Issues are the durable backlog — high-level, what-not-how
- File an issue when work is a **feature-sized unit** a future session can pick up independently.
  Mirror the altitude in [`docs/ROADMAP.md`](../../../docs/ROADMAP.md): *what and why*, not step-by-step
  implementation. If in doubt whether something is an issue, **ask the user.**
- Issues are **not session logs.** Don't file "did X today"; file "the app should do X."
- Every feature issue should link back to its section in `docs/SPEC.md`.
```bash
curl -sS -X POST \
  -H "Authorization: Bearer $GH_TOKEN" -H "Accept: application/vnd.github+json" \
  https://api.github.com/repos/<owner>/<repo>/issues \
  -d '{"title":"…","body":"… (links to SPEC §N)","labels":["roadmap"]}'
```

## 5. Scope discipline
- One concern per branch/PR. The foundation PR (docs + tooling + CI + issues) deliberately ships **no
  app code** — the app skeleton is its own issue so it lands under this same discipline.
- Keep `docs/SPEC.md` and `docs/ROADMAP.md` in sync when scope changes; the version numbers in SPEC §8,
  the dev skill, and CI must not contradict each other.
