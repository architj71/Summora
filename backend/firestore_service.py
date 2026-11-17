import firebase_admin
from firebase_admin import credentials, firestore
import os
import time
from pathlib import Path

INDEX_COLLECTION = "backend_state"
INDEX_DOCUMENT = "podcast_index"
INDEX_VERSION = 1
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
            if video_id:
                entries[video_id] = {"c": data.get("creatorId"), "s": data.get("summaryStatus")}
            search_podcasts[doc.id] = search_podcast_entry(data)
        return entries, search_podcasts

    def _write_index(self):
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
                entry["v"]: {"c": entry.get("c"), "s": entry.get("s")}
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

    def get_podcast(self, podcast_id):
        doc = self.db.collection("podcasts").document(podcast_id).get()
        if doc.exists:
            return doc.to_dict()
        return None

    def save_podcast(self, podcast_data):
        doc_id = podcast_data.get("id")
        self.db.collection("podcasts").document(doc_id).set(podcast_data, merge=True)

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
        }
        self._write_index()

        if self._search_podcasts is not None:
            # Same merge semantics for the search entry; written once at the end of the run.
            previous_search = self._search_podcasts.get(doc_id, {})
            merged = {**previous_search, **podcast_data}
            self._search_podcasts[doc_id] = search_podcast_entry(merged)
        
    def save_summary(self, summary_data):
        doc_id = summary_data.get("podcastId")
        self.db.collection("summaries").document(doc_id).set(summary_data)
        
    def save_transcript_chunks(self, podcast_id, chunks):
        chunks_ref = self.db.collection("podcasts").document(podcast_id).collection("transcript_chunks")
        # Optional: delete existing chunks if updating
        for doc in chunks_ref.stream():
            doc.reference.delete()
            
        for index, chunk_text in enumerate(chunks):
            chunk_doc = {
                "index": index,
                "text": chunk_text
            }
            # Use formatted index for stable ordering like chunk_000, chunk_001
            chunks_ref.document(f"chunk_{index:03d}").set(chunk_doc)
        
    def update_trending(self):
        """
        Marks the 10 most-viewed of the 50 latest podcasts with isTrending (what the app reads).

        View counts are only stored when a podcast is saved, so the result can only change after
        new podcasts are added; main.py calls this only then (or after an index rebuild).
        The old `trending` collection is no longer written: the app never read it.
        """
        latest = (
            self.db.collection("podcasts")
            .order_by("publishedAt", direction=firestore.Query.DESCENDING)
            .limit(50)
            .select(["viewCount"])
            .stream()
        )
        ranked = sorted(latest, key=lambda doc: _to_int((doc.to_dict() or {}).get("viewCount")), reverse=True)
        top_ids = {doc.id for doc in ranked[:10]}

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
