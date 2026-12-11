"""
Adds hand-picked episodes (landmark or older ones the scheduled job won't reach) by YouTube id.

Each video must be from a configured creator's channel. It goes through the same transcript and
AI summary steps as main.py, but skips the relevance filter and the per-creator limit, and is
saved as `featured`: featured podcasts are never archived and don't count toward the limit.
Only COMPLETED summaries are saved; a failed one is left out so it can simply be retried.
An episode already in the app with a COMPLETED summary is just marked featured.

Usage (from backend/):
    python ingest_videos.py VIDEO_ID [VIDEO_ID ...]            # show what would be added
    python ingest_videos.py --apply VIDEO_ID [VIDEO_ID ...]    # add them, then refresh index and feeds
"""
import sys
import time
from datetime import datetime, timezone

from dotenv import load_dotenv

from ai_service import AiService
from firestore_service import FirestoreService
from main import build_search_terms, is_summary_complete
from reading_time import reading_time_minutes
from transcript_service import TranscriptService
from youtube_service import YouTubeService

# Stop after this many summaries fail in a row: it usually means the Gemini quota is used up.
MAX_FAILURES_IN_A_ROW = 3


def build_podcast_doc(video, creator, transcript_text, summary):
    video_id = video["youtubeVideoId"]
    doc = {
        "id": video_id,
        "creatorId": creator["id"],
        "creatorName": creator.get("name"),
        "youtubeVideoId": video_id,
        "youtubeUrl": f"https://www.youtube.com/watch?v={video_id}",
        "title": video["title"],
        "description": video["description"],
        "thumbnailUrl": video["thumbnail"],
        "publishedAt": datetime.strptime(video["publishedAt"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc),
        "durationSeconds": video["duration"],
        "viewCount": video["viewCount"],
        "likeCount": video["likeCount"],
        "transcriptAvailable": bool(transcript_text),
        "isTrending": False,
        "featured": True,
        "archived": False,
        "category": summary.get("category", "General"),
        "topics": summary.get("topics", []),
        "tldr": summary.get("tldr", ""),
        "summarySections": summary.get("summary", []),
        "keyTakeaways": summary.get("keyTakeaways", []),
        "actionItems": summary.get("actionItems", []),
        "importantQuotes": summary.get("quotes", []),
        "summaryStatus": "COMPLETED",
    }
    doc["readingTimeMinutes"] = reading_time_minutes(doc)
    doc["searchTerms"] = build_search_terms(
        video["title"], video["description"], creator.get("name"), doc["topics"], doc["keyTakeaways"]
    )
    return doc


def main(video_ids, apply):
    load_dotenv()
    firestore_svc = FirestoreService()
    youtube_svc = YouTubeService()
    creators = firestore_svc.get_configured_creators()
    creator_by_channel = {(c.get("youtubeChannelId") or c.get("channelId")): c for c in creators}

    # _fetch_video_details drops videos under 25 minutes, like the scheduled job.
    videos = {v["youtubeVideoId"]: v for v in youtube_svc._fetch_video_details(video_ids)}
    todo = []
    for video_id in video_ids:
        video = videos.get(video_id)
        if not video:
            print(f"[{video_id}] Not found or shorter than 25 minutes. Skipping.")
            continue
        creator = creator_by_channel.get(video["channelId"])
        if not creator:
            print(f"[{video_id}] Channel '{video['channelName']}' isn't a configured creator. Skipping.")
            continue
        existing = firestore_svc.get_podcast(video_id) or {}
        state = existing.get("summaryStatus") or "new"
        if existing.get("archived"):
            state += ", archived"
        print(f"[{video_id}] {creator['name']} | {state} | {video['title'][:90]}")
        todo.append((video, creator, existing))

    if not apply:
        print("Dry run. Re-run with --apply to add them.")
        return

    firestore_svc.load_podcast_index()
    transcript_svc = TranscriptService()
    ai_svc = AiService()
    added, failures_in_a_row = 0, 0
    for video, creator, existing in todo:
        video_id = video["youtubeVideoId"]
        # Already summarised (and its transcript still there): just feature it.
        if existing.get("summaryStatus") == "COMPLETED" and not existing.get("archived"):
            firestore_svc.save_podcast({"id": video_id, "youtubeVideoId": video_id, "featured": True})
            print(f"[{video_id}] Already in the app. Marked featured.")
            added += 1
            continue
        if failures_in_a_row >= MAX_FAILURES_IN_A_ROW:
            print(f"[{video_id}] Skipped: {MAX_FAILURES_IN_A_ROW} summaries failed in a row (Gemini quota?).")
            continue
        try:
            transcript_text, source = transcript_svc.get_transcript(video_id)
            if not transcript_text:
                print(f"[{video_id}] No transcript available. Skipping.")
                continue
            if source == "whisper":
                transcript_text = ai_svc.clean_transcript(transcript_text)

            print(f"[{video_id}] Generating AI summary...")
            summary = ai_svc.generate_summary(
                transcript_text,
                video_title=video["title"],
                video_description=video["description"],
                creator_name=creator.get("name", ""),
            )
            if not is_summary_complete(summary):
                failures_in_a_row += 1
                print(f"[{video_id}] Summary incomplete. Not saved; re-run later to retry.")
                continue
            failures_in_a_row = 0

            words = transcript_text.split()
            chunks = [" ".join(words[i:i + 400]) for i in range(0, len(words), 400)]
            firestore_svc.save_transcript_chunks(video_id, chunks)
            doc = build_podcast_doc(video, creator, transcript_text, summary)
            firestore_svc.save_podcast(doc)
            try:
                firestore_svc.save_summary({
                    "podcastId": video_id,
                    "tldr": doc["tldr"],
                    "summarySections": doc["summarySections"],
                    "keyTakeaways": doc["keyTakeaways"],
                    "actionItems": doc["actionItems"],
                    "importantQuotes": doc["importantQuotes"],
                    "generatedAtEpochMillis": int(time.time() * 1000),
                })
            except Exception as e:
                print(f"[{video_id}] Legacy summary copy not saved ({type(e).__name__}); the podcast is saved.")
            added += 1
            print(f"[{video_id}] Added ({doc['category']}, {doc['readingTimeMinutes']} min read).")
        except Exception as e:
            print(f"[{video_id}] Failed: {type(e).__name__}: {e}. Skipping.")

    print(f"{added} of {len(todo)} added or featured.")
    if added:
        firestore_svc.update_trending()
        firestore_svc.write_search_index(creators)
        firestore_svc.write_feeds(creators)


if __name__ == "__main__":
    args = sys.argv[1:]
    ids = [a for a in args if not a.startswith("--")]
    if not ids:
        print(__doc__)
        sys.exit(1)
    main(ids, apply="--apply" in args)
