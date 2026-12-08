"""End-to-end test of the whole TimelySync stack.

Runs against a live backend (which talks to a live AI service and MongoDB) and
walks through every feature the way the frontend does, checking the results in
the API responses and in the database.

    python e2e/api_e2e.py            # expects backend on :8080, AI on :8010, Mongo on :27017

Environment overrides: API_URL, AI_URL, MONGODB_URI, EXPECT_LLM=1 (fail if the
LLM reader is not the engine used).
"""

from __future__ import annotations

import os
import sys
import time
import uuid
from datetime import datetime, timedelta, timezone

import httpx
from pymongo import MongoClient

API = os.getenv("API_URL", "http://localhost:8080/api")
AI = os.getenv("AI_URL", "http://localhost:8010")
MONGO = os.getenv("MONGODB_URI", "mongodb://localhost:27017/timelysync")
EXPECT_LLM = os.getenv("EXPECT_LLM") == "1"

client = httpx.Client(timeout=120)
db = MongoClient(MONGO).get_default_database()
results: list[tuple[str, bool, str]] = []


def check(name: str, ok: bool, detail: str = "") -> bool:
    results.append((name, ok, detail))
    print(("PASS " if ok else "FAIL ") + name + (f"  ({detail})" if detail else ""), flush=True)
    return ok


def iso_in(hours: float) -> str:
    return (datetime.now(timezone.utc) + timedelta(hours=hours)).strftime("%Y-%m-%dT%H:%M:%S.000Z")


def auth(token: str) -> dict:
    return {"Authorization": f"Bearer {token}"}


def make_pdf(lines: list[str]) -> bytes:
    """Builds a tiny one-page PDF with real (selectable) text."""
    text_ops = " ".join(
        f"({line.replace('(', '[').replace(')', ']')}) Tj 0 -20 Td" for line in lines
    )
    stream = f"BT /F1 12 Tf 72 720 Td {text_ops} ET".encode()
    objects = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R "
        b"/Resources << /Font << /F1 5 0 R >> >> >>",
        b"<< /Length " + str(len(stream)).encode() + b" >>stream\n" + stream + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, body in enumerate(objects, start=1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n".encode() + body + b"\nendobj\n"
    xref = len(out)
    out += f"xref\n0 {len(objects) + 1}\n0000000000 65535 f \n".encode()
    for off in offsets:
        out += f"{off:010d} 00000 n \n".encode()
    out += f"trailer<< /Size {len(objects) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF".encode()
    return bytes(out)


# 1x1 transparent PNG
PNG = bytes.fromhex(
    "89504e470d0a1a0a0000000d4948445200000001000000010806000000"
    "1f15c4890000000d49444154789c6360000002000154a24f5d0000000049454e44ae426082"
)


def wait_for(url: str, seconds: int = 180) -> bool:
    deadline = time.time() + seconds
    while time.time() < deadline:
        try:
            if client.get(url, timeout=5).status_code == 200:
                return True
        except httpx.HTTPError:
            pass
        time.sleep(2)
    return False


def register(name: str) -> tuple[str, dict]:
    email = f"e2e-{uuid.uuid4().hex[:8]}@example.com"
    r = client.post(f"{API}/auth/register", json={"name": name, "email": email, "password": "Passw0rd-e2e"})
    r.raise_for_status()
    body = r.json()
    return email, body


def main() -> int:
    base = API.rsplit("/api", 1)[0]
    if not check("backend is up", wait_for(f"{base}/actuator/health")):
        return 1
    check("AI service is up with all models", client.get(f"{AI}/health").json().get("modelsReady") is True)

    # ---------- accounts ----------
    email, reg = register("E2E Student")
    token = reg["token"]
    user_id = reg["user"]["id"]
    check("register returns a token", bool(token))
    check("short password is rejected",
          client.post(f"{API}/auth/register",
                      json={"name": "x", "email": "short@example.com", "password": "abc123"}).status_code == 400)
    me = client.get(f"{API}/auth/me", headers=auth(token))
    check("GET /auth/me works with the token", me.status_code == 200 and me.json()["email"] == email)

    # ---------- failure risk ----------
    task_body = {"title": "Submit DBMS assignment", "description": "Normalisation chapter",
                 "category": "ACADEMIC", "priority": "HIGH", "impact": "HIGH", "effort": "HIGH",
                 "dueDate": iso_in(20)}
    r = client.post(f"{API}/tasks", json=task_body, headers=auth(token))
    task = r.json()
    risk = task.get("riskAnalysis") or {}
    check("create task returns 201", r.status_code == 201, str(r.status_code))
    stored = db.tasks.find_one({"title": "Submit DBMS assignment", "userId": user_id}) or {}
    risk_db = stored.get("riskAnalysis") or {}
    check("failure risk comes from the trained model",
          risk_db.get("modelVersion") == "failure-rf-v1", str(risk_db.get("modelVersion")))
    check("risk baseline is frozen on the task", stored.get("riskScoreAtCreation") is not None)
    first_score = risk_db.get("riskScore")

    for _ in range(2):
        client.put(f"{API}/tasks/{stored['_id']}", json=task_body, headers=auth(token))
    again = db.tasks.find_one({"_id": stored["_id"]})["riskAnalysis"]["riskScore"]
    check("saving a task unchanged keeps the same risk", again == first_score, f"{first_score} -> {again}")

    task_id = str(stored["_id"])
    preds = client.get(f"{API}/ai/failure-predictions", headers=auth(token)).json()
    check("dashboard failure predictions endpoint works", isinstance(preds, list))
    if first_score and first_score >= 40:
        check("risky task appears in dashboard predictions", any(p["taskId"] == task_id for p in preds))

    # stale score gets refreshed
    db.tasks.update_one({"_id": stored["_id"]},
                        {"$set": {"riskAnalysis.computedAt": datetime.now(timezone.utc) - timedelta(hours=3),
                                  "dueDate": datetime.now(timezone.utc) + timedelta(hours=2)}})
    client.get(f"{API}/ai/failure-predictions", headers=auth(token))
    refreshed = db.tasks.find_one({"_id": stored["_id"]})["riskAnalysis"]
    check("stale risk is recalculated when the dashboard loads",
          refreshed["computedAt"].replace(tzinfo=timezone.utc) > datetime.now(timezone.utc) - timedelta(minutes=5))

    r = client.post(f"{API}/tasks", json={**task_body, "title": "Already overdue", "dueDate": iso_in(-30)},
                    headers=auth(token))
    overdue = db.tasks.find_one({"title": "Already overdue", "userId": user_id})["riskAnalysis"]
    check("overdue task is marked missed", overdue["modelVersion"] == "overdue-rule-v1" and overdue["riskScore"] == 100)

    # ---------- impact simulation ----------
    r = client.get(f"{API}/tasks/{task_id}/impact-simulation", headers=auth(token))
    impact = r.json()
    check("impact simulation uses the impact model",
          r.status_code == 200 and impact.get("modelVersion") == "impact-rf-v1", str(impact.get("modelVersion")))
    check("impact simulation returns consequences", len(impact.get("consequences", [])) >= 1)
    check("impact result is saved on the task",
          (db.tasks.find_one({"_id": stored["_id"]}).get("impactSimulation") or {}).get("severityLevel")
          == impact.get("severityLevel"))

    # ---------- smart intake ----------
    r = client.post(f"{API}/ai/smart-intake",
                    json={"text": "Apply for the Google internship before next Friday. Needs resume and transcript."},
                    headers=auth(token))
    intake = r.json()
    check("smart intake returns category, priority and date",
          r.status_code == 200 and intake.get("category") and intake.get("priority") and intake.get("dueDate"),
          f"{intake.get('category')}/{intake.get('priority')}/{intake.get('dueDate')}")
    check("smart intake title is the first sentence",
          intake.get("title") == "Apply for the Google internship before next Friday", str(intake.get("title")))

    # ---------- deadline extraction (text and PDF) ----------
    future = datetime.now(timezone.utc) + timedelta(days=30)
    later = future + timedelta(days=5)
    notice = (f"Circular dated {datetime.now():%d %B %Y}.\n"
              f"Students must register for the workshop on or before {future:%d %B %Y}.\n"
              f"The workshop will be held on {later:%d %B %Y}.")
    r = client.post(f"{API}/ai/deadline-extraction", json={"text": notice, "documentName": "notice.txt"},
                    headers=auth(token))
    ext = r.json()
    engine = ext.get("modelVersion", "")
    check("text deadline extraction finds dates", r.status_code == 200 and ext.get("totalDeadlines", 0) >= 2,
          f"{ext.get('totalDeadlines')} dates via {engine}")
    check("registration deadline is suggested as a task",
          any(t.get("dueDate") == f"{future:%Y-%m-%d}" for t in ext.get("suggestedTasks", [])))
    if EXPECT_LLM:
        check("LLM reader was used", engine.startswith("llm-"), engine)

    pdf = make_pdf(notice.split("\n"))
    r = client.post(f"{API}/ai/document-deadlines", files={"file": ("notice.pdf", pdf, "application/pdf")},
                    headers=auth(token))
    doc = r.json()
    check("PDF upload extracts text and dates",
          r.status_code == 200 and doc.get("totalDeadlines", 0) >= 2 and doc.get("extractionMethod"),
          f"{doc.get('totalDeadlines')} dates, {doc.get('extractionMethod')}")
    r = client.post(f"{API}/ai/document-deadlines", files={"file": ("notes.docx", b"PK\x03\x04", "application/zip")},
                    headers=auth(token))
    check("unsupported file gets a clear 400", r.status_code == 400 and "message" in r.json(), r.text[:120])

    hist = db.prediction_history.count_documents({"userId": user_id})
    check("AI requests are logged with the userId", hist >= 3, str(hist))
    time.sleep(1)
    check("AI service stores its own prediction log", db.ai_predictions.count_documents({}) > 0)

    # ---------- completion, proof, post-analysis ----------
    r = client.post(f"{API}/tasks/{task_id}/complete", files={"proof": ("proof.png", PNG, "image/png")},
                    headers=auth(token))
    done = r.json()
    check("complete task with proof", r.status_code == 200 and done["status"] == "COMPLETED")
    check("on-time completion has a post-analysis", (done.get("postAnalysis") or {}).get("completedOnTime") is True)
    r = client.get(f"{API}/tasks/{task_id}/proof", headers=auth(token))
    check("owner can download the proof", r.status_code == 200 and r.content == PNG, str(r.status_code))
    _, other = register("Other Student")
    r = client.get(f"{API}/tasks/{task_id}/proof", headers=auth(other["token"]))
    check("another user cannot download the proof", r.status_code == 403, str(r.status_code))
    r = client.get(f"{API}/tasks/{task_id}", headers=auth(other["token"]))
    check("another user cannot read the task", r.status_code == 403, str(r.status_code))

    overdue_id = str(db.tasks.find_one({"title": "Already overdue", "userId": user_id})["_id"])
    late = client.post(f"{API}/tasks/{overdue_id}/complete", headers=auth(token)).json()
    pa = late.get("postAnalysis") or {}
    check("late completion has likely causes",
          pa.get("completedOnTime") is False and len(pa.get("causes", [])) >= 1 and pa.get("daysLate", 0) >= 1,
          f"{pa.get('modelVersion')}, {len(pa.get('causes', []))} causes")
    check("outcome feedback reaches the AI service", db.ai_outcome_feedback.count_documents({"userId": user_id}) >= 1)

    stats = client.get(f"{API}/stats", headers=auth(token)).json()
    check("first-task achievement unlocked", any(a.get("title") == "First Steps" for a in stats.get("achievements", [])))
    analytics = client.get(f"{API}/analytics", headers=auth(token))
    check("analytics endpoint works", analytics.status_code == 200)
    summary = client.get(f"{API}/dashboard/summary", headers=auth(token))
    check("dashboard summary works", summary.status_code == 200)

    # ---------- reminders ----------
    r = client.put(f"{API}/auth/me", json={"inAppReminders": True, "reminderLeadMinutes": 60}, headers=auth(token))
    check("reminder settings are saved on the server", r.status_code == 200 and r.json().get("reminderLeadMinutes") == 60)
    client.post(f"{API}/tasks", json={**task_body, "title": "Due very soon", "dueDate": iso_in(0.5)}, headers=auth(token))
    got_reminder = False
    for _ in range(30):
        notes = client.get(f"{API}/notifications", headers=auth(token)).json()
        if any(n.get("type") == "reminder" for n in notes):
            got_reminder = True
            break
        time.sleep(2)
    check("deadline reminder notification is created", got_reminder)

    # ---------- password flows ----------
    r = client.post(f"{API}/auth/forgot-password", json={"email": email})
    r2 = client.post(f"{API}/auth/forgot-password", json={"email": "nobody-here@example.com"})
    check("forgot-password never returns a reset link", r.status_code == 200 and not r.json().get("resetLink"))
    check("forgot-password answers the same for unknown emails", r.json() == r2.json())

    r = client.put(f"{API}/auth/me/password",
                   json={"currentPassword": "Passw0rd-e2e", "newPassword": "N3w-passw0rd"}, headers=auth(token))
    new_token = r.json().get("token")
    check("change password returns a fresh token", r.status_code == 200 and bool(new_token))
    check("old token stops working after password change",
          client.get(f"{API}/auth/me", headers=auth(token)).status_code == 401)
    check("new token works", client.get(f"{API}/auth/me", headers=auth(new_token)).status_code == 200)

    # ---------- delete account ----------
    r = client.delete(f"{API}/auth/me", headers=auth(new_token))
    check("delete account", r.status_code == 200)
    leftovers = {name: db[name].count_documents({"userId": user_id})
                 for name in ["tasks", "notifications", "achievements", "prediction_history"]}
    check("no data is left behind after delete", sum(leftovers.values()) == 0, str(leftovers))
    check("proof files are deleted too", db["fs.files"].count_documents({"metadata.userId": user_id}) == 0)

    failed = [n for n, ok, _ in results if not ok]
    print(f"\n{len(results) - len(failed)} of {len(results)} checks passed")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
