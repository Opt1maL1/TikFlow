"""Single-pass DEX binary index for fast pre-filtering, anchor discovery, and verification."""

from __future__ import annotations

import struct
from typing import List, Optional, Set, Tuple


def _uleb(data: bytes, at: int) -> Tuple[int, int]:
    result = 0
    shift = 0
    while True:
        b = data[at]
        at += 1
        result |= (b & 0x7F) << shift
        if not (b & 0x80):
            return result, at
        shift += 7


def _decode_mutf8(data: bytes, offset: int) -> str:
    _, pos = _uleb(data, offset)
    end = data.find(b"\x00", pos)
    if end < 0:
        end = len(data)
    return data[pos:end].decode("utf-8", "replace")


def dex_format(dex: bytes) -> str:
    """Version stamp from the 8-byte DEX magic header (e.g. '035', '039')."""
    if len(dex) < 8 or dex[:4] != b"dex\n":
        raise ValueError("not a dex file")
    return dex[4:7].decode("ascii")


def next_dex_name(names: List[str]) -> str:
    """Next classesN.dex slot in the APK."""
    highest = 1
    for name in names:
        if name.startswith("classes") and name.endswith(".dex"):
            middle = name[7:-4]
            if middle.isdigit():
                highest = max(highest, int(middle))
    return "classes%d.dex" % (highest + 1)


class DexIndex:
    """Lazy, single-pass DEX table reader."""

    def __init__(self, data: bytes):
        self.data = data
        if len(data) < 0x70 or data[:4] != b"dex\n":
            raise ValueError("not a dex file")
        (
            self.string_count,
            self.string_off,
            self.type_count,
            self.type_off,
            self.proto_count,
            self.proto_off,
            self.field_count,
            self.field_off,
            self.method_count,
            self.method_off,
            self.class_count,
            self.class_off,
        ) = struct.unpack_from("<IIIIIIIIIIII", data, 56)
        self._strings: Optional[List[str]] = None
        self._types: Optional[List[str]] = None
        self._protos: Optional[List[str]] = None

    def strings(self) -> List[str]:
        if self._strings is not None:
            return self._strings
        out: List[str] = []
        data = self.data
        off = self.string_off
        for i in range(self.string_count):
            str_data_off = struct.unpack_from("<I", data, off + i * 4)[0]
            out.append(_decode_mutf8(data, str_data_off))
        self._strings = out
        return out

    def types(self) -> List[str]:
        if self._types is not None:
            return self._types
        strs = self.strings()
        data = self.data
        off = self.type_off
        out = [
            strs[struct.unpack_from("<I", data, off + i * 4)[0]]
            for i in range(self.type_count)
        ]
        self._types = out
        return out

    def protos(self) -> List[str]:
        if self._protos is not None:
            return self._protos
        strs = self.strings()
        typs = self.types()
        data = self.data
        off = self.proto_off
        out: List[str] = []
        for i in range(self.proto_count):
            _shorty, ret_idx, params_off = struct.unpack_from("<III", data, off + i * 12)
            args = ""
            if params_off:
                size = struct.unpack_from("<I", data, params_off)[0]
                args = "".join(
                    typs[struct.unpack_from("<H", data, params_off + 4 + j * 2)[0]]
                    for j in range(size)
                )
            out.append("(%s)%s" % (args, typs[ret_idx]))
        self._protos = out
        return out

    def method_sig(self, idx: int) -> Tuple[str, str, str]:
        """Return (owner_descriptor, method_name, proto_descriptor)."""
        data = self.data
        typs = self.types()
        protos = self.protos()
        strs = self.strings()
        class_idx, proto_idx, name_idx = struct.unpack_from("<HHI", data, self.method_off + idx * 8)
        return typs[class_idx], strs[name_idx], protos[proto_idx]

    def iter_methods(self):
        """Yield (owner_descriptor, method_name, proto_descriptor) for all method_ids."""
        data = self.data
        typs = self.types()
        protos = self.protos()
        strs = self.strings()
        off = self.method_off
        for i in range(self.method_count):
            class_idx, proto_idx, name_idx = struct.unpack_from("<HHI", data, off + i * 8)
            yield typs[class_idx], strs[name_idx], protos[proto_idx]

    def defined_methods(self) -> Set[str]:
        """Every 'Lcls;->name(args)ret' that has a class_def in this DEX."""
        data = self.data
        typs = self.types()
        protos = self.protos()
        strs = self.strings()
        methods_out: Set[str] = set()

        def read_list(at: int, count: int) -> Tuple[int, List[int]]:
            idx = 0
            out: List[int] = []
            for _ in range(count):
                delta, at = _uleb(data, at)
                idx += delta
                _flags, at = _uleb(data, at)
                _code_off, at = _uleb(data, at)
                out.append(idx)
            return at, out

        for i in range(self.class_count):
            class_data_off = struct.unpack_from("<I", data, self.class_off + i * 32 + 24)[0]
            if not class_data_off:
                continue
            at = class_data_off
            static_fields, at = _uleb(data, at)
            instance_fields, at = _uleb(data, at)
            direct_methods, at = _uleb(data, at)
            virtual_methods, at = _uleb(data, at)
            for _ in range(static_fields + instance_fields):
                _, at = _uleb(data, at)
                _, at = _uleb(data, at)
            at, direct = read_list(at, direct_methods)
            at, virtual = read_list(at, virtual_methods)
            for mid in direct + virtual:
                c_idx, p_idx, n_idx = struct.unpack_from("<HHI", data, self.method_off + mid * 8)
                methods_out.add("%s->%s%s" % (typs[c_idx], strs[n_idx], protos[p_idx]))

        return methods_out
