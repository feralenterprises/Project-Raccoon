"""Add counters to a disposable copy of the existing RuneLite bank test double."""
import pathlib
import sys

source, snippet, output = map(pathlib.Path, sys.argv[1:])
body = source.read_text()
edits = {
    'static final class Profiles extends ConfigManager {':
        'static final class Profiles extends ConfigManager {\n\t\tint perfReads, perfWrites;',
    'return current().get(group + "." + key);': 'perfReads++; return current().get(group + "." + key);',
    'current().put(group + "." + key, value);': 'perfWrites++; current().put(group + "." + key, value);',
    'current().remove(group + "." + key);': 'perfWrites++; current().remove(group + "." + key);',
    'static final class FakeClient implements Client {':
        'static final class FakeClient implements Client {\n\t\tint perfWidgets;',
    'Widget widget = widgets.get(id);': 'perfWidgets++; Widget widget = widgets.get(id);',
}
for original, replacement in edits.items():
    if body.count(original) != 1:
        raise ValueError(original)
    body = body.replace(original, replacement)
prefix, final_brace = body.rsplit('}', 1)
output.write_text(prefix + snippet.read_text() + '}\n' + final_brace)
