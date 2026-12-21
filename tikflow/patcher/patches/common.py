"""Shared regex and Smali table-rewriting helpers."""

from __future__ import annotations

import re
from typing import Dict, List, Optional, Tuple


def required_literal(pattern: "re.Pattern[str]") -> str:
    """Longest fixed literal in `pattern` to skip regex matching when absent."""
    raw = pattern.pattern
    # Extract longest unescaped alphanumeric/descriptor run without regex metachars.
    best = ""
    cur: List[str] = []
    i = 0
    n = len(raw)
    while i < n:
        ch = raw[i]
        if ch == "\\" and i + 1 < n:
            nxt = raw[i + 1]
            if nxt in ".-/$[](){}*+?^|\\;":
                cur.append(nxt)
            else:
                if len(cur) > len(best):
                    best = "".join(cur)
                cur = []
            i += 2
            continue
        if ch in ".*+?[](){}|^$":
            if len(cur) > len(best):
                best = "".join(cur)
            cur = []
            i += 1
            continue
        cur.append(ch)
        i += 1
    if len(cur) > len(best):
        best = "".join(cur)
    return best


def apply_rules(
    text: str,
    rules: List[Tuple[str, "re.Pattern[str]", str]],
    needles: Optional[List[str]] = None,
) -> Tuple[str, Dict[str, int]]:
    """Apply compiled (label, pattern, replacement) rules to `text`."""
    counts: Dict[str, int] = {}
    if needles is None:
        needles = [required_literal(pat) for _label, pat, _repl in rules]
    for (label, pattern, replacement), needle in zip(rules, needles):
        if needle and needle not in text:
            continue
        text, hits = pattern.subn(replacement, text)
        if hits:
            counts[label] = counts.get(label, 0) + hits
    return text, counts


def apply_literal_table(text: str, literals: Dict[str, str]) -> Tuple[str, Dict[str, int]]:
    """Replace exact quoted literal strings inside Smali string constants."""
    counts: Dict[str, int] = {}
    for old, new in literals.items():
        quoted_old = '"%s"' % old
        if quoted_old in text:
            n = text.count(quoted_old)
            text = text.replace(quoted_old, '"%s"' % new)
            counts[old] = counts.get(old, 0) + n
    return text, counts
