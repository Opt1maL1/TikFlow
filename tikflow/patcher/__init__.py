"""Modular Smali/DEX patching engine for TikFlow."""

from .dexindex import DexIndex, dex_format, next_dex_name
from .registry import Patch, PatchContext, PatchResult, Registry

__all__ = [
    "DexIndex",
    "Patch",
    "PatchContext",
    "PatchResult",
    "Registry",
    "dex_format",
    "next_dex_name",
]
