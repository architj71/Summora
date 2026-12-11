"""
Writes the app's Home and creator feeds (search_index/home, search_index/creator_<id>) on demand.
main.py also writes them at the end of every run; use this after changing podcasts with another script.
It rebuilds from a full scan (one read per podcast) and refreshes the search index as well.

Usage (from backend/):
    python write_feeds.py
"""
from dotenv import load_dotenv

from firestore_service import FirestoreService


def main():
    load_dotenv()
    svc = FirestoreService()
    creators = svc.get_configured_creators()
    # Always start from a full scan: the stored search index can lag behind podcasts changed by
    # other scripts, and the feeds must match the live podcasts. The search index is refreshed too.
    svc.invalidate_podcast_index()
    svc.load_podcast_index()
    svc.write_search_index(creators)
    written = svc.write_feeds(creators)
    print(f"Done. {written} feed document(s) written.")


if __name__ == "__main__":
    main()
