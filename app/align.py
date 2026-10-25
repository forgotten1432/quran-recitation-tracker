"""Word-level Levenshtein alignment and diacritic check for matched words."""
from __future__ import annotations
from typing import Any
from app.quran import marks_by_base, strip_marks

def compare_words(reference: list[str], recognized: list[str]) -> list[dict[str, Any]]:
    n, m = len(reference), len(recognized)
    dp = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1): dp[i][0] = i
    for j in range(m + 1): dp[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            cost = int(strip_marks(reference[i-1]) != strip_marks(recognized[j-1]))
            dp[i][j] = min(dp[i-1][j]+1, dp[i][j-1]+1, dp[i-1][j-1]+cost)
    ops: list[tuple[str, str | None, str | None, int | None]] = []
    i, j = n, m
    while i or j:
        if i and j and dp[i][j] == dp[i-1][j-1] + int(strip_marks(reference[i-1]) != strip_marks(recognized[j-1])):
            ops.append(("match" if strip_marks(reference[i-1]) == strip_marks(recognized[j-1]) else "substitute", reference[i-1], recognized[j-1], i-1)); i-=1; j-=1
        elif i and dp[i][j] == dp[i-1][j]+1:
            ops.append(("missing", reference[i-1], None, i-1)); i-=1
        else:
            ops.append(("extra", None, recognized[j-1], None)); j-=1
    ops.reverse(); result: list[dict[str, Any]] = []
    for kind, ref, heard, ref_index in ops:
        if kind == "match":
            a, b = marks_by_base(ref or ""), marks_by_base(heard or "")
            errors = [{"letterIndex": idx, "expected": marks, "heard": b[idx][1]} for idx, (base, marks) in enumerate(a) if idx < len(b) and b[idx][0] == base and b[idx][1] != marks]
            result.append({"status": "haraka_error" if errors else "correct", "reference": ref, "heard": heard, "referenceIndex": ref_index, "markErrors": errors})
        else: result.append({"status": kind, "reference": ref, "heard": heard, "referenceIndex": ref_index, "markErrors": []})
    return result
