"""Word-level Levenshtein alignment and diacritic check for matched words."""
from __future__ import annotations
from typing import Any
from app.quran import marks_by_base, words_match

def compare_words(reference: list[str], recognized: list[str]) -> list[dict[str, Any]]:
    n, m = len(reference), len(recognized)
    dp = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1): dp[i][0] = i
    for j in range(m + 1): dp[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            cost = int(not words_match(reference[i-1], recognized[j-1]))
            dp[i][j] = min(dp[i-1][j]+1, dp[i][j-1]+1, dp[i-1][j-1]+cost)
    ops: list[tuple[str, str | None, str | None, int | None]] = []
    i, j = n, m
    while i or j:
        same = i and j and words_match(reference[i-1], recognized[j-1])
        if i and j and dp[i][j] == dp[i-1][j-1] + int(not same):
            ops.append(("match" if same else "substitute", reference[i-1], recognized[j-1], i-1)); i-=1; j-=1
        elif i and dp[i][j] == dp[i-1][j]+1:
            ops.append(("missing", reference[i-1], None, i-1)); i-=1
        else:
            ops.append(("extra", None, recognized[j-1], None)); j-=1
    ops.reverse(); result: list[dict[str, Any]] = []
    for kind, ref, heard, ref_index in ops:
        if kind == "match":
            candidates = []
            for expand_dagger_alif in (False, True):
                a = marks_by_base(ref or "", expand_dagger_alif)
                b = marks_by_base(heard or "", expand_dagger_alif)
                if [base for base, _ in a] == [base for base, _ in b]:
                    candidates.append([
                        {"letterIndex": idx, "expected": marks, "heard": b[idx][1]}
                        for idx, (base, marks) in enumerate(a)
                        if b[idx][1] != marks
                    ])
            errors = min(candidates, key=len) if candidates else []
            result.append({"status": "haraka_error" if errors else "correct", "reference": ref, "heard": heard, "referenceIndex": ref_index, "markErrors": errors})
        else: result.append({"status": kind, "reference": ref, "heard": heard, "referenceIndex": ref_index, "markErrors": []})
    return result
