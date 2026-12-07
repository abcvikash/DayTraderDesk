"""
Android Chaquopy Bridge for Jakeschincariol/day-trader-skill (Pinned Commit: 3d0f4ef).

Runs all 11 standard-library Python modules inside Android's private sandboxed filesDir,
eliminating shell-injection / prompt-injection vectors while preserving the exact
file-mediated JSON state bus (`trader/*.json`).
"""

import contextlib
import datetime
import hashlib
import io
import json
import os
import runpy
import shlex
import sys
import threading
import traceback
import urllib.error
import urllib.request
from pathlib import Path
from zoneinfo import ZoneInfo

_EXEC_LOCK = threading.Lock()
PINNED_COMMIT = "3d0f4ef"
NY_TZ = ZoneInfo("America/New_York")

SKILL_REGISTRY = {
    "scanner": ("trader-scanner", "scan.py"),
    "news": ("trader-news", "news.py"),
    "entry": ("trader-entry", "entry.py"),
    "exit": ("trader-exit", "exit.py"),
    "timemachine": ("trader-timemachine", "timemachine.py"),
    "budget": ("trader-budget", "size.py"),
    "risk": ("trader-risk", "check.py"),
    "broker": ("trader-broker", "ticket.py"),
    "alerts": ("trader-alerts", "alerts.py"),
    "analyst": ("trader-analyst", "facts.py"),
    "pelosi": ("trader-pelosi", "ptr.py"),
}

DEFAULT_CONFIG = {
    "budget": 5000.0,
    "cash_buffer_pct": 10.0,
    "max_loss_per_trade_usd": 50.0,
    "max_position_pct": 25.0,
    "min_order_usd": 100.0,
    "max_order_usd": 1500.0,
    "min_reward_risk": 1.5,
    "require_stop": True,
    "no_entries_before": "09:45",
    "no_entries_after": "15:30",
    "pdt_guard": True,
    "paper": True,
    "blocked_symbols": [],
    "sec_user_agent": "DayTraderDeskAndroid/1.0 (alias@example.com)"
}

DEFAULT_PORTFOLIO = {
    "cash": 5000.0,
    "equity": 5000.0,
    "day_trades_last_5_days": 0,
    "positions": [],
    "trades_today": []
}


def _skill_bundle_root() -> Path:
    return Path(__file__).resolve().parent / "day_trader_skill"


def _is_bundle_installed() -> bool:
    bundle = _skill_bundle_root()
    return (bundle / "trader-scanner" / "scan.py").exists()


def init_workspace(workspace_root: str) -> str:
    """Initializes private Android sandboxed trader/ state directory and default JSON files."""
    root = Path(workspace_root)
    trader_dir = root / "trader"
    trader_dir.mkdir(parents=True, exist_ok=True)

    cfg_path = trader_dir / "config.json"
    if not cfg_path.exists():
        cfg_path.write_text(json.dumps(DEFAULT_CONFIG, indent=2), encoding="utf-8")

    port_path = trader_dir / "portfolio.json"
    if not port_path.exists():
        port_path.write_text(json.dumps(DEFAULT_PORTFOLIO, indent=2), encoding="utf-8")

    wl_path = trader_dir / "watchlist.json"
    if not wl_path.exists():
        wl_path.write_text(json.dumps({
            "updated_at": datetime.datetime.now(NY_TZ).isoformat(),
            "symbols": ["TSLA", "NVDA", "AAPL", "MSFT", "AMD"]
        }, indent=2), encoding="utf-8")

    return json.dumps({
        "ok": True,
        "workspace": str(root),
        "bundle_installed": _is_bundle_installed(),
        "pinned_commit": PINNED_COMMIT
    })


def get_market_clocks() -> str:
    """Returns dual-timezone status (New York Market ET + Local Android Device Time)."""
    now_utc = datetime.datetime.now(datetime.timezone.utc)
    now_ny = now_utc.astimezone(NY_TZ)
    now_local = now_utc.astimezone()

    weekday = now_ny.weekday() < 5
    minutes = now_ny.hour * 60 + now_ny.minute
    rth_open = 9 * 60 + 30
    rth_close = 16 * 60
    flatten_mark = 15 * 60 + 55

    if not weekday:
        phase = "WEEKEND (CLOSED)"
    elif minutes < rth_open:
        phase = "PRE-MARKET"
    elif minutes < flatten_mark:
        phase = "REGULAR SESSION (OPEN)"
    elif minutes < rth_close:
        phase = "FLATTEN WINDOW (3:55 PM ET)"
    else:
        phase = "AFTER-HOURS / CLOSED"

    return json.dumps({
        "ny_time": now_ny.strftime("%a %b %d, %I:%M:%S %p %Z"),
        "ny_date": now_ny.strftime("%Y-%m-%d"),
        "local_time": now_local.strftime("%a %b %d, %I:%M:%S %p %Z"),
        "phase": phase,
        "is_rth": weekday and (rth_open <= minutes < rth_close)
    })


def list_workspace_files(workspace_root: str) -> str:
    """Reads all JSON artifacts in trader/ for the tablet/mobile live inspector."""
    trader_dir = Path(workspace_root) / "trader"
    trader_dir.mkdir(parents=True, exist_ok=True)
    files = {}
    for p in sorted(trader_dir.glob("*")):
        if p.is_file() and p.stat().st_size < 256_000:
            try:
                files[p.name] = p.read_text(encoding="utf-8")
            except Exception as exc:
                files[p.name] = f"<error reading {p.name}: {exc}>"
    return json.dumps({
        "files": files,
        "gate": json.loads(compute_risk_gate_status(workspace_root))
    })


def save_workspace_file(workspace_root: str, filename: str, content: str) -> str:
    """Validates JSON syntax and writes user edits to trader/<filename>."""
    safe_name = os.path.basename(filename)
    if not safe_name.endswith(".json"):
        return json.dumps({"ok": False, "error": "Only .json workspace files may be edited."})
    try:
        parsed = json.loads(content)
    except Exception as exc:
        return json.dumps({"ok": False, "error": f"Invalid JSON: {exc}"})

    target = Path(workspace_root) / "trader" / safe_name
    target.write_text(json.dumps(parsed, indent=2), encoding="utf-8")
    return json.dumps({"ok": True, "saved": safe_name})


def compute_risk_gate_status(workspace_root: str) -> str:
    """
    Computes session-bound SHA-256 fingerprint over orders.json + plan.json + NY trading date.
    Fixes upstream Issue #14 by expiring any risk PASS automatically outside today's NY session!
    """
    trader_dir = Path(workspace_root) / "trader"
    orders_path = trader_dir / "orders.json"
    plan_path = trader_dir / "plan.json"
    gate_path = trader_dir / "android_risk_gate.json"

    ny_now = datetime.datetime.now(NY_TZ)
    ny_today = ny_now.strftime("%Y-%m-%d")
    minutes = ny_now.hour * 60 + ny_now.minute
    market_closed = (ny_now.weekday() >= 5) or (minutes >= 16 * 60)

    if not orders_path.exists():
        return json.dumps({
            "passed": False,
            "fingerprint": None,
            "reason": "No proposed order (run Budget Sizer first)."
        })

    orders_bytes = orders_path.read_bytes()
    plan_bytes = plan_path.read_bytes() if plan_path.exists() else b""
    digest = hashlib.sha256(orders_bytes + b"|" + plan_bytes + b"|" + ny_today.encode()).hexdigest()[:16]

    if not gate_path.exists():
        return json.dumps({
            "passed": False,
            "fingerprint": digest,
            "reason": "Risk Check has not been run on current order."
        })

    try:
        gate = json.loads(gate_path.read_text(encoding="utf-8"))
    except Exception:
        return json.dumps({"passed": False, "fingerprint": digest, "reason": "Corrupt risk gate file."})

    if gate.get("ny_date") != ny_today:
        return json.dumps({
            "passed": False,
            "fingerprint": digest,
            "reason": "Stale risk PASS from a prior session date."
        })
    if market_closed:
        return json.dumps({
            "passed": False,
            "fingerprint": digest,
            "reason": "Market session closed (past 4:00 PM ET); risk PASS expired."
        })
    if gate.get("fingerprint") != digest or not gate.get("passed"):
        return json.dumps({
            "passed": False,
            "fingerprint": digest,
            "reason": "Order or plan changed since last Risk Check PASS."
        })

    return json.dumps({
        "passed": True,
        "fingerprint": digest,
        "checked_at": gate.get("checked_at"),
        "reason": "READY — Verified SHA-256 order fingerprint for today's session."
    })


def run_skill(workspace_root: str, skill_key: str, args_line: str = "") -> str:
    """
    Executes an upstream day-trader-skill Python CLI script inside workspace_root
    with captured stdout/stderr, sys.argv isolation, and SEC_USER_AGENT header configuration.
    """
    if skill_key not in SKILL_REGISTRY:
        return json.dumps({"ok": False, "exit_code": 2, "stdout": "", "stderr": f"Unknown skill: {skill_key}"})

    folder, script_name = SKILL_REGISTRY[skill_key]
    script_path = _skill_bundle_root() / folder / script_name
    root = Path(workspace_root)
    init_workspace(workspace_root)

    cfg_path = root / "trader" / "config.json"
    try:
        cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
        if cfg.get("sec_user_agent"):
            os.environ["SEC_USER_AGENT"] = str(cfg["sec_user_agent"])
    except Exception:
        pass

    argv = [str(script_path)] + shlex.split(args_line or "")

    if not script_path.exists():
        return _run_fallback_preview(root, skill_key, argv[1:])

    with _EXEC_LOCK:
        old_cwd = os.getcwd()
        old_argv = sys.argv[:]
        old_path = sys.path[:]
        out_buf = io.StringIO()
        err_buf = io.StringIO()
        exit_code = 0

        try:
            os.chdir(root)
            sys.argv = argv
            sys.path.insert(0, str(script_path.parent))
            with contextlib.redirect_stdout(out_buf), contextlib.redirect_stderr(err_buf):
                try:
                    runpy.run_path(str(script_path), run_name="__main__")
                except SystemExit as se:
                    if se.code is None:
                        exit_code = 0
                    elif isinstance(se.code, int):
                        exit_code = se.code
                    else:
                        exit_code = 1
                        err_buf.write(f"{se.code}\n")
        except Exception:
            exit_code = 1
            err_buf.write(traceback.format_exc())
        finally:
            os.chdir(old_cwd)
            sys.argv = old_argv
            sys.path = old_path

    if skill_key == "risk":
        _record_risk_verdict(root, passed=(exit_code == 0))

    return json.dumps({
        "ok": exit_code == 0,
        "exit_code": exit_code,
        "command": f"python3 {folder}/{script_name} {args_line}".strip(),
        "stdout": out_buf.getvalue(),
        "stderr": err_buf.getvalue(),
        "gate": json.loads(compute_risk_gate_status(workspace_root))
    })


def _record_risk_verdict(root: Path, passed: bool) -> None:
    trader_dir = root / "trader"
    orders_path = trader_dir / "orders.json"
    plan_path = trader_dir / "plan.json"
    if not orders_path.exists():
        return
    ny_now = datetime.datetime.now(NY_TZ)
    ny_today = ny_now.strftime("%Y-%m-%d")
    digest = hashlib.sha256(
        orders_path.read_bytes()
        + b"|"
        + (plan_path.read_bytes() if plan_path.exists() else b"")
        + b"|"
        + ny_today.encode()
    ).hexdigest()[:16]

    (trader_dir / "android_risk_gate.json").write_text(json.dumps({
        "passed": passed,
        "fingerprint": digest,
        "ny_date": ny_today,
        "checked_at": ny_now.strftime("%I:%M:%S %p %Z")
    }, indent=2), encoding="utf-8")


def _run_fallback_preview(root: Path, skill_key: str, args: list) -> str:
    """
    Provides live Yahoo quote lookup & deterministic fallback notice if opened before
    running `./scripts/fetch_pinned_skills.sh`.
    """
    trader_dir = root / "trader"
    ny_now = datetime.datetime.now(NY_TZ)
    banner = (
        f"[Notice] Upstream scripts not yet synced into app/src/main/python/day_trader_skill/.\n"
        f"Run `./scripts/fetch_pinned_skills.sh` (pins commit {PINNED_COMMIT}) or build via the included "
        f"GitHub Actions workflow to bundle all 11 upstream scripts.\n\n"
    )

    if skill_key == "alerts" and len(args) >= 2 and args[0] == "quote":
        symbol = args[1].upper()
        url = f"https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?interval=5m&range=1d"
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                payload = json.loads(resp.read().decode("utf-8"))
            meta = payload["chart"]["result"][0]["meta"]
            price = float(meta["regularMarketPrice"])
            prev = float(meta.get("chartPreviousClose") or meta.get("previousClose") or price)
            chg_pct = ((price - prev) / prev * 100.0) if prev else 0.0
            if "--write" in args:
                prices_path = trader_dir / "prices.json"
                prices = json.loads(prices_path.read_text(encoding="utf-8")) if prices_path.exists() else {}
                prices[symbol] = {"price": price, "updated_at": ny_now.isoformat()}
                prices_path.write_text(json.dumps(prices, indent=2), encoding="utf-8")
            return json.dumps({
                "ok": True,
                "exit_code": 0,
                "command": f"alerts.py {' '.join(args)}",
                "stdout": banner + f"{symbol}: ${price:.2f} ({chg_pct:+.2f}% vs prior close ${prev:.2f})",
                "stderr": "",
                "gate": json.loads(compute_risk_gate_status(str(root)))
            })
        except Exception as exc:
            return json.dumps({
                "ok": False,
                "exit_code": 1,
                "command": f"alerts.py {' '.join(args)}",
                "stdout": banner,
                "stderr": f"Live quote fetch failed: {exc}",
                "gate": json.loads(compute_risk_gate_status(str(root)))
            })

    return json.dumps({
        "ok": False,
        "exit_code": 1,
        "command": f"{skill_key} {' '.join(args)}",
        "stdout": banner,
        "stderr": "Bundle missing: run ./scripts/fetch_pinned_skills.sh before building APK.",
        "gate": json.loads(compute_risk_gate_status(str(root)))
    })


def submit_alpaca_order(
    workspace_root: str,
    api_key: str,
    api_secret: str,
    paper_only: bool,
    expected_fingerprint: str,
    user_confirmation_text: str
) -> str:
    """
    Three-Lock Human-Confirmed Broker Execution:
      Lock 1: Valid today-only SHA-256 Risk Gate PASS matching expected_fingerprint.
      Lock 2: Paper-trading endpoint enforced unless explicitly unlocked.
      Lock 3: Exact human confirmation string 'YES' required per single ticket.
    """
    if user_confirmation_text.strip() != "YES":
        return json.dumps({"ok": False, "error": "Lock 3 blocked: You must type exact 'YES' to transmit."})

    gate = json.loads(compute_risk_gate_status(workspace_root))
    if not gate.get("passed") or gate.get("fingerprint") != expected_fingerprint:
        return json.dumps({
            "ok": False,
            "error": f"Lock 1 blocked: Risk gate invalid ({gate.get('reason')})."
        })

    if not api_key or not api_secret:
        return json.dumps({"ok": False, "error": "Missing Alpaca API credentials in Android Keystore."})

    orders_path = Path(workspace_root) / "trader" / "orders.json"
    raw_orders = json.loads(orders_path.read_text(encoding="utf-8"))
    order = raw_orders[0] if isinstance(raw_orders, list) else raw_orders.get("orders", [raw_orders])[0]

    base_url = "https://paper-api.alpaca.markets" if paper_only else "https://api.alpaca.markets"
    req = urllib.request.Request(
        f"{base_url}/v2/orders",
        data=json.dumps(order).encode("utf-8"),
        method="POST",
        headers={
            "APCA-API-KEY-ID": api_key,
            "APCA-API-SECRET-KEY": api_secret,
            "Content-Type": "application/json",
            "User-Agent": "DayTraderDeskAndroid/1.0"
        }
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            body = json.loads(resp.read().decode("utf-8"))
        gate_file = Path(workspace_root) / "trader" / "android_risk_gate.json"
        if gate_file.exists():
            gate_file.unlink()
        return json.dumps({
            "ok": True,
            "broker_mode": "PAPER" if paper_only else "LIVE",
            "order_id": body.get("id"),
            "status": body.get("status"),
            "symbol": body.get("symbol"),
            "qty": body.get("qty")
        })
    except urllib.error.HTTPError as he:
        detail = he.read().decode("utf-8", errors="replace")
        return json.dumps({"ok": False, "error": f"Alpaca HTTP {he.code}: {detail}"})
    except Exception as exc:
        return json.dumps({"ok": False, "error": str(exc)})
