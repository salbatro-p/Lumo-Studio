"""Regression tests for the project ledger. Never write in the real history."""
import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import roadmap
import session


class PlanTests(unittest.TestCase):
    def setUp(self):
        self.data = json.loads(roadmap.SOURCE.read_text(encoding="utf-8"))

    def test_baseline(self):
        roadmap.validate(self.data)
        self.assertEqual(roadmap.render(self.data), roadmap.RENDERED.read_text(encoding="utf-8"))

    def test_missing_item(self):
        self.data["items"].pop(2)
        with self.assertRaisesRegex(ValueError, "Lost baseline"):
            roadmap.validate(self.data)

    def test_duplicate(self):
        self.data["items"].append(self.data["items"][0])
        with self.assertRaisesRegex(ValueError, "Duplicate work"):
            roadmap.validate(self.data)

    def test_cycle(self):
        for t in self.data["items"]:
            if t["id"] in ("LM-001", "LM-002"):
                t["status"] = "planned"
                t["depends_on"] = ["LM-002" if t["id"] == "LM-001" else "LM-001"]
        with self.assertRaisesRegex(ValueError, "cycle"):
            roadmap.validate(self.data)

    def test_evidence_required(self):
        self.data["items"][0].update(status="done", evidence=[])
        with self.assertRaisesRegex(ValueError, "No evidence"):
            roadmap.validate(self.data)

    def test_invalid_proof(self):
        self.data["items"][0].update(status="done", evidence=["../outside.txt"])
        with self.assertRaisesRegex(ValueError, "Missing proof"):
            roadmap.validate(self.data)


class SessionTests(unittest.TestCase):
    def test_append_and_recovery(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "docs/planning/roadmap.json"
            source.parent.mkdir(parents=True)
            source.write_bytes(roadmap.SOURCE.read_bytes())
            history = root / "docs/sessions"
            status = root / "STATUS.md"

            def run(*args):
                with patch.object(sys, "argv", ["session.py", *args]):
                    with contextlib.redirect_stdout(io.StringIO()):
                        session.main()

            with patch.multiple(session, ROOT=root, HISTORY=history, STATUS=status):
                fields = [part for field in session.FIELDS for part in ("--" + field, field)]
                for n in range(2):
                    run("add", "--date", "2026-12-21", *fields)
                    self.assertEqual(len(session.entries()), n + 1)
                    run("check")
                self.assertIn("2026-12-21-002", status.read_text())
                status.write_text("stale")
                with self.assertRaisesRegex(ValueError, "refresh"):
                    run("check")
                run("refresh")
                run("check")
                with self.assertRaisesRegex(ValueError, "current date"):
                    run("add", "--date", "2026-12-20", *fields)


if __name__ == "__main__":
    unittest.main()
