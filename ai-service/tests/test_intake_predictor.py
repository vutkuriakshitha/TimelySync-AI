import unittest
from datetime import datetime

from app.ml import intake_predictor


class IntakeTitleTests(unittest.TestCase):
    def test_title_is_first_sentence(self):
        text = "Submit the DBMS assignment by Friday. It covers normalisation and indexing."
        self.assertEqual(intake_predictor._clean_title(text), "Submit the DBMS assignment by Friday")

    def test_title_uses_first_non_empty_line(self):
        text = "\n\nHackathon registration closes soon\nRegister on the portal with your team."
        self.assertEqual(intake_predictor._clean_title(text), "Hackathon registration closes soon")

    def test_long_title_is_cut_on_a_word(self):
        title = intake_predictor._clean_title("word " * 40)
        self.assertLessEqual(len(title), 80)
        self.assertTrue(title.endswith("..."))
        self.assertNotIn("wor...", title)

    def test_description_respects_backend_limit(self):
        self.assertLessEqual(len(intake_predictor._clean_description("x" * 10000)), 2000)


class IntakeDateTests(unittest.TestCase):
    def test_weekday_is_resolved_to_a_future_date_on_that_weekday(self):
        due = intake_predictor._extract_due_date("Submit report by next Friday")
        self.assertIsNotNone(due)
        parsed = datetime.fromisoformat(due)
        self.assertGreater(parsed, datetime.now())
        self.assertEqual(parsed.strftime("%A"), "Friday")

    def test_no_date_returns_none(self):
        self.assertIsNone(intake_predictor._extract_due_date("Read a book"))


if __name__ == "__main__":
    unittest.main()
