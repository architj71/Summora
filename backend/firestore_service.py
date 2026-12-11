import firebase_admin
from firebase_admin import credentials, firestore
import os
import time
from datetime import datetime, timezone
from pathlib import Path

from google.api_core import exceptions as gexc

# Network hiccups (timeouts, dropped connections) are retried a few times before giving up.
_RETRYABLE = (gexc.DeadlineExceeded, gexc.ServiceUnavailable, gexc.InternalServerError, ConnectionError)
_RETRY_DELAYS_SECONDS = (5, 15, 30)


def with_retry(action, what):
    """Runs action(); on a network error waits and tries again (4 attempts in all)."""
    for delay in _RETRY_DELAYS_SECONDS:
        try:
            return action()
        except _RETRYABLE as e:
            print(f"Firestore {what} failed ({type(e).__name__}). Retrying in {delay}s...")
            time.sleep(delay)
    return action()

INDEX_COLLECTION = "backend_state"
INDEX_DOCUMENT = "podcast_index"
# v2 adds "a" (archived) to each entry; v3 adds "f" (featured: hand-picked, never archived).
INDEX_VERSION = 3
# Rebuild the index from a full scan once a day, to catch podcasts changed by other scripts.
INDEX_MAX_AGE_SECONDS = 24 * 60 * 60


# ---- Search index (read by the app) -------------------------------------------------------
# One public document holding the light fields search and category screens need for every
# podcast, plus the creators. The app reads it with 1 read instead of the whole podcasts
# collection (~200 reads and ~2.3 MB per visit). Bump SEARCH_INDEX_VERSION when the shape
# changes: the app ignores a version it doesn't know and falls back to reading podcasts.
SEARCH_INDEX_COLLECTION = "search_index"
SEARCH_INDEX_DOCUMENT = "podcasts"
SEARCH_INDEX_VERSION = 1
SEARCH_DESCRIPTION_MAX_CHARS = 300
# Firestore documents are limited to 1 MiB. Warn well before that so the index can be split.
SEARCH_INDEX_WARN_BYTES = 800 * 1024
SEARCH_INDEX_MAX_BYTES = 1_000_000

# Field types match PodcastDto / CreatorDto in the app, so the app can map them directly.
_SEARCH_PODCAST_STRINGS = ["creatorId", "creatorName", "youtubeVideoId", "title", "thumbnailUrl", "category", "summaryStatus"]
_SEARCH_PODCAST_INTS = ["durationSeconds", "readingTimeMinutes"]
_SEARCH_CREATOR_STRINGS = ["youtubeChannelId", "channelId", "name", "imageUrl", "description"]

# ---- Feeds (read by the app's Home and creator screens) ------------------------------------
# Lists only need what a podcast card shows, not the ~10 KB summary in each podcast document.
# The backend writes small precomputed feeds next to the search index (search_index/home and
# search_index/creator_<creatorId>), so Home and a creator page are 1 small read each instead of
# 20-35 full documents. Bump FEED_VERSION when the shape changes: the app falls back to its
# old queries for a version it doesn't know (or a missing feed).
FEED_VERSION = 1
HOME_FEED_DOCUMENT = "home"
CREATOR_FEED_PREFIX = "creator_"
HOME_LATEST_COUNT = 10
HOME_TRENDING_COUNT = 10
HOME_FEATURED_COUNT = 20
# Most trending podcasts one creator can have, so Trending shows a mix of creators.
TRENDING_PER_CREATOR = 2
_CARD_FIELDS = _SEARCH_PODCAST_STRINGS + _SEARCH_PODCAST_INTS + ["publishedAt"]


def card_entry(search_entry):
    """The fields a podcast card shows, taken from a search index entry."""
    return {field: search_entry[field] for field in _CARD_FIELDS if field in search_entry}


def _sort_time(value):
    """publishedAt as a comparable UTC datetime (missing or naive values handled)."""
    if value is None:
        return datetime.min.replace(tzinfo=timezone.utc)
    if getattr(value, "tzinfo", None) is None:
        return value.replace(tzinfo=timezone.utc)
    return value


def search_podcast_entry(data):
    """The light copy of a podcast stored in the search index."""
    entry = {field: str(data.get(field) or "") for field in _SEARCH_PODCAST_STRINGS}
    entry.update({field: _to_int(data.get(field)) for field in _SEARCH_PODCAST_INTS})
    entry["description"] = str(data.get("description") or "")[:SEARCH_DESCRIPTION_MAX_CHARS]
    entry["topics"] = [str(t) for t in (data.get("topics") or []) if t]
    entry["keyTakeaways"] = [str(t) for t in (data.get("keyTakeaways") or []) if t]
    entry["importantQuotes"] = [
        {"text": str(q.get("text") or ""), "speaker": q.get("speaker")}
        for q in (data.get("importantQuotes") or [])
        if isinstance(q, dict) and q.get("text")
    ]
    if data.get("publishedAt") is not None:
        entry["publishedAt"] = data["publishedAt"]
    if not entry["category"]:
        entry["category"] = "General"
    return entry


def search_creator_entry(creator):
    """The copy of a creator stored in the search index."""
    entry = {field: str(creator.get(field) or "") for field in _SEARCH_CREATOR_STRINGS}
    entry["episodeCount"] = _to_int(creator.get("episodeCount"))
    entry["isFeatured"] = bool(creator.get("isFeatured", False))
    if creator.get("latestEpisodeTitle"):
        entry["latestEpisodeTitle"] = str(creator["latestEpisodeTitle"])
    if creator.get("featuredOrder") is not None:
        entry["featuredOrder"] = _to_int(creator["featuredOrder"])
    if creator.get("updatedAt") is not None:
        entry["updatedAt"] = creator["updatedAt"]
    return entry


def estimate_size_bytes(value):
    """Rough Firestore size of a value, good enough to stay clear of the 1 MiB limit."""
    if isinstance(value, dict):
        return sum(len(str(k)) + 1 + estimate_size_bytes(v) for k, v in value.items()) + 32
    if isinstance(value, (list, tuple)):
        return sum(estimate_size_bytes(v) for v in value)
    if isinstance(value, str):
        return len(value.encode("utf-8")) + 1
    return 8


def summarize_index(entries):
    """(all_video_ids, completed_video_ids, video_ids_by_creator) from index entries."""
    all_ids = set(entries)
    completed_ids = {video_id for video_id, entry in entries.items() if entry.get("s") == "COMPLETED"}
    by_creator = {}
    for video_id, entry in entries.items():
        if entry.get("c"):
            by_creator.setdefault(entry["c"], set()).add(video_id)
    return all_ids, completed_ids, by_creator


def _to_int(value):
    try:
        return int(value or 0)
    except (TypeError, ValueError):
        return 0

def resolve_service_account_path(cred_path):
    if not cred_path:
        raise ValueError("FIREBASE_SERVICE_ACCOUNT_PATH is not set")

    path = Path(cred_path)
    if path.is_absolute():
        return str(path)

    backend_relative = Path(__file__).resolve().parent / path
    if backend_relative.exists():
        return str(backend_relative)

    return str(path)

class FirestoreService:
    def __init__(self):
        cred_path = resolve_service_account_path(os.getenv("FIREBASE_SERVICE_ACCOUNT_PATH"))
        if not firebase_admin._apps:
            cred = credentials.Certificate(cred_path)
            firebase_admin.initialize_app(cred)
        self.db = firestore.client()
        # Loaded by load_podcast_index(); None means this process hasn't loaded it.
        self._index = None
        self._index_rebuilt_at = 0.0
        # Search index podcasts {podcast_id: entry}, loaded with the podcast index.
        self._search_podcasts = None
        self._search_written = None

    def get_configured_creators(self):
        creators_ref = self.db.collection("creators")
        docs = creators_ref.stream()
        creators = []
        seen_channels = set()
        for doc in docs:
            creator = doc.to_dict()
            creator["id"] = creator.get("id") or doc.id
            channel_id = creator.get("youtubeChannelId") or creator.get("channelId") or doc.id
            if channel_id in seen_channels:
                print(f"Skipping duplicate creator document for channel {channel_id}: {doc.id}")
                continue
            seen_channels.add(channel_id)
            creators.append(creator)
        return creators

    # ---- Podcast index -------------------------------------------------------------------
    #
    # The job needs to know which videos it already saved, which of those have a COMPLETED
    # summary, and which belong to each creator. Reading every podcast document for that costs
    # one read per podcast on every run, so the answer is kept in a single document instead:
    # backend_state/podcast_index (1 read). The app never reads it, and the security rules
    # don't expose it to clients.
    #
    # Guards against the document drifting from the real podcasts:
    #  - it is rebuilt from a full scan once every INDEX_MAX_AGE_SECONDS, or when it is missing
    #    or has an unknown version;
    #  - save_podcast() keeps it up to date while the job runs;
    #  - a save_podcast() from a script that never loaded the index (e.g. backfill_summaries.py)
    #    deletes it, so the next run rebuilds it from a full scan.

    def _index_ref(self):
        return self.db.collection(INDEX_COLLECTION).document(INDEX_DOCUMENT)

    def _search_index_ref(self):
        return self.db.collection(SEARCH_INDEX_COLLECTION).document(SEARCH_INDEX_DOCUMENT)

    def _scan_podcasts(self):
        """
        Full scan (one read per podcast). Returns
        ({video_id: {"c": creator_id, "s": summary_status}}, {podcast_id: search entry}).
        """
        entries = {}
        search_podcasts = {}
        for doc in self.db.collection("podcasts").stream():
            data = doc.to_dict() or {}
            video_id = data.get("youtubeVideoId") or doc.id
            archived = bool(data.get("archived"))
            if video_id:
                entries[video_id] = {
                    "c": data.get("creatorId"),
                    "s": data.get("summaryStatus"),
                    "a": archived,
                    "f": bool(data.get("featured")),
                }
            if not archived:  # archived podcasts stay out of the app's search index
                search_podcasts[doc.id] = search_podcast_entry(data)
        return entries, search_podcasts

    def _write_index(self):
        with_retry(lambda: self._write_index_once(), "save of podcast index")

    def _write_index_once(self):
        self._index_ref().set({
            "version": INDEX_VERSION,
            "rebuiltAt": self._index_rebuilt_at,
            "entries": [{"v": video_id, **entry} for video_id, entry in sorted(self._index.items())],
        })

    def load_podcast_index(self, now=None):
        """
        Returns (all_video_ids, completed_video_ids, video_ids_by_creator, rebuilt).
        `rebuilt` is True when this call did a full scan (first run, missing/stale index).
        """
        now = time.time() if now is None else now
        snapshot = self._index_ref().get()
        data = snapshot.to_dict() if snapshot.exists else None
        is_fresh = (
            data is not None
            and data.get("version") == INDEX_VERSION
            and now - float(data.get("rebuiltAt") or 0) < INDEX_MAX_AGE_SECONDS
        )

        search_data = None
        if is_fresh:
            search_snapshot = self._search_index_ref().get()
            search_data = search_snapshot.to_dict() if search_snapshot.exists else None
            if search_data is None or search_data.get("version") != SEARCH_INDEX_VERSION:
                is_fresh = False  # the search index needs a full scan too

        if is_fresh:
            self._index = {
                entry["v"]: {
                    "c": entry.get("c"),
                    "s": entry.get("s"),
                    "a": bool(entry.get("a")),
                    "f": bool(entry.get("f")),
                }
                for entry in data.get("entries", [])
                if entry.get("v")
            }
            self._index_rebuilt_at = float(data["rebuiltAt"])
            self._search_podcasts = {
                entry["id"]: entry["data"]
                for entry in search_data.get("podcasts", [])
                if entry.get("id") and isinstance(entry.get("data"), dict)
            }
            self._search_written = search_data
            rebuilt = False
        else:
            print("Podcast index missing or older than a day. Rebuilding it from a full scan...")
            self._index, self._search_podcasts = self._scan_podcasts()
            self._index_rebuilt_at = now
            self._search_written = None
            self._write_index()
            rebuilt = True

        all_ids, completed_ids, by_creator = summarize_index(self._index)
        return all_ids, completed_ids, by_creator, rebuilt

    def invalidate_podcast_index(self):
        """Deletes the index so the next run rebuilds it (use after changing podcasts outside the job)."""
        self._index_ref().delete()

    def delete_search_index(self):
        """Removes the app's search index; the app falls back to reading podcasts until it's rebuilt."""
        self._search_index_ref().delete()

    def write_search_index(self, creators):
        """
        Writes the app's search index from the loaded podcasts and the given creators.
        Skips the write when nothing changed. Returns True if it wrote.
        """
        if self._search_podcasts is None:
            raise RuntimeError("load_podcast_index() must run before write_search_index()")

        def build(include_extras):
            podcasts = []
            for podcast_id, entry in sorted(self._search_podcasts.items()):
                if not include_extras:
                    entry = {k: v for k, v in entry.items() if k not in ("description", "importantQuotes")}
                podcasts.append({"id": podcast_id, "data": entry})
            return {
                "version": SEARCH_INDEX_VERSION,
                "podcasts": podcasts,
                "creators": [
                    {"id": c["id"], "data": search_creator_entry(c)} for c in creators if c.get("id")
                ],
            }

        doc = build(include_extras=True)
        size = estimate_size_bytes(doc)
        if size > SEARCH_INDEX_MAX_BYTES:
            # Drop the lowest-value fields so search keeps working; split the index before this matters.
            print(f"WARNING: search index is ~{size // 1024} KB, over the 1 MiB limit. "
                  "Writing it without descriptions and quotes. Split the index into several documents.")
            doc = build(include_extras=False)
            size = estimate_size_bytes(doc)
            if size > SEARCH_INDEX_MAX_BYTES:
                print(f"ERROR: search index is still ~{size // 1024} KB. Not updated; the app keeps the old one.")
                return False
        elif size > SEARCH_INDEX_WARN_BYTES:
            print(f"WARNING: search index is ~{size // 1024} KB of the 1 MiB limit. Plan to split it.")

        if self._search_written is not None and self._search_written == doc:
            return False
        self._search_index_ref().set(doc)
        self._search_written = doc
        print(f"Search index written: {len(doc['podcasts'])} podcasts, ~{size // 1024} KB.")
        return True

    def write_feeds(self, creators):
        """
        Writes the Home feed (latest, trending and featured cards) and one feed per creator (their
        browsable podcasts, newest first) from the loaded podcasts. Only changed feeds are
        written. Returns the number of documents written.
        """
        if self._search_podcasts is None:
            raise RuntimeError("load_podcast_index() must run before write_feeds()")

        newest_first = sorted(
            self._search_podcasts.items(), key=lambda item: _sort_time(item[1].get("publishedAt")), reverse=True
        )

        def cards(items):
            return [{"id": podcast_id, "data": card_entry(entry)} for podcast_id, entry in items]

        # Trending flags are kept by update_trending(); order them by views like the ranking.
        trending_docs = (
            self.db.collection("podcasts").where("isTrending", "==", True).select(["viewCount"]).stream()
        )
        trending_ids = [
            doc.id for doc in sorted(
                trending_docs, key=lambda d: _to_int((d.to_dict() or {}).get("viewCount")), reverse=True
            )
            if doc.id in self._search_podcasts
        ][:HOME_TRENDING_COUNT]

        # Featured (hand-picked) episodes for the Must-Listen row: newest first per creator, taking
        # one from each creator in turn so the row mixes creators.
        by_creator = {}
        for podcast_id, entry in newest_first:
            if (self._index or {}).get(podcast_id, {}).get("f") and entry.get("summaryStatus") == "COMPLETED":
                by_creator.setdefault(entry.get("creatorId"), []).append((podcast_id, entry))
        featured = []
        while any(by_creator.values()) and len(featured) < HOME_FEATURED_COUNT:
            for queue in by_creator.values():
                if queue and len(featured) < HOME_FEATURED_COUNT:
                    featured.append(queue.pop(0))

        feeds = {
            HOME_FEED_DOCUMENT: {
                "version": FEED_VERSION,
                "latest": cards(newest_first[:HOME_LATEST_COUNT]),
                "trending": cards((pid, self._search_podcasts[pid]) for pid in trending_ids),
                "featured": cards(featured),
            }
        }
        for creator in creators:
            creator_id = creator.get("id")
            if not creator_id:
                continue
            feeds[CREATOR_FEED_PREFIX + creator_id] = {
                "version": FEED_VERSION,
                "podcasts": cards(item for item in newest_first if item[1].get("creatorId") == creator_id),
            }

        written = 0
        for doc_id, feed in feeds.items():
            ref = self.db.collection(SEARCH_INDEX_COLLECTION).document(doc_id)
            snapshot = ref.get()
            if snapshot.exists and snapshot.to_dict() == feed:
                continue
            ref.set(feed)
            written += 1
        if written:
            print(f"Feeds written: {written} of {len(feeds)} (Home + {len(feeds) - 1} creators).")
        return written

    def get_podcast(self, podcast_id):
        doc = self.db.collection("podcasts").document(podcast_id).get()
        if doc.exists:
            return doc.to_dict()
        return None

    def save_podcast(self, podcast_data):
        doc_id = podcast_data.get("id")
        ref = self.db.collection("podcasts").document(doc_id)
        with_retry(lambda: ref.set(podcast_data, merge=True), f"save of podcast {doc_id}")

        if self._index is None:
            # Saved by a script that didn't load the index: make the next run rebuild it.
            self.invalidate_podcast_index()
            return
        video_id = podcast_data.get("youtubeVideoId") or doc_id
        previous = self._index.get(video_id, {})
        # merge=True keeps existing fields, so do the same for the index entry.
        self._index[video_id] = {
            "c": podcast_data.get("creatorId", previous.get("c")),
            "s": podcast_data.get("summaryStatus", previous.get("s")),
            "a": bool(podcast_data.get("archived", previous.get("a", False))),
            "f": bool(podcast_data.get("featured", previous.get("f", False))),
        }
        self._write_index()

        if self._search_podcasts is not None:
            # Same merge semantics for the search entry; written once at the end of the run.
            previous_search = self._search_podcasts.get(doc_id, {})
            merged = {**previous_search, **podcast_data}
            self._search_podcasts[doc_id] = search_podcast_entry(merged)
        
    def archived_video_ids(self):
        """Video ids archived for being outside their creator's limit (from the loaded index)."""
        if self._index is None:
            raise RuntimeError("load_podcast_index() must run before archived_video_ids()")
        return {video_id for video_id, entry in self._index.items() if entry.get("a")}

    def featured_video_ids(self):
        """Hand-picked podcasts (added by ingest_videos.py): never archived, outside the limit."""
        if self._index is None:
            raise RuntimeError("load_podcast_index() must run before featured_video_ids()")
        return {video_id for video_id, entry in self._index.items() if entry.get("f")}

    def get_creator_podcasts(self, creator_id):
        """
        One creator's podcasts, newest first, as light dicts
        {"id", "publishedAt", "status", "archived", "featured"}. Uses the existing
        (creatorId ==, publishedAt desc) index; one read per podcast of that creator.
        """
        docs = (
            self.db.collection("podcasts")
            .where("creatorId", "==", creator_id)
            .order_by("publishedAt", direction=firestore.Query.DESCENDING)
            .select(["publishedAt", "summaryStatus", "archived", "featured"])
            .stream()
        )
        podcasts = []
        for doc in docs:
            data = doc.to_dict() or {}
            podcasts.append({
                "id": doc.id,
                "publishedAt": data.get("publishedAt"),
                "status": data.get("summaryStatus"),
                "archived": bool(data.get("archived")),
                "featured": bool(data.get("featured")),
            })
        return podcasts

    def archive_podcast(self, podcast_id):
        """
        Takes a podcast out of browsing without deleting anything, so Saved and History links
        keep working: it is flagged `archived` and dropped from trending, the search index and the
        feeds. Its summary and transcript chunks are kept (about 90 KB, a negligible share of
        the free 1 GiB), so Ask AI keeps working on it and un-archiving is just clearing the flag.
        """
        ref = self.db.collection("podcasts").document(podcast_id)
        with_retry(lambda: ref.set({
            "archived": True,
            "archivedAt": firestore.SERVER_TIMESTAMP,
            "isTrending": False,
        }, merge=True), f"archive of {podcast_id}")

        if self._index is not None:
            entry = self._index.get(podcast_id)
            if entry is not None:
                entry["a"] = True
                self._write_index()
        else:
            self.invalidate_podcast_index()
        if self._search_podcasts is not None:
            self._search_podcasts.pop(podcast_id, None)

    def archive_beyond_limit(self, creator_id, limit, dry_run=False):
        """
        Keeps the creator's `limit` newest COMPLETED podcasts browsable and archives the older
        ones (see archive_podcast). Featured (hand-picked) podcasts are never archived and don't
        count toward the limit. Returns the archived (or, with dry_run, would-be archived) ids.
        """
        kept = 0
        overflow = []
        for podcast in self.get_creator_podcasts(creator_id):
            if podcast["status"] != "COMPLETED" or podcast["archived"] or podcast["featured"]:
                continue
            kept += 1
            if kept > limit:
                overflow.append(podcast["id"])
        if not dry_run:
            for podcast_id in overflow:
                self.archive_podcast(podcast_id)
        return overflow

    def save_summary(self, summary_data):
        doc_id = summary_data.get("podcastId")
        ref = self.db.collection("summaries").document(doc_id)
        with_retry(lambda: ref.set(summary_data), f"save of summary {doc_id}")

    def save_transcript_chunks(self, podcast_id, chunks):
        chunks_ref = self.db.collection("podcasts").document(podcast_id).collection("transcript_chunks")

        # Replace any existing chunks. Writes go in batches (a few round trips instead of one per
        # chunk), each retried on network errors.
        existing = with_retry(lambda: [doc.reference for doc in chunks_ref.stream()], "read of old chunks")
        for start in range(0, len(existing), 400):
            batch = self.db.batch()
            for ref in existing[start:start + 400]:
                batch.delete(ref)
            with_retry(batch.commit, f"delete of old chunks for {podcast_id}")

        for start in range(0, len(chunks), 400):
            batch = self.db.batch()
            for index in range(start, min(start + 400, len(chunks))):
                # Use formatted index for stable ordering like chunk_000, chunk_001
                batch.set(chunks_ref.document(f"chunk_{index:03d}"), {"index": index, "text": chunks[index]})
            with_retry(batch.commit, f"save of chunks for {podcast_id}")
        
    def update_trending(self):
        """
        Marks the 10 most-viewed of the 50 latest podcasts with isTrending (what the app reads),
        at most TRENDING_PER_CREATOR per creator so one big channel can't fill the whole row.

        View counts are only stored when a podcast is saved, so the result can only change after
        new podcasts are added; main.py calls this only then (or after an index rebuild).
        The old `trending` collection is no longer written: the app never read it.
        """
        latest = (
            self.db.collection("podcasts")
            .order_by("publishedAt", direction=firestore.Query.DESCENDING)
            .limit(50)
            .select(["viewCount", "archived", "creatorId"])
            .stream()
        )
        latest = [doc for doc in latest if not (doc.to_dict() or {}).get("archived")]
        ranked = sorted(latest, key=lambda doc: _to_int((doc.to_dict() or {}).get("viewCount")), reverse=True)
        top_ids, per_creator = set(), {}
        for doc in ranked:
            creator_id = (doc.to_dict() or {}).get("creatorId")
            if per_creator.get(creator_id, 0) >= TRENDING_PER_CREATOR:
                continue
            per_creator[creator_id] = per_creator.get(creator_id, 0) + 1
            top_ids.add(doc.id)
            if len(top_ids) == 10:
                break

        # Only write the differences.
        previous_ids = {
            doc.id for doc in self.db.collection("podcasts").where("isTrending", "==", True).stream()
        }
        for podcast_id in previous_ids - top_ids:
            self.db.collection("podcasts").document(podcast_id).update({"isTrending": False})
        for podcast_id in top_ids - previous_ids:
            self.db.collection("podcasts").document(podcast_id).set({"isTrending": True}, merge=True)
            
    def save_creator(self, creator_data):
        doc_id = creator_data.get("id")
        self.db.collection("creators").document(doc_id).set(creator_data, merge=True)
