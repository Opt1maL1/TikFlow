"""Modular patch registry and single-pass Smali directory runner."""

from __future__ import annotations

import os
from dataclasses import dataclass, field
from typing import Callable, Dict, Iterable, List, Optional, Sequence, Set, Tuple


@dataclass
class PatchContext:
    """Per-build mutable state passed explicitly to patches instead of module globals."""

    found: Dict[str, Tuple[str, str]] = field(default_factory=dict)
    literals: Dict[str, str] = field(default_factory=dict)


@dataclass
class PatchResult:
    """Structured output of patching one disassembled DEX directory."""

    counts: Dict[str, int] = field(default_factory=dict)
    dirty_files: List[str] = field(default_factory=list)


@dataclass
class Patch:
    """One self-contained Smali rewrite pass."""

    id: str
    phase: int
    apply: Callable[[str, str, PatchContext], Tuple[str, Dict[str, int]]]
    dex_tokens: Tuple[bytes, ...] = ()
    mod_targets: Tuple[str, ...] = ()
    file_filter: Optional[Callable[[str], bool]] = None

    def matches_dex(self, dex: Optional[bytes]) -> bool:
        if dex is None or not self.dex_tokens:
            return True
        return any(tok in dex for tok in self.dex_tokens)


class Registry:
    """Ordered collection of Patches with auto-derived target verification."""

    def __init__(self, patches: Iterable[Patch] = ()):
        self._patches: List[Patch] = sorted(patches, key=lambda p: (p.phase, p.id))

    def register(self, patch: Patch) -> None:
        self._patches.append(patch)
        self._patches.sort(key=lambda p: (p.phase, p.id))

    @property
    def patches(self) -> Tuple[Patch, ...]:
        return tuple(self._patches)

    def all_mod_targets(self) -> List[str]:
        seen: Set[str] = set()
        out: List[str] = []
        for p in self._patches:
            for t in p.mod_targets:
                if t not in seen:
                    seen.add(t)
                    out.append(t)
        return out

    def interesting_dex(self, dex: bytes, literals: Optional[Dict[str, str]] = None) -> bool:
        if literals and any(k.encode("utf-8") in dex for k in literals):
            return True
        return any(p.matches_dex(dex) for p in self._patches if p.dex_tokens)


def walk_smali_files(root: str) -> List[str]:
    out: List[str] = []
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if name.endswith(".smali"):
                out.append(os.path.join(dirpath, name))
    return out


def patch_directory(
    root: str,
    patches: Sequence[Patch],
    dex: Optional[bytes] = None,
    ctx: Optional[PatchContext] = None,
) -> PatchResult:
    """Single-pass Smali rewriter: reads and writes each modified file at most once."""
    context = ctx or PatchContext()
    active = [p for p in sorted(patches, key=lambda p: (p.phase, p.id)) if p.matches_dex(dex)]
    result = PatchResult()
    if not active:
        return result

    for path in walk_smali_files(root):
        rel = os.path.relpath(path, root).replace("\\", "/")
        candidates = [p for p in active if p.file_filter is None or p.file_filter(rel)]
        if not candidates:
            continue
        with open(path, "r", encoding="utf-8") as handle:
            original = handle.read()
        current = original
        for p in candidates:
            current, hits = p.apply(current, rel, context)
            for k, v in hits.items():
                if v:
                    result.counts[k] = result.counts.get(k, 0) + v
        if current != original:
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(current)
            result.dirty_files.append(path)
    return result
