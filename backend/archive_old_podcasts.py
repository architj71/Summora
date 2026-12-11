"""
Archives each creator's COMPLETED podcasts beyond the newest MAX_COMPLETED_PODCASTS_PER_CREATOR.
main.py does this automatically after adding new podcasts; use this to check or apply it on its own.

Archived podcasts keep their document, summary and transcript (Saved/History and Ask AI still
work); they are only hidden from browsing, trending and search.

Usage (from backend/):
    python archive_old_podcasts.py            # show what would be archived
    python archive_old_podcasts.py --apply    # archive, then rebuild the search index
"""
import sys

from dotenv import load_dotenv

from firestore_service import FirestoreService
from main import MAX_COMPLETED_PODCASTS_PER_CREATOR


def main(apply):
    load_dotenv()
    svc = FirestoreService()
    creators = svc.get_configured_creators()
    if apply:
        svc.load_podcast_index()

    total = 0
    for creator in creators:
        ids = svc.archive_beyond_limit(creator["id"], MAX_COMPLETED_PODCASTS_PER_CREATOR, dry_run=not apply)
        total += len(ids)
        print(f"{creator.get('name')}: {len(ids)} {'archived' if apply else 'would be archived'}")

    print(f"Total: {total}. Limit: {MAX_COMPLETED_PODCASTS_PER_CREATOR} per creator.")
    if apply and total:
        svc.write_search_index(creators)
    elif not apply:
        print("Dry run. Re-run with --apply to archive.")


if __name__ == "__main__":
    main(apply="--apply" in sys.argv)
