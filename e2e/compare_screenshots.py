"""Automated side-by-side comparison gallery & pixel/perceptual diff reporter.

Pairs every `swift-ios-ref/<step-id>.png` next to `kmp-ios/<step-id>.png` (and
optional `kmp-android/<step-id>.png`), renders labeled side-by-side composites
plus a visual diff heatmap, and emits `comparison-summary.json` and
`comparison-report.md` sorted from highest visual divergence to lowest.

Usage:
  python3 -m e2e.compare_screenshots \
      --swift /path/to/swift-ios-ref/screenshots \
      --kmp-ios /path/to/kmp-ios/screenshots \
      --kmp-android /path/to/kmp-android/screenshots \
      --out /path/to/comparison-out
"""
import argparse
import json
import math
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageStat


def _normalize_size(img: Image.Image, target_h: int) -> Image.Image:
    rgb = img.convert("RGB")
    if rgb.height == target_h:
        return rgb
    new_w = max(1, round(rgb.width * (target_h / rgb.height)))
    return rgb.resize((new_w, target_h), Image.Resampling.LANCZOS)


def _compute_metrics(a: Image.Image, b: Image.Image) -> tuple[dict, Image.Image]:
    """Compute normalized RMSE, mean absolute diff (0..1), and amplified diff heatmap."""
    # Align dimensions for pixel comparison
    w = min(a.width, b.width)
    h = min(a.height, b.height)
    a_cmp = a.resize((w, h), Image.Resampling.LANCZOS)
    b_cmp = b.resize((w, h), Image.Resampling.LANCZOS)

    diff = ImageChops.difference(a_cmp, b_cmp)
    stat = ImageStat.Stat(diff)
    mean_abs = sum(stat.mean) / (3.0 * 255.0)
    rms = math.sqrt(sum(r * r for r in stat.rms) / 3.0) / 255.0

    # Downsampled structural-layout correlation (64x128 grayscale) for perceptual similarity
    ga = list(a_cmp.convert("L").resize((64, 128), Image.Resampling.BILINEAR).getdata())
    gb = list(b_cmp.convert("L").resize((64, 128), Image.Resampling.BILINEAR).getdata())
    ma = sum(ga) / len(ga)
    mb = sum(gb) / len(gb)
    va = sum((x - ma) ** 2 for x in ga) / len(ga)
    vb = sum((x - mb) ** 2 for x in gb) / len(gb)
    cov = sum((x - ma) * (y - mb) for x, y in zip(ga, gb)) / len(ga)
    c1 = (0.01 * 255) ** 2
    c2 = (0.03 * 255) ** 2
    ssim_proxy = ((2 * ma * mb + c1) * (2 * cov + c2)) / (
        (ma * ma + mb * mb + c1) * (va + vb + c2)
    )

    # Amplified visual heatmap (red highlights differences)
    heat = diff.point(lambda p: min(255, int(p * 3.0)))
    return (
        {
            "mean_abs_diff": round(mean_abs, 4),
            "nrmse": round(rms, 4),
            "ssim_proxy": round(ssim_proxy, 4),
            "swift_size": [a.width, a.height],
            "kmp_ios_size": [b.width, b.height],
        },
        heat,
    )


def _render_composite(panels: list[tuple[str, Image.Image]], out_path: Path) -> None:
    header_h = 44
    gap = 12
    total_w = sum(p.width for _, p in panels) + gap * (len(panels) + 1)
    max_h = max(p.height for _, p in panels)
    canvas = Image.new("RGB", (total_w, max_h + header_h + gap), (18, 18, 22))
    draw = ImageDraw.Draw(canvas)
    x = gap
    for title, img in panels:
        draw.text((x + 8, 12), title, fill=(240, 240, 245))
        canvas.paste(img, (x, header_h))
        x += img.width + gap
    out_path.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(out_path, format="PNG", optimize=True)


def compare_directories(
    swift_dir: Path,
    kmp_ios_dir: Path,
    out_dir: Path,
    kmp_android_dir: Path | None = None,
    target_height: int = 900,
) -> dict:
    out_dir.mkdir(parents=True, exist_ok=True)
    swift_files = {p.stem: p for p in sorted(swift_dir.glob("*.png"))} if swift_dir.is_dir() else {}
    kmp_ios_files = {p.stem: p for p in sorted(kmp_ios_dir.glob("*.png"))} if kmp_ios_dir.is_dir() else {}
    kmp_android_files = (
        {p.stem: p for p in sorted(kmp_android_dir.glob("*.png"))}
        if kmp_android_dir and kmp_android_dir.is_dir()
        else {}
    )

    all_steps = sorted(set(swift_files) | set(kmp_ios_files) | set(kmp_android_files))
    entries: list[dict] = []

    for step in all_steps:
        sp = swift_files.get(step)
        kp = kmp_ios_files.get(step)
        ap = kmp_android_files.get(step)
        panels: list[tuple[str, Image.Image]] = []
        metrics: dict | None = None
        heat: Image.Image | None = None

        s_img = _normalize_size(Image.open(sp), target_height) if sp else None
        k_img = _normalize_size(Image.open(kp), target_height) if kp else None
        a_img = _normalize_size(Image.open(ap), target_height) if ap else None

        if s_img:
            panels.append((f"Swift Ref ({step})", s_img))
        if k_img:
            panels.append((f"KMP iOS ({step})", k_img))
        if s_img and k_img:
            metrics, heat = _compute_metrics(s_img, k_img)
            panels.append((f"Diff x3 (SSIM={metrics['ssim_proxy']:.2f})", heat))
        if a_img:
            panels.append((f"KMP Android ({step})", a_img))

        comp_path = out_dir / f"{step}-compare.png"
        if panels:
            _render_composite(panels, comp_path)

        entries.append(
            {
                "step": step,
                "has_swift": bool(sp),
                "has_kmp_ios": bool(kp),
                "has_kmp_android": bool(ap),
                "composite": str(comp_path) if panels else None,
                "metrics": metrics,
            }
        )

    paired = [e for e in entries if e["metrics"]]
    paired.sort(key=lambda e: e["metrics"]["ssim_proxy"])
    avg_ssim = round(sum(e["metrics"]["ssim_proxy"] for e in paired) / len(paired), 4) if paired else 0.0
    avg_nrmse = round(sum(e["metrics"]["nrmse"] for e in paired) / len(paired), 4) if paired else 0.0

    summary = {
        "total_steps": len(all_steps),
        "paired_ios_count": len(paired),
        "missing_in_kmp_ios": [e["step"] for e in entries if e["has_swift"] and not e["has_kmp_ios"]],
        "missing_in_swift": [e["step"] for e in entries if e["has_kmp_ios"] and not e["has_swift"]],
        "avg_ssim_proxy": avg_ssim,
        "avg_nrmse": avg_nrmse,
        "steps": entries,
    }
    (out_dir / "comparison-summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")

    lines = [
        "# ONVO Live Side-by-Side Comparison (Swift iOS Ref vs. KMP iOS vs. KMP Android)",
        "",
        f"- **Total captured steps:** {len(all_steps)}",
        f"- **Paired Swift vs KMP iOS screens:** {len(paired)}",
        f"- **Average structural similarity (SSIM proxy):** {avg_ssim:.4f}",
        f"- **Average normalized RMSE:** {avg_nrmse:.4f}",
        "",
        "| Step | Swift | KMP iOS | KMP Android | SSIM Proxy | NRMSE | Mean Abs Diff |",
        "|---|---:|---:|---:|---:|---:|---:|",
    ]
    for e in sorted(entries, key=lambda x: (x["metrics"]["ssim_proxy"] if x["metrics"] else -1.0)):
        m = e["metrics"] or {}
        lines.append(
            f"| `{e['step']}` | {'yes' if e['has_swift'] else 'no'} | "
            f"{'yes' if e['has_kmp_ios'] else 'no'} | {'yes' if e['has_kmp_android'] else 'no'} | "
            f"{m.get('ssim_proxy', '-')} | {m.get('nrmse', '-')} | {m.get('mean_abs_diff', '-')} |"
        )
    (out_dir / "comparison-report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    return summary


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--swift", required=True, type=Path)
    ap.add_argument("--kmp-ios", required=True, type=Path)
    ap.add_argument("--kmp-android", default=None, type=Path)
    ap.add_argument("--out", required=True, type=Path)
    args = ap.parse_args()
    summary = compare_directories(args.swift, args.kmp_ios, args.out, args.kmp_android)
    print(json.dumps({k: v for k, v in summary.items() if k != "steps"}, indent=2))


if __name__ == "__main__":
    main()
