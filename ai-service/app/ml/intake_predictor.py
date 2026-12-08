import re
from datetime import datetime, timedelta

from dateparser.search import search_dates

from app.ml.model_registry import get
from app.schemas import IntakeResponse


def _extract_due_date(text: str) -> str | None:
    """Uses dateparser's NLP-based date/time-expression search to find any
    natural-language date embedded within the free text (e.g. 'next
    Friday', 'in 3 days', 'before tomorrow', 'on August 15th') rather than
    simple keyword if/else matching."""
    settings = {"PREFER_DATES_FROM": "future", "RELATIVE_BASE": datetime.now()}
    try:
        matches = search_dates(text, settings=settings)
    except Exception:
        matches = None
    if not matches:
        return None
    _, parsed = matches[0]
    if parsed <= datetime.now():
        parsed = parsed + timedelta(days=1)
    return parsed.isoformat()


_MAX_TITLE = 80
_MAX_DESCRIPTION = 2000  # matches the backend's TaskRequest description limit


def _clean_title(text: str) -> str:
    """Use the first line or sentence as the title, not the whole text."""
    first_line = next((line.strip() for line in text.splitlines() if line.strip()), "")
    sentence = re.split(r"(?<=[.!?])\s+", first_line, maxsplit=1)[0].strip()
    title = re.sub(r"\s+", " ", sentence).rstrip(".")
    if len(title) > _MAX_TITLE:
        cut = title[: _MAX_TITLE - 3]
        title = (cut.rsplit(" ", 1)[0] if " " in cut else cut) + "..."
    return title


def _clean_description(text: str) -> str:
    text = text.strip()
    return text if len(text) <= _MAX_DESCRIPTION else text[: _MAX_DESCRIPTION - 3] + "..."


def predict(text: str) -> IntakeResponse:
    category_artifact = get("intake_category_model")
    priority_artifact = get("intake_priority_model")

    category = category_artifact["pipeline"].predict([text])[0]
    priority = priority_artifact["pipeline"].predict([text])[0]

    due_date = _extract_due_date(text)

    return IntakeResponse(
        title=_clean_title(text),
        description=_clean_description(text),
        category=category,
        priority=priority,
        dueDate=due_date,
        modelVersion=f"{category_artifact['version']}",
    )
