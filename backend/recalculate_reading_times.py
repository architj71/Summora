"""
Recalculates readingTimeMinutes for every completed podcast using reading_time.py
(whole summary page), then rebuilds the app's search index so it shows the same numbers.

Writes a JSON backup of the old values first. Only the readingTimeMinutes field changes.

Usage (from backend/):
    python recalculate_reading_times.py            # show what would change
    python recalculate_reading_times.py --apply    # write the changes
"""
import json
import sys
import time
from pathlib import Path

from dotenv import load_dotenv

from firestore_service import FirestoreService
from reading_time import reading_time_minutes

BATCH_SIZE = 400  # Firestore allows 500 writes per batch


def main(apply):
    load_dotenv()
    svc = FirestoreService()
    podcasts = svc.db.collection("podcasts")

    changes = []
    for doc in podcasts.stream():
        data = doc.to_dict() or {}
        if data.get("summaryStatus") != "COMPLETED":
            continue
        old = data.get("readingTimeMinutes")
        new = reading_time_minutes(data)
        if old != new:
            changes.append({"id": doc.id, "title": (data.get("title") or "")[:70], "old": old, "new": new})

    print(f"{len(changes)} podcasts would change.")
    for change in changes[:10]:
        print(f"  {change['old']} -> {change['new']} min | {change['title']}")
    if not apply or not changes:
        if not apply:
            print("Dry run. Re-run with --apply to write.")
        return

    backup = Path(__file__).resolve().parent / f"reading_time_backup_{int(time.time())}.json"
    backup.write_text(json.dumps(changes, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Backup of old values: {backup}")

    for start in range(0, len(changes), BATCH_SIZE):
        batch = svc.db.batch()
        for change in changes[start:start + BATCH_SIZE]:
            batch.update(podcasts.document(change["id"]), {"readingTimeMinutes": change["new"]})
        batch.commit()
    print(f"Updated {len(changes)} podcasts.")

    # The app's search index copies readingTimeMinutes (and quotes), so rebuild it from a full scan.
    svc.invalidate_podcast_index()
    svc.load_podcast_index()
    wrote = svc.write_search_index(svc.get_configured_creators())
    print("Search index rebuilt." if wrote else "Search index unchanged.")


if __name__ == "__main__":
    main(apply="--apply" in sys.argv)
