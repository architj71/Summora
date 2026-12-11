import os
import time
import schedule
import re
from datetime import datetime, timezone
from dotenv import load_dotenv
from youtube_service import YouTubeService
from transcript_service import TranscriptService
from ai_service import AiService
from firestore_service import FirestoreService
from reading_time import reading_time_minutes

# Load environment variables
load_dotenv()

SUMMARY_FIELDS = ["tldr", "summary", "keyTakeaways", "actionItems", "quotes", "topics"]

# Stop ingesting new episodes for a creator once this many have COMPLETED summaries.
MAX_COMPLETED_PODCASTS_PER_CREATOR = 60
# How many of a creator's newest uploads to scan while they're below the limit.
DEEP_SCAN_UPLOADS = 1500

# How often the job runs. Creators post a few times a week at most, so every 3 hours keeps
# new summaries fresh while using a sixth of the Firestore reads and YouTube quota of 30 minutes.
RUN_INTERVAL_HOURS = 3

SPAM_TAGS = {
    "podcast", "hindi podcast", "indian podcast", "english podcast", 
    "latest podcast", "trending podcast", "figuring out", "figuring out podcast",
    "shamani industries", "youtube", "video", "interview", "episode", "show"
}

def clean_topics(tags, creator_name=""):
    cleaned = []
    creator_lower = (creator_name or "").lower().strip()
    for t in (tags or []):
        if not t or not isinstance(t, str):
            continue
        tl = t.lower().strip()
        if tl in SPAM_TAGS or (creator_lower and creator_lower in tl):
            continue
        if 2 <= len(tl) <= 30 and not any(c.lower() == tl for c in cleaned):
            cleaned.append(t.strip().title())
    return cleaned[:6]

def infer_clean_category(title, tags=None):
    text = (title + " " + " ".join(tags or [])).lower()
    if any(k in text for k in ["health", "brain", "sleep", "doctor", "dr.", "diabetes", "longevity", "neuro", "mental health", "burnout", "anxiety", "sugar", "diet", "fitness"]):
        return "Health"
    if any(k in text for k in ["artificial intelligence", "ai", "tech", "technology", "software", "solar", "batteries", "energy", "chips", "robot", "computing"]):
        return "Technology"
    if any(k in text for k in ["habit", "mindset", "productivity", "focus", "self-help", "personal growth", "happiness", "purpose", "discipline", "motivation"]):
        return "Self-Help"
    if any(k in text for k in ["invest", "money", "wealth", "finance", "crypto", "bitcoin", "stocks"]):
        return "Finance"
    if any(k in text for k in ["business", "startup", "founder", "ceo", "entrepreneur", "marketing"]):
        return "Business"
    if any(k in text for k in ["mma", "ufc", "fight", "sports"]):
        return "Sports"
    return "General"

def build_search_terms(*values):
    terms = set()
    for value in values:
        if not value:
            continue
        if isinstance(value, list):
            text = " ".join(str(item) for item in value)
        else:
            text = str(value)
        for token in re.findall(r"[a-z0-9]+", text.lower()):
            if len(token) >= 2:
                terms.add(token)
                for i in range(2, len(token) + 1):
                    terms.add(token[:i])
    return sorted(terms)

def is_summary_complete(summary_data):
    return all(summary_data.get(field) for field in SUMMARY_FIELDS)

def process_podcasts():
    print("Starting podcast processing job...")
    
    # Initialize services
    try:
        firestore_svc = FirestoreService()
        youtube_svc = YouTubeService()
        transcript_svc = TranscriptService()
        ai_svc = AiService()
    except Exception as e:
        print(f"Failed to initialize services: {e}")
        return

    # 1. Fetch configured creators from Firestore
    creators = firestore_svc.get_configured_creators()
    # One read of the podcast index (a full scan only when it's missing or a day old).
    all_processed_video_ids, all_completed_video_ids, video_ids_by_creator, index_rebuilt = (
        firestore_svc.load_podcast_index()
    )
    archived_video_ids = firestore_svc.archived_video_ids()
    featured_video_ids = firestore_svc.featured_video_ids()
    saved_podcasts = 0
    print(f"Found {len(creators)} creators in Firestore.")

    for creator in creators:
        creator_id = creator.get("id")
        channel_id = creator.get("youtubeChannelId") or creator.get("channelId")
        
        if not channel_id:
            continue

        print(f"Processing creator: {creator.get('name')}")

        # Ensure creator stats/info are up to date
        channel_info = youtube_svc.fetch_channel_info(channel_id)
        if channel_info:
            creator["subscriberCount"] = channel_info["subscriberCount"]
            creator["imageUrl"] = channel_info["thumbnail"]
            
            # Generate premium editorial bio if not present
            if not creator.get("description"):
                raw_description = channel_info.get("description", "")
                creator["description"] = ai_svc.generate_creator_bio(raw_description)
            
            firestore_svc.save_creator(creator)
            uploads_playlist_id = channel_info.get("uploadsPlaylistId")
        else:
            print(f"Could not fetch channel info for channel ID {channel_id}")
            continue

        if not uploads_playlist_id:
            continue

        # 2. Get already processed videos to avoid duplicates.
        # The limit counts COMPLETED podcasts still shown in the app (archived ones don't count,
        # nor do featured ones hand-picked with ingest_videos.py).
        creator_processed_video_ids = video_ids_by_creator.get(creator_id, set())
        active_count = sum(
            1 for vid in creator_processed_video_ids
            if vid in all_completed_video_ids and vid not in archived_video_ids and vid not in featured_video_ids
        )
        at_limit = active_count >= MAX_COMPLETED_PODCASTS_PER_CREATOR

        latest_scanned_published_at = creator.get("latestScannedPublishedAt") or creator.get("latestProcessedPublishedAt")

        # Below the limit: ignore the scan cursor to dig deeper into their history and fill up.
        # At the limit: only uploads since the last scan can join the newest-N window, so keep the
        # cursor. New podcasts are added and the oldest ones archived after the loop.
        if not at_limit:
            latest_scanned_published_at = None

        # 3. Fetch new videos from YouTube
        # By passing all_completed_video_ids, we force fetch_new_videos to return videos that were FAILED previously.
        fetch_result = youtube_svc.fetch_new_videos(
            playlist_id=uploads_playlist_id, 
            processed_video_ids=all_completed_video_ids, 
            latest_published_at=latest_scanned_published_at,
            # Below the limit, look far back: some channels (e.g. Nikhil Kamath) post dozens of
            # shorts per full episode, so the newest 80 uploads may hold only 1-2 episodes.
            # Playlist pages cost 1 YouTube API unit per 50 uploads, so a deep scan is cheap.
            max_scans=DEEP_SCAN_UPLOADS if not at_limit else 200
        )
        new_videos = fetch_result["videos"]
        newest_scanned_published_at = fetch_result.get("latestScannedPublishedAt")
        print(f"Found {len(new_videos)} new video candidates for {creator.get('name')}")

        # At the limit, anything older than the oldest podcast we keep would be archived straight
        # away, so it's skipped before spending a transcript fetch and an AI summary on it.
        oldest_kept_published_at = None
        if at_limit and new_videos:
            kept = [
                p for p in firestore_svc.get_creator_podcasts(creator_id)
                if p["status"] == "COMPLETED" and not p["archived"] and not p["featured"]
            ][:MAX_COMPLETED_PODCASTS_PER_CREATOR]
            if kept:
                oldest_kept_published_at = kept[-1]["publishedAt"]

        added_completed = 0
        for video in new_videos:
            if not at_limit and active_count >= MAX_COMPLETED_PODCASTS_PER_CREATOR:
                print(f"Reached {MAX_COMPLETED_PODCASTS_PER_CREATOR} podcasts for {creator.get('name')}. Stopping scan.")
                break
            if added_completed >= MAX_COMPLETED_PODCASTS_PER_CREATOR:
                break  # never add more than one limit's worth in a single run

            try:
                video_id = video["youtubeVideoId"]
                safe_title = video['title'].encode('ascii', 'ignore').decode('ascii')

                if video_id in all_processed_video_ids:
                    existing_podcast = firestore_svc.get_podcast(video_id)
                    if existing_podcast and existing_podcast.get("summaryStatus") == "COMPLETED":
                        print(f"[{video_id}] Summary already COMPLETED. Skipping duplicate.")
                        continue
                    else:
                        print(f"[{video_id}] Existing podcast has incomplete summary. Retrying generation...")
                
                published_dt = datetime.strptime(video["publishedAt"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
                if oldest_kept_published_at and published_dt <= oldest_kept_published_at:
                    print(f"[{video_id}] Older than the {MAX_COMPLETED_PODCASTS_PER_CREATOR} podcasts kept for this creator. Skipping.")
                    continue

                base_relevance = video["baseRelevanceScore"]
            
                print(f"Evaluating: {safe_title} (Base Score: {base_relevance})")
            
                # If base score is too low to possibly meet threshold even with transcript, skip API call
                if base_relevance < 3:
                    print(f"[{video_id}] Base relevance score {base_relevance} too low. Skipping.")
                    continue

                # 4. Fetch transcript
                transcript_text, source = transcript_svc.get_transcript(video_id)
                available = bool(transcript_text)
            
                total_relevance = base_relevance + (2 if available else 0)
            
                if total_relevance < 5:
                    print(f"[{video_id}] Total relevance score {total_relevance} < 5. Skipping.")
                    continue
                
                print(f"[{video_id}] Processing as valid podcast (Total Score: {total_relevance})")
            
                if available:
                    if source == 'whisper':
                        print(f"[{video_id}] Cleaning Whisper transcript...")
                        transcript_text = ai_svc.clean_transcript(transcript_text)
                    
                    # Chunk the transcript into ~400 word chunks for AI retrieval
                    words = transcript_text.split()
                    chunk_size = 400
                    chunks = [" ".join(words[i:i + chunk_size]) for i in range(0, len(words), chunk_size)]
                
                    print(f"[{video_id}] Saving {len(chunks)} transcript chunks to Firestore...")
                    firestore_svc.save_transcript_chunks(video_id, chunks)
            
                # Prepare podcast document
                podcast_doc = {
                    "id": video_id,
                    "creatorId": creator_id,
                    "creatorName": creator.get("name"),
                    "youtubeVideoId": video_id,
                    "youtubeUrl": f"https://www.youtube.com/watch?v={video_id}",
                    "title": video["title"],
                    "description": video["description"],
                    "thumbnailUrl": video["thumbnail"],
                    "publishedAt": published_dt,
                    "durationSeconds": video["duration"],
                    "viewCount": video["viewCount"],
                    "likeCount": video["likeCount"],
                    "transcriptAvailable": available,
                    "searchTerms": build_search_terms(video["title"], video["description"], creator.get("name"), video["tags"]),
                    "isTrending": False
                }

                # 5. Generate AI Summary if transcript exists
                if available and transcript_text:
                    print(f"[{video_id}] Generating AI summary...")
                    summary_data = ai_svc.generate_summary(
                        transcript_text,
                        video_title=video["title"],
                        video_description=video["description"],
                        creator_name=creator.get("name", ""),
                    )

                    if is_summary_complete(summary_data):
                        podcast_doc["category"] = summary_data.get("category", "General")
                        podcast_doc["topics"] = summary_data.get("topics", [])
                    
                        # Store the correct summary fields
                        podcast_doc["tldr"] = summary_data.get("tldr", "")
                        podcast_doc["summarySections"] = summary_data.get("summary", [])
                    
                        podcast_doc["keyTakeaways"] = summary_data.get("keyTakeaways", [])
                        podcast_doc["actionItems"] = summary_data.get("actionItems", [])
                        podcast_doc["importantQuotes"] = summary_data.get("quotes", [])

                        # Reading time covers everything on the summary page, not just the summary sections.
                        podcast_doc["readingTimeMinutes"] = reading_time_minutes(podcast_doc)
                        podcast_doc["summaryStatus"] = "COMPLETED"
                        podcast_doc["searchTerms"] = build_search_terms(
                            video["title"],
                            video["description"],
                            creator.get("name"),
                            podcast_doc["topics"],
                            podcast_doc["keyTakeaways"],
                        )
                    
                        # Legacy copy in the `summaries` collection (the app doesn't read it). Saved after
                        # the podcast below, so a failure here can't lose the summary.
                        summary_doc = {
                            "podcastId": video_id,
                            "tldr": summary_data.get("tldr", ""),
                            "summarySections": summary_data.get("summary", []),
                            "keyTakeaways": summary_data.get("keyTakeaways", []),
                            "actionItems": summary_data.get("actionItems", []),
                            "importantQuotes": summary_data.get("quotes", []),
                            "generatedAtEpochMillis": int(time.time() * 1000)
                        }
                    else:
                        print(f"[{video_id}] AI summary incomplete. Saving podcast with FAILED summary status.")
                        podcast_doc["category"] = infer_clean_category(video["title"], video.get("tags"))
                        podcast_doc["topics"] = clean_topics(video.get("tags"), creator.get("name"))
                        podcast_doc["tldr"] = ""
                        podcast_doc["summarySections"] = []
                        podcast_doc["readingTimeMinutes"] = 0
                        podcast_doc["keyTakeaways"] = []
                        podcast_doc["actionItems"] = []
                        podcast_doc["importantQuotes"] = []
                        podcast_doc["summaryStatus"] = "FAILED"
                else:
                    podcast_doc["category"] = infer_clean_category(video["title"], video.get("tags"))
                    podcast_doc["topics"] = clean_topics(video.get("tags"), creator.get("name"))
                    podcast_doc["tldr"] = ""
                    podcast_doc["summarySections"] = []
                    podcast_doc["readingTimeMinutes"] = 0
                    podcast_doc["keyTakeaways"] = []
                    podcast_doc["actionItems"] = []
                    podcast_doc["importantQuotes"] = []
                    podcast_doc["summaryStatus"] = "FAILED"

                # 6. Save Podcast Document
                print(f"[{video_id}] Saving podcast doc to Firestore with category: {podcast_doc.get('category')}")
                firestore_svc.save_podcast(podcast_doc)
                all_processed_video_ids.add(video_id)
                saved_podcasts += 1
                if podcast_doc["summaryStatus"] == "COMPLETED":
                    active_count += 1
                    added_completed += 1
                    try:
                        firestore_svc.save_summary(summary_doc)
                    except Exception as e:
                        print(f"[{video_id}] Legacy summary copy not saved ({type(e).__name__}); the podcast is saved.")
            except Exception as e:
                # One video failing (e.g. a network timeout) must not stop the whole run.
                # It wasn't saved, so the next run picks it up again.
                print(f"[{video.get('youtubeVideoId')}] Failed: {type(e).__name__}: {e}. Skipping to the next video.")
                continue

        # Keep only the newest MAX completed podcasts browsable; archive older ones
        # (kept for Saved/History links and Ask AI, hidden from browsing).
        if active_count > MAX_COMPLETED_PODCASTS_PER_CREATOR:
            archived_now = firestore_svc.archive_beyond_limit(creator_id, MAX_COMPLETED_PODCASTS_PER_CREATOR)
            archived_video_ids.update(archived_now)
            if archived_now:
                print(f"Archived {len(archived_now)} older podcasts for {creator.get('name')}: {', '.join(archived_now)}")

        # Update scan cursor for incremental ingestion, even when scanned videos are rejected.
        if newest_scanned_published_at and (
            not latest_scanned_published_at or newest_scanned_published_at > latest_scanned_published_at
        ):
            creator["latestScannedPublishedAt"] = newest_scanned_published_at
            firestore_svc.save_creator(creator)

    # 7. Update trending flags. View counts are only stored when a podcast is saved, so the
    # ranking can only change after new podcasts (or after the daily index rebuild, which
    # also catches podcasts added by other scripts).
    if saved_podcasts or index_rebuilt:
        print("Updating trending podcasts...")
        firestore_svc.update_trending()
    else:
        print("No new podcasts this run. Trending unchanged.")

    # 8. Update the app's search index (one document the app reads instead of every podcast).
    # Only written when podcasts or creator details changed.
    try:
        firestore_svc.write_search_index(creators)
    except Exception as e:
        print(f"Failed to update the search index (the app keeps the previous one): {e}")

    # 9. Update the small Home and creator feeds the app's lists read (only changed ones are written).
    try:
        firestore_svc.write_feeds(creators)
    except Exception as e:
        print(f"Failed to update the feeds (the app keeps the previous ones): {e}")
    
    print("Job completed.")

if __name__ == "__main__":
    # Run once immediately on startup
    process_podcasts()
    
    schedule.every(RUN_INTERVAL_HOURS).hours.do(process_podcasts)
    
    print("Scheduler running. Waiting for next job...")
    while True:
        schedule.run_pending()
        time.sleep(1)
