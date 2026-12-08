"""Phone-width UI check of the logged-in pages.

Signs up through the API, opens each page in a 375x812 browser, saves a
screenshot to e2e/screenshots/, and fails if a page scrolls sideways or logs a
JavaScript error. Also opens the Impact Simulation and Smart Intake modals.

    python e2e/screenshots.py        # frontend on :3000, backend on :8080
"""

from __future__ import annotations

import json
import os
import sys
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path

import httpx
from playwright.sync_api import sync_playwright

API = os.getenv("API_URL", "http://localhost:8080/api")
WEB = os.getenv("WEB_URL", "http://localhost:3000")
OUT = Path(__file__).parent / "screenshots"
OUT.mkdir(exist_ok=True)

problems: list[str] = []


def iso_in(hours: float) -> str:
    return (datetime.now(timezone.utc) + timedelta(hours=hours)).strftime("%Y-%m-%dT%H:%M:%S.000Z")


def main() -> int:
    http = httpx.Client(timeout=120)
    email = f"ui-{uuid.uuid4().hex[:8]}@example.com"
    reg = http.post(f"{API}/auth/register",
                    json={"name": "Phone Tester", "email": email, "password": "Passw0rd-ui"}).json()
    headers = {"Authorization": f"Bearer {reg['token']}"}
    tasks = []
    for title, hours, category, priority in [
        ("Submit DBMS assignment", 20, "ACADEMIC", "HIGH"),
        ("Apply for summer internship", 72, "OPPORTUNITY", "HIGH"),
        ("Hackathon team meeting", 5, "EVENT", "MEDIUM"),
        ("Read one chapter", 200, "PERSONAL_GOAL", "LOW"),
    ]:
        tasks.append(http.post(f"{API}/tasks", headers=headers, json={
            "title": title, "category": category, "priority": priority, "impact": "HIGH",
            "effort": "HIGH", "dueDate": iso_in(hours)}).json())
    late = http.post(f"{API}/tasks", headers=headers, json={
        "title": "Lab record", "category": "ACADEMIC", "priority": "HIGH", "dueDate": iso_in(-30)}).json()
    http.post(f"{API}/tasks/{late['id']}/complete", headers=headers)

    with sync_playwright() as p:
        browser = p.chromium.launch()
        page = browser.new_page(viewport={"width": 375, "height": 812}, device_scale_factor=2,
                                is_mobile=True, has_touch=True)
        errors: list[str] = []
        page.on("pageerror", lambda e: errors.append(str(e)))

        page.goto(f"{WEB}/login")
        page.evaluate("([t, u]) => { localStorage.setItem('token', t); localStorage.setItem('user', u); }",
                      [reg["token"], json.dumps(reg["user"])])

        def shot(name: str, path: str | None = None):
            if path:
                page.goto(f"{WEB}{path}")
                page.wait_for_load_state("networkidle")
            page.wait_for_timeout(800)
            page.screenshot(path=str(OUT / f"{name}.png"), full_page=True)
            overflow = page.evaluate("document.documentElement.scrollWidth - window.innerWidth")
            if overflow > 2:
                problems.append(f"{name}: page is {overflow}px wider than the screen")
            if errors:
                problems.append(f"{name}: JavaScript error: {errors[:]}")
                errors.clear()

        for name, path in [
            ("dashboard", "/dashboard"),
            ("today", "/today"),
            ("academic", "/academic"),
            ("opportunities", "/opportunities"),
            ("events", "/events"),
            ("goals", "/goals"),
            ("accountability", "/accountability"),
            ("create-task", "/create-task"),
            ("profile", "/profile"),
            ("settings", "/settings"),
            ("task-detail", f"/task/{tasks[0]['id']}"),
            ("task-detail-completed", f"/task/{late['id']}"),
        ]:
            shot(name, path)

        def step(name: str, action):
            """Runs one UI flow; on failure records it and saves what the page showed."""
            try:
                action()
                shot(name)
            except Exception as exc:  # noqa: BLE001 - report every failing flow, keep going
                page.screenshot(path=str(OUT / f"FAILED-{name}.png"), full_page=True)
                body = page.inner_text("body")[:400].replace("\n", " | ")
                problems.append(f"{name}: {type(exc).__name__} at {page.url}: {body}")

        def impact():
            page.goto(f"{WEB}/task/{tasks[0]['id']}")
            page.get_by_role("button", name="Run Impact Simulation").first.click(timeout=30000)
            page.get_by_text("Severity level").wait_for(timeout=30000)

        def post_analysis():
            page.goto(f"{WEB}/task/{late['id']}")
            page.get_by_role("button", name="View Post-Analysis Report").click(timeout=30000)
            page.get_by_text("Completed late").wait_for(timeout=10000)

        def smart_intake():
            page.goto(f"{WEB}/create-task?smart=true")
            future = datetime.now() + timedelta(days=20)
            dialog = page.get_by_role("dialog")
            dialog.locator("textarea").first.fill(
                f"Register for the AI workshop on or before {future:%d %B %Y}. "
                f"Workshop on {future + timedelta(days=3):%d %B %Y}.")
            dialog.get_by_role("button", name="Extract Deadlines with AI").click(timeout=30000)
            dialog.get_by_text("Classic ML pipeline").or_(dialog.get_by_text("Read by LLM")).first.wait_for(timeout=120000)

        def dashboard_impact():
            page.goto(f"{WEB}/dashboard")
            page.get_by_role("button", name="Impact", exact=True).first.click(timeout=30000)
            page.get_by_text("Severity level").wait_for(timeout=30000)

        step("impact-modal", impact)
        step("post-analysis-modal", post_analysis)
        step("smart-intake-results", smart_intake)
        step("dashboard-impact-modal", dashboard_impact)

        browser.close()

    for problem in problems:
        print("FAIL", problem)
    print(f"Saved {len(list(OUT.glob('*.png')))} screenshots to {OUT}")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
