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
CHAR_W = 6.6
PAD = 12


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


def compact(value: int) -> str:
    if value >= 1_000_000:
        return f"{value / 1_000_000:.1f}M"
    if value >= 10_000:
        return f"{value / 1_000:.1f}k"
    return f"{value:,}"


def _escape(text: str) -> str:
    return (text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace('"', "&quot;"))


def render_badge(label: str, value: str, label_color: str, value_color: str) -> str:
    value_w = round(len(value) * CHAR_W) + PAD
    total = LABEL_W + value_w
    label_x = LABEL_W / 2
    value_x = LABEL_W + value_w / 2
    aria = _escape(f"{label}: {value}")
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{total}" height="20" role="img" aria-label="{aria}">\n'
        f'  <title>{aria}</title>\n'
        '  <linearGradient id="s" x2="0" y2="100%"><stop offset="0" stop-color="#bbb" stop-opacity=".1"/>'
        '<stop offset="1" stop-opacity=".1"/></linearGradient>\n'
        f'  <clipPath id="r"><rect width="{total}" height="20" rx="3" fill="#fff"/></clipPath>\n'
        f'  <g clip-path="url(#r)"><rect width="{LABEL_W}" height="20" fill="{label_color}"/>'
        f'<rect x="{LABEL_W}" width="{value_w}" height="20" fill="{value_color}"/>'
        f'<rect width="{total}" height="20" fill="url(#s)"/></g>\n'
        '  <g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" font-size="11">\n'
        f'    <text x="{label_x:g}" y="14">{_escape(label)}</text>\n'
        f'    <text x="{value_x:g}" y="14">{_escape(value)}</text>\n'
        '  </g>\n'
        '</svg>\n'
    )


def render_badges(metrics: dict, label_color: str = "#0B192E", value_color: str = "#38BDF8") -> dict[str, str]:
    status_color = {"passing": "#22C58B", "failing": "#EF4444", "cancelled": "#94A3B8", "unknown": "#94A3B8"}
    return {
        "badge-release.svg": render_badge("release", str(metrics["latest_tag"]), label_color, value_color),
        "badge-downloads.svg": render_badge("Downloads", compact(int(metrics["total_downloads"])), label_color, value_color),
        "badge-ci.svg": render_badge("CI", str(metrics.get("ci_status") or "unknown"), label_color, status_color.get(metrics.get("ci_status"), "#94A3B8")),
        "badge-ux-agents.svg": render_badge("UX Agents", str(metrics.get("ux_status") or "unknown"), label_color, status_color.get(metrics.get("ux_status"), "#94A3B8")),
    }


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Generate self-hosted README badges.")
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", ""), help="owner/name")
    ap.add_argument("--out-dir", default="docs")
    ap.add_argument("--label-color", default="#0B192E")
    ap.add_argument("--value-color", default="#38BDF8")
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
