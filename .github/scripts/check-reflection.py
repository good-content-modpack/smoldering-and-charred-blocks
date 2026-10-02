#!/usr/bin/env python3
"""Check this repository's own Java/Kotlin source for reflection boundaries."""

from pathlib import Path
import re
import sys

PATTERNS = [
    r"java\.lang\.reflect", r"kotlin\.reflect", r"\bClass\s*\.\s*forName\s*\(",
    r"\.\s*getDeclared(?:Field|Fields|Method|Methods|Constructor|Constructors|Classes|Annotations?)\s*\(",
    r"\.\s*get(?:Field|Fields|Method|Methods|Constructor|Constructors|Classes|RecordComponents|Annotations?)\s*\(",
    r"\.\s*(?:isAnnotationPresent|getSuperclass|getInterfaces|getTypeParameters|getEnclosingClass|getDeclaringClass|getNestHost|getNestMembers)\s*\(",
    r"\.\s*(?:setAccessible|trySetAccessible)\s*\(", r"\bProxy\s*\.\s*newProxyInstance\s*\(",
    r"\.\s*loadClass\s*\(", r"\bMethodHandles\b|\bVarHandle\b|\bsun\.misc\.Unsafe\b",
    r"\.javaClass\.(?:methods|declaredMethods|fields|declaredFields)\b",
    r"::class\.(?:members|memberFunctions|memberProperties)\b",
]
NON_CODE = re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', re.S)


def source_only(text: str) -> str:
    return NON_CODE.sub(lambda match: re.sub(r"[^\n]", " ", match.group()), text)


violations = []
files = sorted(path for path in Path("src").rglob("*") if path.suffix in {".java", ".kt", ".kts"})
for path in files:
    code = source_only(path.read_text())
    for pattern in PATTERNS:
        for match in re.finditer(pattern, code):
            violations.append(f"{path}:{code.count(chr(10), 0, match.start()) + 1}: {pattern}")
if violations:
    print("\n".join(violations), file=sys.stderr)
    sys.exit(1)
print(f"Reflection boundary passed for {len(files)} source files")
