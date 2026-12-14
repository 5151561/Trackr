"""Render saved motion-probe logs as a Markdown table. No device required."""
import argparse
from pathlib import Path
from statistics import median


def rows(path):
    found = False
    for line in path.read_text(encoding="utf-8").splitlines():
        if "motion=" not in line:
            continue
        scenario, *fields = line.split("motion=", 1)[1].split()
        data = dict(field.split("=", 1) for field in fields)
        frames = int(data["frames"])
        forward = list(map(int, data["forwardMs"].split(",")))
        back = list(map(int, data["backMs"].split(",")))
        if frames <= 0 or len(forward) != len(back):
            raise ValueError(f"{path}: invalid sample for {scenario}")
        found = True
        yield (
            f"| {path.stem} | {scenario} | {len(forward)} | {frames} | "
            f"{int(data['jank']) / frames:.2%} | {data['slowUI']} | "
            f"{data['p95']} / {data['p99']} | {median(forward):g} / {median(back):g} |"
        )
    if not found:
        raise ValueError(f"{path}: no motion samples")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("logs", type=Path, nargs="+")
    args = parser.parse_args()
    try:
        results = [row for path in args.logs for row in rows(path)]
    except (OSError, ValueError, KeyError) as error:
        parser.error(str(error))
    print("| 版本 | 场景 | 轮数 | 帧数 | 卡顿率 | 慢 UI 帧 | 帧 P95 / P99 (ms) | 正向 / 返回中位数 (ms) |")
    print("|---|---|---:|---:|---:|---:|---:|---:|")
    print(*results, sep="\n")


if __name__ == "__main__":
    main()
