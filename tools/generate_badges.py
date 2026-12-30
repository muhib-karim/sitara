#!/usr/bin/env python3
"""Generate self-hosted README badges (latest release + total downloads).

The badges are plain SVG files committed next to the README, so the homepage
never depends on a third-party badge service at render time. Run daily, on
release, or by hand; unchanged output is left alone so the workflow makes no
empty commits.

Usage:
    python3 tools/generate_badges.py [--repo owner/name] [--out-dir docs]
                                     [--label-color '#0B192E'] [--value-color '#38BDF8']
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

API = "https://api.github.com"
LABEL_W = 71
CHAR_W = 6.9
PAD = 18


def _luminance(hex_color: str) -> float:
    h = hex_color.lstrip("#")
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    if len(h) != 6:
        return 0.0
    rgb = [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    lin = [c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4 for c in rgb]
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2]


def _contrast_ink(bg_hex: str) -> str:
    return "#0E0F12" if _luminance(bg_hex) > 0.36 else "#F5F5F7"


def _measure_text(text: str) -> int:
    w = 0.0
    for ch in text:
        if ord(ch) > 127:
            w += 9.0
        elif ch in "MWmw@%&#":
            w += 8.4
        elif ch in "ilIj1.,:;|!' ":
            w += 4.2
        elif ch.isupper():
            w += 7.5
        else:
            w += 6.5
    return round(w)


_BADGE_ICONS = {
    "release": '<path d="M12 2.5 20.5 7.4v9.2L12 21.5 3.5 16.6V7.4L12 2.5Z" fill="none" stroke="#F6CA70" stroke-width="1.8" stroke-linejoin="round"/><path d="m7.5 9.8 4.5 2.6 4.5-2.6M12 12.4v5.1" fill="none" stroke="#F6CA70" stroke-width="1.6" stroke-linecap="round"/>',
    "CI": '<path d="M12 2.5 19.5 6v5.5c0 4.8-3.2 8.3-7.5 10-4.3-1.7-7.5-5.2-7.5-10V6L12 2.5Z" fill="none" stroke="#A1A6B3" stroke-width="1.8" stroke-linejoin="round"/><path d="m8.8 12.1 2.2 2.2 4.4-4.5" fill="none" stroke="#22C58B" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/>',
    "UX Agents": '<circle cx="12" cy="12" r="8.5" fill="none" stroke="#A1A6B3" stroke-width="1.8"/><path d="M8.8 12.2 11 14.4l4.5-4.7" fill="none" stroke="#F6CA70" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/>',
}


def _get(url: str, token: str = "") -> object:
    req = urllib.request.Request(url, headers={"Accept": "application/vnd.github+json"})
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=30) as resp:  # noqa: S310 - fixed host
        return json.loads(resp.read().decode("utf-8"))


def _latest_completed_run(repo: str, workflow_file: str, branch: str, token: str = "") -> dict:
    """Newest completed run of a workflow, so a status badge never reads 'running'."""
    try:
        data = _get(f"{API}/repos/{repo}/actions/workflows/{workflow_file}/runs?branch={branch}&per_page=5", token)
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError):
        return {}
    runs = [r for r in ((data or {}).get("workflow_runs") or []) if isinstance(r, dict)]
    for run in runs:
        if str(run.get("status") or "").lower() == "completed":
            return run
    return runs[0] if runs else {}


def _state(run: dict) -> str:
    conclusion = str(run.get("conclusion") or "").lower()
    if conclusion == "success":
        return "passing"
    if conclusion in ("failure", "timed_out", "action_required", "startup_failure"):
        return "failing"
    if conclusion in ("cancelled", "skipped", "neutral"):
        return "cancelled"
    return "unknown"


def collect(repo: str, token: str = "") -> dict:
    releases: list[dict] = []
    page = 1
    while page <= 10:
        batch = _get(f"{API}/repos/{repo}/releases?per_page=100&page={page}", token)
        if not isinstance(batch, list) or not batch:
            break
        releases.extend(batch)
        if len(batch) < 100:
            break
        page += 1
    published = [r for r in releases if not r.get("draft")]
    total = sum(int(a.get("download_count") or 0) for r in published for a in r.get("assets") or [])
    latest = next((r for r in published if not r.get("prerelease")), published[0] if published else None)
    info = _get(f"{API}/repos/{repo}", token)
    branch = (info or {}).get("default_branch") or "main"
    return {
        "repo": repo,
        "latest_tag": (latest or {}).get("tag_name") or "no release",
        "total_downloads": total,
        "published_releases": len(published),
        "ci_status": _state(_latest_completed_run(repo, "ci.yml", branch, token)),
        "ux_status": _state(_latest_completed_run(repo, "end-user-agents.yml", branch, token)),
    }



def _escape(text: str) -> str:
    return (text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace('"', "&quot;"))


def render_badge(
    label: str,
    value: str,
    label_color: str = "#131417",
    value_color: str = "#F6CA70",
    *,
    height: int = 28,
    icon_svg: str = "",
    value_text_color: str | None = None,
) -> str:
    icon_slot = 22 if icon_svg else 0
    label_w = max(LABEL_W if not icon_svg else 58, _measure_text(label) + PAD + icon_slot)
    value_w = max(44, _measure_text(value) + PAD)
    total = label_w + value_w
    label_tx = icon_slot + (label_w - icon_slot) / 2
    value_tx = label_w + value_w / 2
    cy = height / 2
    label_ink = _contrast_ink(label_color)
    val_ink = value_text_color or _contrast_ink(value_color)
    aria = _escape(f"{label}: {value}")
    icon_el = (
        f'<svg x="8" y="{(height - 15) / 2:.1f}" width="15" height="15" viewBox="0 0 24 24" aria-hidden="true">'
        f"{icon_svg}</svg>"
        if icon_svg
        else ""
    )
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{total}" height="{height}" viewBox="0 0 {total} {height}" role="img" aria-label="{aria}">\n'
        f'  <title>{aria}</title>\n'
        f'  <clipPath id="r"><rect width="{total}" height="{height}" rx="5" fill="#fff"/></clipPath>\n'
        f'  <g clip-path="url(#r)">'
        f'<rect width="{label_w}" height="{height}" fill="{label_color}"/>'
        f'<rect x="{label_w}" width="{value_w}" height="{height}" fill="{value_color}"/>'
        f'</g>\n'
        f'  <rect x="0.5" y="0.5" width="{total - 1}" height="{height - 1}" rx="4.5" fill="none" stroke="#2B2E36" stroke-width="1"/>\n'
        f'  {icon_el}\n'
        f'  <g text-anchor="middle" dominant-baseline="central" font-family="Noto Sans, Inter, DejaVu Sans, sans-serif" font-size="11.5">\n'
        f'    <text x="{label_tx:.1f}" y="{cy:.1f}" fill="{label_ink}" font-weight="600">{_escape(label)}</text>\n'
        f'    <text x="{value_tx:.1f}" y="{cy:.1f}" fill="{val_ink}" font-weight="700">{_escape(value)}</text>\n'
        f'  </g>\n'
        f'</svg>\n'
    )


def render_badges(metrics: dict, label_color: str = "#131417", value_color: str = "#F6CA70") -> dict[str, str]:
    status_color = {"passing": "#15803D", "failing": "#DC2626", "cancelled": "#475569", "unknown": "#475569"}
    ci_state = str(metrics.get("ci_status") or "unknown")
    ux_state = str(metrics.get("ux_status") or "unknown")
    return {
        "badge-release.svg": render_badge(
            "release", str(metrics["latest_tag"]), "#131417", value_color, icon_svg=_BADGE_ICONS["release"]
        ),
        "badge-ci.svg": render_badge(
            "CI", ci_state, "#131417", status_color.get(ci_state, "#475569"), icon_svg=_BADGE_ICONS["CI"]
        ),
        "badge-ux-agents.svg": render_badge(
            "UX Agents", ux_state, "#131417", status_color.get(ux_state, "#475569"), icon_svg=_BADGE_ICONS["UX Agents"]
        ),
    }


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Generate self-hosted README badges.")
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""), help="owner/name")
    ap.add_argument("--out-dir", default="docs")
    ap.add_argument("--label-color", default="#131417")
    ap.add_argument("--value-color", default="#F6CA70")
    ap.add_argument("--metrics-json", default="", help="use a saved metrics file instead of the API")
    args = ap.parse_args(argv)

    if args.metrics_json:
        metrics = json.loads(Path(args.metrics_json).read_text(encoding="utf-8"))
    else:
        if not args.repo or "/" not in args.repo:
            print("error: --repo owner/name (or GITHUB_REPOSITORY) is required", file=sys.stderr)
            return 2
        token = os.environ.get("GITHUB_TOKEN", "")
        try:
            metrics = collect(args.repo, token)
        except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as exc:
            print(f"error: GitHub API request failed: {exc}", file=sys.stderr)
            return 1

    out = Path(args.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    changed = []
    for name, svg in render_badges(metrics, args.label_color, args.value_color).items():
        path = out / name
        if path.exists() and path.read_text(encoding="utf-8") == svg:
            continue
        path.write_text(svg, encoding="utf-8", newline="\n")
        changed.append(name)
    print(f"release={metrics['latest_tag']} downloads={metrics['total_downloads']}")
    print("updated: " + (", ".join(changed) if changed else "nothing (already current)"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
