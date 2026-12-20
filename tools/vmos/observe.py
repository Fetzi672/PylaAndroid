"""Reduce a single Pyla process logcat -v time stream to local JSONL; no ADB actions.

Use --pid and -T with a fresh device timestamp and PylaDiag:D PylaTiming:I
AndroidRuntime:E '*:S'. Keep the evidence file in a private run directory.
Diagnostic events may be sampled; these are observations, NOT round counts.
"""
import json
import re
import sys


EVENT = re.compile(r'D/PylaDiag\(\s*\d+\): (\d+)\|(\d+)\|[A-Z]\|([a-z_]+(?:\.[a-z_]+)+) (.*)')
METRIC = re.compile(r'I/PylaTiming\(\s*\d+\): timing\.([a-z_]+) (.*)')
FIELDS = {'state', 'phase', 'reason', 'verified', 'dispatch', 'strokes', 'accepted',
          'role', 'requested', 'effective', 'threads', 'ability', 'ready', 'visual',
          'n', 'n_total', 'n_sample', 'p50', 'p95', 'max', 'size', 'attack', 'op'}


def reduce_line(line):
    stamp = re.match(r'\d\d-\d\d (\d\d:\d\d:\d\d\.\d{3}) ', line)
    if not stamp:
        return None
    row = {'time': stamp[1]}
    event = EVENT.search(line)
    metric = METRIC.search(line)
    if event:
        serial, elapsed, kind, body = event.groups()
        if not kind.startswith(('input.', 'state.', 'engine.', 'stage.', 'gameplay.', 'failure.',
                                'capture.', 'combat.', 'attack.', 'navigation.')):
            return None
        row.update(id=int(serial), ms=int(elapsed), kind=kind)
        if kind == 'state.transition':
            pair = re.match(r'(<none>|[a-z_]+) -> ([a-z_]+)\b', body)
            if pair:
                row.update(previous=pair[1], current=pair[2])
    elif metric:
        key, body = metric.groups()
        row.update(kind='timing.' + key)
        if key == 'interruptions':
            row['counts'] = {k: int(v) for k, v in re.findall(r'\b([A-Z_]+)=(\d+)\b', body)}
    elif 'E/AndroidRuntime' in line and 'FATAL EXCEPTION' in line:
        return dict(row, kind='fatal')
    else:
        return None
    for k, v in re.findall(r'\b([a-z0-9_]+)=([\w-]{1,48})(?= |$)', body.strip(), re.ASCII):
        if k in FIELDS:
            row[k] = v
    return row


if __name__ == '__main__':
    for raw in sys.stdin:
        record = reduce_line(raw)
        if record:
            print(json.dumps(record, separators=(',', ':')), flush=True)
