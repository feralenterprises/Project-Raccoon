"""Canonical JSON (RFC 8785 rules for the value types scenarios use) and SHA-256 pinning."""
import hashlib
import json


def canonical(obj) -> bytes:
    def check(o):
        if isinstance(o, float) and (o != o or o in (float("inf"), float("-inf"))):
            raise ValueError("non-finite number")
        if isinstance(o, dict):
            for v in o.values():
                check(v)
        elif isinstance(o, list):
            for v in o:
                check(v)
    check(obj)
    # RFC 8785: keys sorted by UTF-16 code units, no whitespace, minimal escaping.
    def enc(o):
        if isinstance(o, dict):
            items = sorted(o.items(), key=lambda kv: kv[0].encode("utf-16-be"))
            return "{" + ",".join(json.dumps(k, ensure_ascii=False) + ":" + enc(v) for k, v in items) + "}"
        if isinstance(o, list):
            return "[" + ",".join(enc(v) for v in o) + "]"
        if isinstance(o, bool) or o is None:
            return json.dumps(o)
        if isinstance(o, float) and o.is_integer():
            return str(int(o))
        return json.dumps(o, ensure_ascii=False)
    return enc(obj).encode("utf-8")


def sha256_of(obj) -> str:
    return hashlib.sha256(canonical(obj)).hexdigest()


def sha256_file(path) -> str:
    with open(path, encoding="utf-8") as f:
        return sha256_of(json.load(f))
