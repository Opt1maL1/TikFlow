"""Structured Smali method manipulation primitives.

Avoids the classic regex-patching hazards:
- Never inserts before multi-line `.param` or `.annotation` blocks.
- Always accounts for parameter registers when bumping `.registers` so scratch
  registers `v0..vN` never alias `p0` (`this`).
- Emits `invoke-static/range` whenever any register index is >= 16 or count > 5.
- Maps primitive field types (`Z`, `B`, `S`, `C`, `I`, `J`, `F`, `D`) to exact
  `iget-*` / `sget-*` opcodes.
"""

from __future__ import annotations

import re
from typing import List, Optional, Tuple

IGET_OPCODES = {
    "Z": "iget-boolean",
    "B": "iget-byte",
    "S": "iget-short",
    "C": "iget-char",
    "I": "iget",
    "F": "iget",
    "J": "iget-wide",
    "D": "iget-wide",
}

SGET_OPCODES = {
    "Z": "sget-boolean",
    "B": "sget-byte",
    "S": "sget-short",
    "C": "sget-char",
    "I": "sget",
    "F": "sget",
    "J": "sget-wide",
    "D": "sget-wide",
}


def field_get_opcode(field_type: str, static: bool = False) -> str:
    """Exact Dalvik iget/sget opcode for `field_type`."""
    table = SGET_OPCODES if static else IGET_OPCODES
    if field_type in table:
        return table[field_type]
    return "sget-object" if static else "iget-object"


def parse_param_regs(descriptor: str, is_static: bool = False) -> int:
    """Count Dalvik parameter registers (including `p0` when non-static)."""
    count = 0 if is_static else 1
    m = re.search(r"\(([^)]*)\)", descriptor)
    if not m:
        return count
    params = m.group(1)
    i = 0
    n = len(params)
    while i < n:
        ch = params[i]
        if ch in ("J", "D"):
            count += 2
            i += 1
        elif ch == "L":
            end = params.find(";", i)
            if end < 0:
                break
            count += 1
            i = end + 1
        elif ch == "[":
            while i < n and params[i] == "[":
                i += 1
            if i < n and params[i] == "L":
                end = params.find(";", i)
                if end < 0:
                    break
                i = end + 1
            else:
                i += 1
            count += 1
        else:
            count += 1
            i += 1
    return count


def method_insert_index(rows: List[str]) -> Optional[int]:
    """First safe executable instruction index inside a `.method ... .end method` block."""
    in_annotation = False
    for idx in range(1, len(rows)):
        stripped = rows[idx].strip()
        if in_annotation:
            if stripped == ".end annotation":
                in_annotation = False
            continue
        if not stripped or stripped == ".param" or stripped == ".end param" or stripped.startswith(
            (".registers ", ".locals ", ".prologue", ".line ", ".param ", ".end param", "#")
        ):
            continue
        if stripped.startswith(".annotation "):
            in_annotation = True
            continue
        return idx
    return None


def _reg_num(reg: str) -> Optional[int]:
    if len(reg) >= 2 and reg[0] == "v" and reg[1:].isdigit():
        return int(reg[1:])
    return None


def invoke_static_stmt(regs: List[str], target: str) -> str:
    """Format `invoke-static` or `invoke-static/range` safely for any register index."""
    use_range = len(regs) > 5
    if not use_range:
        for r in regs:
            num = _reg_num(r.strip())
            if num is not None and num >= 16:
                use_range = True
                break
            if r.strip().startswith("p") and r.strip()[1:].isdigit() and int(r.strip()[1:]) >= 16:
                use_range = True
                break
    if use_range and regs:
        return "    invoke-static/range {%s .. %s}, %s" % (regs[0].strip(), regs[-1].strip(), target)
    return "    invoke-static {%s}, %s" % (", ".join(r.strip() for r in regs), target)


def ensure_locals(rows: List[str], needed_locals: int, param_regs: int) -> List[str]:
    """Ensure `.registers` or `.locals` has room for `needed_locals` scratch regs (`v0..`)."""
    out = list(rows)
    for i, line in enumerate(out):
        stripped = line.strip()
        if stripped.startswith(".registers "):
            cur = int(stripped.split()[1])
            want = param_regs + needed_locals
            if cur < want:
                out[i] = line.replace(stripped, ".registers %d" % want)
            return out
        if stripped.startswith(".locals "):
            cur = int(stripped.split()[1])
            if cur < needed_locals:
                out[i] = line.replace(stripped, ".locals %d" % needed_locals)
            return out
    return out


def inject_method_entry(
    text: str,
    header_pattern: re.Pattern,
    build_snippet,
    needed_locals: int = 1,
) -> Tuple[str, int]:
    """Safely inject Smali instructions at the start of matching `.method` blocks.

    `build_snippet(method_header, rows)` returns a list of lines (or None to skip).
    """
    hits = 0
    lines = text.splitlines(keepends=True)
    out: List[str] = []
    i = 0
    n = len(lines)
    while i < n:
        line = lines[i]
        if header_pattern.search(line):
            end = i + 1
            while end < n and not lines[end].lstrip().startswith(".end method"):
                end += 1
            if end < n:
                block = lines[i : end + 1]
                snippet = build_snippet(line, block)
                if snippet:
                    is_static = " static " in line
                    param_regs = parse_param_regs(line, is_static=is_static)
                    block = ensure_locals(block, needed_locals, param_regs)
                    at = method_insert_index(block)
                    if at is not None:
                        block = block[:at] + snippet + block[at:]
                        hits += 1
                out.extend(block)
                i = end + 1
                continue
        out.append(line)
        i += 1
    return "".join(out), hits
