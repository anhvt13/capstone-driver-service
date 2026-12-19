#!/bin/bash
# PreToolUse hook (matcher: Bash) — block escalate execution patterns.
# "Simple" variant: no tokenizer/array, just grep -E over $CMD (plus one
# quote-stripped copy for the merge check). Trades a little precision
# for a lot less code — see the trade-offs note at the bottom.

set -u

INPUT=$(cat)
CMD=$(printf '%s' "$INPUT" | node -e 'let s="";process.stdin.on("data",d=>s+=d).on("end",()=>{try{process.stdout.write(JSON.parse(s).tool_input?.command||"")}catch{}})')

[ -z "$CMD" ] && exit 0

deny() { echo "BLOCKED by hook: $1 — executed: $CMD" >&2; exit 2; }

# 1. sudo
printf '%s' "$CMD" | grep -Eq '(^|[;&|[:space:]])sudo[[:space:]]' && deny "sudo"

# 2. force push: long flag, short -f, or any combined short flag containing f
#    (scoped loosely to "push appears somewhere in the command" — see note)
if printf '%s' "$CMD" | grep -Eq '\bpush\b'; then
  printf '%s' "$CMD" | grep -Eq -- '--force(-with-lease)?\b|(^|[[:space:]])-[A-Za-z]*f[A-Za-z]*([[:space:]]|$)' \
    && deny "force push"
fi

# 3. push to a protected branch, any number of flags in between, with or
#    without a HEAD: refspec prefix
printf '%s' "$CMD" | grep -Eq \
  'git[[:space:]]+push([[:space:]]+-[^[:space:]]+)*[[:space:]]+\S+[[:space:]]+(HEAD:)?(main|master|production|prod)\b' \
  && deny "push directly to protected branch"

# 4. reading sensitive files, via any command (substring match is enough —
#    no need to isolate tokens for this one)
printf '%s' "$CMD" | grep -Eq \
  '\.env(\.[^[:space:]]+)?\b|secrets?/|\.pem\b|\.key\b|\.pfx\b|\.p12\b|\bid_rsa\b|\bid_ed25519\b|\bcredentials(\.json)?\b|\.aws/credentials\b|\.kube/config\b|\.npmrc\b|\.netrc\b' \
  && deny "command references a sensitive file"

# 5. agent-initiated PR merge — strip quotes once so `gh "pr" merge` still
#    matches, plus a check for the REST-API-level merge endpoint
CMD_NOQ=$(printf '%s' "$CMD" | tr -d "\"'")
printf '%s' "$CMD_NOQ" | grep -Eq '\bpr[[:space:]]+merge\b' && deny "auto-merge by agent (gh pr merge)"
printf '%s' "$CMD"     | grep -Eq 'pulls/[0-9]+/merge'      && deny "auto-merge by agent (REST API merge endpoint)"

exit 0

# --- Trade-offs vs. the tokenized version ---
# - Force-push check is no longer scoped to "this specific push invocation":
#   it just checks "push" appears anywhere in the command AND a force-ish
#   flag appears anywhere in the command. A chained command like
#   `git push origin feature && rm -f tmp.txt` would now be FALSELY
#   blocked, because `-f` from the unrelated `rm` trips the check. Safer
#   failure direction (over-block, not under-block), but worth knowing.
# - The protected-branch regex uses ERE's `(...)*` group repetition to
#   skip over any number of flags, so it's actually no less capable than
#   the tokenized loop for that specific check.
# - Sensitive-file check is a plain substring match — no token boundaries
#   — so a comment or argument that merely *mentions* ".env" in passing
#   (e.g. `echo "remember to update .env"`) would also be blocked.
# - Quote-stripping is done once on the whole string via `tr -d`, not
#   per-token, so it's cheap but loses fidelity (e.g. legitimately
#   quoted text elsewhere in the command loses its quotes too before
#   the merge check runs — harmless here since that copy is only used
#   for detection, never executed).
