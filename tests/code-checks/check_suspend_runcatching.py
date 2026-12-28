"""Static guard against bare `runCatching` wrapping suspending calls.

Scope:
- `:core:data` non-test Kotlin sources
- `:core:network` non-test Kotlin sources
- `*ViewModel.kt` non-test Kotlin sources under `feature/`, `composeApp/`, `androidApp/`
- `composeApp/src/iosMain/kotlin/com/trackr/app/platform/IosNotifications.kt`

Run from repository root:
    python3 tests/code-checks/check_suspend_runcatching.py
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path('.')

KNOWN_SUSPEND_CALLS = {
    'withContext',
    'coroutineScope',
    'supervisorScope',
    'delay',
    'withTimeout',
    'withTimeoutOrNull',
    'withLock',
    'withPermit',
    'await',
    'awaitAll',
    'join',
    'joinAll',
    'yield',
    'emit',
    'emitAll',
    'collect',
    'collectLatest',
    'suspendCancellableCoroutine',
    'suspendCoroutine',
    'bodyAsText',
    'bodyAsBytes',
}

# Avoid false positives when a repository suspend fun shares a common sync verb name
# (e.g. MutableList.add, Map.get, Json.decodeFromString).
AMBIGUOUS_SYNC_NAMES = {
    'add',
    'also',
    'apply',
    'cancel',
    'check',
    'clear',
    'close',
    'contains',
    'copy',
    'create',
    'decode',
    'delete',
    'drop',
    'encode',
    'execute',
    'filter',
    'find',
    'first',
    'firstOrNull',
    'format',
    'get',
    'init',
    'last',
    'lastOrNull',
    'let',
    'load',
    'map',
    'open',
    'parse',
    'put',
    'read',
    'remove',
    'reset',
    'run',
    'save',
    'set',
    'single',
    'singleOrNull',
    'start',
    'stop',
    'sync',
    'take',
    'toList',
    'toSet',
    'update',
    'validate',
    'with',
    'write',
}

SUSPEND_FUN_DECL = re.compile(
    r'\bsuspend\s+'
    r'(?:(?:public|internal|private|protected|override|open|final|abstract|inline|noinline|crossinline|operator|infix|tailrec|external|expect|actual)\s+)*'
    r'fun\s+'
    r'(?:<[^>]*>\s*)?'
    r'(?:[\w.<>,?*\s]+\.)?'
    r'(\w+)\s*[\(<]'
)

RUN_CATCHING_CALL = re.compile(r'(?<![\w])runCatching\s*\{')
CALL_NAME = re.compile(r'\b([A-Za-z_]\w*)\s*(?:<[^>\n]*>\s*)?[\({]')
COROUTINE_SCOPE_CALL = re.compile(
    r'\b(?:launch|async|withContext|coroutineScope|supervisorScope|withLock|withPermit|flow|collectLatest)\s*(?:\([^)]*\)\s*)?\{'
)
SUSPEND_FUN_HEADER = re.compile(r'\bsuspend\b[^{}=;]*\bfun\b')


def strip_comments_and_strings(source: str) -> str:
    """Replace comments and string/char literals with spaces, preserving newlines."""
    out: list[str] = []
    i = 0
    n = len(source)
    while i < n:
        ch = source[i]
        nxt = source[i + 1] if i + 1 < n else ''
        # Line comment
        if ch == '/' and nxt == '/':
            while i < n and source[i] != '\n':
                out.append(' ')
                i += 1
            continue
        # Block comment (supports nesting)
        if ch == '/' and nxt == '*':
            depth = 1
            out.append('  ')
            i += 2
            while i < n and depth > 0:
                if source[i] == '/' and i + 1 < n and source[i + 1] == '*':
                    depth += 1
                    out.append('  ')
                    i += 2
                elif source[i] == '*' and i + 1 < n and source[i + 1] == '/':
                    depth -= 1
                    out.append('  ')
                    i += 2
                else:
                    out.append('\n' if source[i] == '\n' else ' ')
                    i += 1
            continue
        # Triple-quoted string
        if source[i:i + 3] == '"""':
            out.append('   ')
            i += 3
            while i < n and source[i:i + 3] != '"""':
                out.append('\n' if source[i] == '\n' else ' ')
                i += 1
            if i < n:
                out.append('   ')
                i += 3
            continue
        # Regular string
        if ch == '"':
            out.append(' ')
            i += 1
            while i < n and source[i] != '"':
                if source[i] == '\\' and i + 1 < n:
                    out.append('\n' if source[i + 1] == '\n' else '  ')
                    i += 2
                else:
                    out.append('\n' if source[i] == '\n' else ' ')
                    i += 1
            if i < n:
                out.append(' ')
                i += 1
            continue
        # Char literal
        if ch == "'":
            out.append(' ')
            i += 1
            while i < n and source[i] != "'":
                if source[i] == '\\' and i + 1 < n:
                    out.append('  ')
                    i += 2
                else:
                    out.append('\n' if source[i] == '\n' else ' ')
                    i += 1
            if i < n:
                out.append(' ')
                i += 1
            continue
        out.append(ch)
        i += 1
    return ''.join(out)


def find_matching_brace(code: str, open_index: int) -> int:
    depth = 0
    for idx in range(open_index, len(code)):
        ch = code[idx]
        if ch == '{':
            depth += 1
        elif ch == '}':
            depth -= 1
            if depth == 0:
                return idx
    return len(code) - 1


def is_main_source_file(path: Path) -> bool:
    parts = path.parts
    if 'src' not in parts:
        return False
    src_set = parts[parts.index('src') + 1]
    return src_set == 'main' or src_set.endswith('Main')


def iter_all_main_kt_files(root: Path = ROOT) -> list[Path]:
    modules = [*root.glob('feature/*'), *root.glob('core/*'), root / 'composeApp', root / 'androidApp']
    files: list[Path] = []
    for module in modules:
        src_dir = module / 'src'
        if not src_dir.is_dir():
            continue
        for kt in src_dir.rglob('*.kt'):
            if is_main_source_file(kt):
                files.append(kt)
    return sorted(files)


def iter_checked_files(root: Path = ROOT) -> list[Path]:
    checked: set[Path] = set()
    for path in iter_all_main_kt_files(root):
        rel = path.relative_to(root).as_posix()
        if rel.startswith('core/data/src/') or rel.startswith('core/network/src/'):
            checked.add(path)
        elif (
            (rel.startswith('feature/') or rel.startswith('composeApp/') or rel.startswith('androidApp/'))
            and path.name.endswith('ViewModel.kt')
        ):
            checked.add(path)
        elif rel == 'composeApp/src/iosMain/kotlin/com/trackr/app/platform/IosNotifications.kt':
            checked.add(path)
    return sorted(checked)


def collect_suspend_names(files: list[Path]) -> set[str]:
    names = set(KNOWN_SUSPEND_CALLS)
    for path in files:
        code = strip_comments_and_strings(path.read_text(encoding='utf-8'))
        for m in SUSPEND_FUN_DECL.finditer(code):
            name = m.group(1)
            if name not in AMBIGUOUS_SYNC_NAMES:
                names.add(name)
    return names


def is_in_suspending_context(code: str, call_pos: int) -> bool:
    """Heuristic: check whether `call_pos` sits inside a suspend fun or coroutine block."""
    # Walk backwards tracking unmatched opening braces to inspect enclosing headers.
    depth = 0
    for idx in range(call_pos - 1, -1, -1):
        ch = code[idx]
        if ch == '}':
            depth += 1
        elif ch == '{':
            if depth > 0:
                depth -= 1
            else:
                header_start = max(0, idx - 220)
                header = code[header_start:idx + 1]
                # Restrict to the current declaration/statement header so a prior
                # closed block or statement cannot leak into the next function.
                cut = max(header.rfind('}'), header.rfind(';'))
                if cut != -1:
                    header = header[cut + 1:]
                if SUSPEND_FUN_HEADER.search(header):
                    return True
                if COROUTINE_SCOPE_CALL.search(header):
                    return True
    # Also handle expression-body suspend functions: `suspend fun foo() = runCatching { ... }`
    line_prefix = code[max(0, call_pos - 220):call_pos]
    eq_idx = line_prefix.rfind('=')
    if eq_idx != -1:
        after_eq = line_prefix[eq_idx + 1:]
        if not any(ch in after_eq for ch in ('{', '}', ';')):
            before_eq = line_prefix[:eq_idx]
            cut = max(before_eq.rfind('}'), before_eq.rfind(';'))
            if cut != -1:
                before_eq = before_eq[cut + 1:]
            if SUSPEND_FUN_HEADER.search(before_eq):
                return True
    return False


def find_violations(path: Path, source: str, suspend_names: set[str]) -> list[tuple[int, str]]:
    code = strip_comments_and_strings(source)
    violations: list[tuple[int, str]] = []
    for m in RUN_CATCHING_CALL.finditer(code):
        start = m.start()
        open_brace = m.end() - 1
        close_brace = find_matching_brace(code, open_brace)
        body = code[open_brace + 1:close_brace]
        # Skip if clearly not in a suspending context
        if not is_in_suspending_context(code, start):
            continue
        called = {cm.group(1) for cm in CALL_NAME.finditer(body)}
        suspending_hits = sorted(called & suspend_names)
        if suspending_hits:
            line = code.count('\n', 0, start) + 1
            hits = ', '.join(suspending_hits[:3])
            violations.append((line, f'{path}:{line}: bare runCatching wraps suspending call(s): {hits}'))
    return violations


def self_test() -> None:
    sample_file = Path('feature/sample/src/commonMain/kotlin/SampleViewModel.kt')
    names = set(KNOWN_SUSPEND_CALLS) | {'fetchDetail', 'scheduleAndAwait'}
    bad_samples = [
        'suspend fun load() { runCatching { fetchDetail() } }',
        'suspend fun load() = runCatching { fetchDetail() }.getOrNull()',
        'fun trigger() { scope.launch { runCatching { scheduleAndAwait(r) } } }',
        'suspend fun load() { runCatching { withContext(Dispatchers.IO) { work() } } }',
    ]
    for sample in bad_samples:
        if not find_violations(sample_file, sample, names):
            raise SystemExit(f'self_test missed forbidden sample: {sample}')

    good_samples = [
        'suspend fun load() { suspendRunCatching { fetchDetail() } }',
        'suspend fun load() { runCatching { json.decodeFromString(raw) } }',
        'suspend fun load() { val rule = runCatching { requireRule() }.getOrNull() }',
        'fun schedule() { runCatching { workManager.enqueue(req) } }',
        'suspend fun load() { runCatching { list.add(item) } }',
        '// suspend fun load() { runCatching { fetchDetail() } }',
        'suspend fun a() { suspendRunCatching { fetchDetail() } }\nfun b() { runCatching { fetchDetail() } }',
        'suspend fun a() = 1; fun b() { runCatching { fetchDetail() } }',
        'fun a() { scope.launch { fetchDetail() } }\nfun b() { runCatching { fetchDetail() } }',
    ]
    for sample in good_samples:
        hits = find_violations(sample_file, sample, names)
        if hits:
            raise SystemExit(f'self_test rejected legitimate sample: {sample} -> {hits}')


def main() -> None:
    self_test()
    all_files = iter_all_main_kt_files(ROOT)
    suspend_names = collect_suspend_names(all_files)
    violations: list[str] = []
    for path in iter_checked_files(ROOT):
        text = path.read_text(encoding='utf-8')
        for _, message in find_violations(path, text, suspend_names):
            violations.append(message)
    if violations:
        raise SystemExit('\n'.join(violations))
    print(f'suspendRunCatching check passed ({len(iter_checked_files(ROOT))} files checked)')


if __name__ == '__main__':
    main()
