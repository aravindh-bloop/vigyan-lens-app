"""ADB-only Step 4 measurement. No model/network work and no synthetic hand input.

Captures actual SceneView SurfaceView presentation timestamps from SurfaceFlinger.
Not Compose vsync, ARCore update rate, or GPU execution time. Duplicate ring entries
are removed. Blank/unsupported latency output is reported, never replaced by vsync.
Run after manually placing beaker/enabling GPU; keep screen awake during capture.
"""
import argparse
import json
import pathlib
import re
import shlex
import statistics
import subprocess
import time


def summarize(values):
    if not values:
        return None
    values = sorted(values)
    return dict(count=len(values), mean=statistics.mean(values), minimum=values[0],
                p50=statistics.median(values), p95=values[int((len(values)-1)*.95)], maximum=values[-1])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--adb', required=True)
    parser.add_argument('--output', required=True)
    parser.add_argument('--seconds', type=int, default=300)
    args = parser.parse_args()
    folder = pathlib.Path(args.output)
    folder.mkdir(parents=True, exist_ok=True)

    def adb(*command):
        return subprocess.run([args.adb, *command], capture_output=True, text=True,
                              encoding='utf-8', errors='replace', timeout=20).stdout

    layers = adb('shell', 'dumpsys', 'SurfaceFlinger', '--list').splitlines()
    candidates = [x for x in layers if 'SurfaceView' in x and 'gallery' in x and '(BLAST)' in x]
    if not candidates:
        raise RuntimeError('No SceneView SurfaceView BLAST layer. Open AR and retry.\n' + '\n'.join(layers))
    layer = candidates[-1]
    (folder / 'layer.txt').write_text(layer, encoding='utf-8')
    adb('logcat', '-c')
    log = open(folder / 'logcat.txt', 'w', encoding='utf-8')
    process = subprocess.Popen([args.adb, 'logcat', '-v', 'monotonic'], stdout=log, stderr=log)
    presents = set()
    # Do not count the pre-existing latency ring as frames produced during this run.
    initial = adb('shell', 'dumpsys SurfaceFlinger --latency ' + shlex.quote(layer))
    baseline = max([int(row.split()[1]) for row in initial.splitlines()
                    if len(row.split()) == 3 and all(x.isdigit() for x in row.split())
                    and 0 < int(row.split()[1]) < 2**63-1], default=0)
    started = time.monotonic()
    windows = []
    try:
        while time.monotonic() - started < args.seconds:
            elapsed = time.monotonic() - started
            raw = adb('shell', 'dumpsys SurfaceFlinger --latency ' + shlex.quote(layer))
            (folder / 'surface-latency.txt').open('a', encoding='utf-8').write(f'\n# {elapsed:.3f}\n{raw}')
            new = []
            for row in raw.splitlines():
                fields = row.split()
                if len(fields) == 3 and all(x.isdigit() for x in fields):
                    timestamp = int(fields[1])  # actualPresentTime, not desired time
                    if baseline < timestamp < 2**63-1 and timestamp not in presents:
                        presents.add(timestamp)
                        new.append(timestamp)
            windows.append(dict(elapsed=elapsed, new_presents=len(new)))
            if len(windows) % 15 == 1:
                snapshot = '\n'.join([adb('shell', 'dumpsys', 'meminfo', 'com.google.aiedge.gallery'),
                                      adb('shell', 'dumpsys', 'thermalservice'),
                                      adb('shell', 'dumpsys', 'battery')])
                (folder / f'device-{int(elapsed):03}.txt').write_text(snapshot, encoding='utf-8')
            (folder / 'progress.json').write_text(json.dumps(dict(elapsed=elapsed, frames=len(presents))), encoding='utf-8')
            time.sleep(2)
    finally:
        process.terminate()
        process.wait(timeout=10)
        log.close()
    duration = time.monotonic() - started
    text = (folder / 'logcat.txt').read_text(encoding='utf-8', errors='replace')
    matches = re.findall(r'\[\s*([\d.]+)\].*?VigyanHands.*?hands=(\d+) latencyMs=([\d.]+) conversionMs=([\d.]+) hz=([\d.]+) skipped=(\d+)', text)
    # Android monotonic log format commonly omits brackets; support that too.
    if not matches:
        matches = re.findall(r'^\s*([\d.]+).*?VigyanHands.*?hands=(\d+) latencyMs=([\d.]+) conversionMs=([\d.]+) hz=([\d.]+) skipped=(\d+)', text, re.M)
    times = sorted(presents)
    intervals = [(b-a)/1e6 for a, b in zip(times, times[1:])]
    summary = dict(duration_seconds=duration, layer=layer, presentation_frames=len(times),
                   presented_fps=(len(times)-1)*1e9/(times[-1]-times[0]) if len(times)>1 else None,
                   presentation_interval_ms=summarize(intervals), poll_windows=windows,
                   inference_results=len(matches), hand_positive_results=sum(int(m[1])>0 for m in matches),
                   output_hz=len(matches)/duration,
                   task_callback_ms=summarize([float(m[2]) for m in matches]),
                   copy_conversion_ms=summarize([float(m[3]) for m in matches]),
                   errors=[line for line in text.splitlines() if any(x in line for x in
                           ['FATAL EXCEPTION', 'inference failed', 'CPU frame skipped', 'Overlay frame skipped', 'THERMAL_PAUSED'])])
    (folder / 'summary.json').write_text(json.dumps(summary, indent=2), encoding='utf-8')
    print(json.dumps({k:v for k,v in summary.items() if k!='poll_windows'}, indent=2))


if __name__ == '__main__':
    main()