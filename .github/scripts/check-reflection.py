#!/usr/bin/env python3
"""Check this repository's own Java/Kotlin source for reflection boundaries."""

from pathlib import Path
import re
import sys

MEMBERS = (r"getDeclared(?:Field|Fields|Method|Methods|Constructor|Constructors|Classes|Annotations?)"
           r"|get(?:Field|Fields|Method|Methods|Constructor|Constructors|Classes|RecordComponents|Annotations?)"
           r"|isAnnotationPresent|getSuperclass|getInterfaces|getTypeParameters|getEnclosingClass|getDeclaringClass"
           r"|getNestHost|getNestMembers|setAccessible|trySetAccessible|loadClass")
PATTERNS = [
    r"java\.lang\.reflect", r"kotlin\.reflect", r"\bClass\s*(?:\.\s*forName\s*\(|::\s*forName\b)",
    rf"(?:\.\s*(?:{MEMBERS})\s*\(|::\s*(?:{MEMBERS})\b)",
    r"\bProxy\s*(?:\.\s*newProxyInstance\s*\(|::\s*newProxyInstance\b)",
    r"\bMethodHandles\b|\bVarHandle\b|\bsun\.misc\.Unsafe\b",
    r"::class\s*\.\s*(?:members|memberFunctions|memberProperties)\b",
]
CLASS_PROPERTIES = (r"methods|declaredMethods|fields|declaredFields|constructors|declaredConstructors"
                    r"|annotations|declaredAnnotations|classes|declaredClasses|recordComponents|superclass"
                    r"|interfaces|typeParameters|enclosingClass|declaringClass|nestHost|nestMembers")
CLASS_EXPR = r"(?:\b[\w.]+\s*::\s*class\s*\.\s*java(?:ObjectType|PrimitiveType)?\b|\.\s*javaClass\b)"


def source_only(text: str, kotlin: bool = False) -> str:
    """Mask inert tokens without changing offsets; recurse into Kotlin ${...} expressions."""
    out = list(text)
    size = len(text)

    def mask(start, end):
        for i in range(start, end):
            if text[i] != '\n':
                out[i] = ' '

    def quoted(i, delimiter):
        template = kotlin and delimiter != "'"
        escaped = delimiter != '"""'
        mask(i, i + len(delimiter))
        i += len(delimiter)
        while i < size:
            if text.startswith(delimiter, i):
                end = i + len(delimiter)
                mask(i, end)
                return end
            if escaped and text[i] == '\\':
                end = min(i + 2, size)
                mask(i, end)
                i = end
            elif template and text.startswith('${', i):
                mask(i, i + 2)
                i = code(i + 2, interpolation=True)
            else:
                mask(i, i + 1)
                i += 1
        return i

    def code(i, interpolation=False):
        braces = 0
        while i < size:
            if text.startswith('//', i):
                end = text.find('\n', i + 2)
                if end < 0:
                    end = size
                mask(i, end)
                i = end
            elif text.startswith('/*', i):
                end, depth = i + 2, 1
                while end < size and depth:
                    if text.startswith('*/', end):
                        depth -= 1
                        end += 2
                    elif kotlin and text.startswith('/*', end):
                        depth += 1
                        end += 2
                    else:
                        end += 1
                mask(i, end)
                i = end
            elif text.startswith('"""', i):
                i = quoted(i, '"""')
            elif text[i] in '\"\'':
                i = quoted(i, text[i])
            elif interpolation and text[i] == '}' and not braces:
                mask(i, i + 1)
                return i + 1
            else:
                if interpolation:
                    braces += (text[i] == '{') - (text[i] == '}')
                i += 1
        return i

    code(0)
    return ''.join(out)


def violations_in(text: str, kotlin: bool = False):
    code = source_only(text, kotlin)
    patterns = list(PATTERNS)
    if kotlin:
        receiver_type = r"(?:java\s*\.\s*lang\s*\.\s*)?Class\s*<"
        typed = set(re.findall(rf"\b(\w+)\s*:\s*{receiver_type}", code))
        typed.update(re.findall(rf"\b(?:val|var)\s+(\w+)\s*=\s*[^\n;]*?{CLASS_EXPR}", code))
        receiver = CLASS_EXPR if not typed else rf"(?:{CLASS_EXPR}|\b(?:{'|'.join(map(re.escape, sorted(typed)))})\b)"
        patterns.append(rf"{receiver}\s*\??\.\s*(?:{CLASS_PROPERTIES})\b")
    for pattern in patterns:
        for match in re.finditer(pattern, code):
            yield code.count('\n', 0, match.start()) + 1, pattern


def main():
    violations = []
    files = sorted(path for path in Path('src').rglob('*') if path.suffix in {'.java', '.kt', '.kts'})
    for path in files:
        for line, pattern in violations_in(path.read_text(encoding='utf-8'), path.suffix != '.java'):
            violations.append(f'{path}:{line}: {pattern}')
    if violations:
        print('\n'.join(violations), file=sys.stderr)
        return 1
    print(f'Reflection boundary passed for {len(files)} source files')
    return 0


if __name__ == '__main__':
    sys.exit(main())
