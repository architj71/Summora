import os
import time
import schedule
import re
from datetime import datetime
from dotenv import load_dotenv
from youtube_service import YouTubeService
from transcript_service import TranscriptService
from ai_service import AiService
from firestore_service import FirestoreService

# Load environment variables
load_dotenv()

SUMMARY_FIELDS = ["tldr", "summary", "keyTakeaways", "actionItems", "quotes", "topics"]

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
    all_processed_video_ids = firestore_svc.get_all_processed_video_ids()
    all_completed_video_ids = firestore_svc.get_completed_video_ids()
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

        # 2. Get already processed videos to avoid duplicates
        creator_processed_video_ids = firestore_svc.get_processed_video_ids(creator_id)
        # We only count fully completed podcasts towards the 35 limit
        creator_completed_video_ids = [vid for vid in creator_processed_video_ids if vid in all_completed_video_ids]
        valid_podcasts_count = len(creator_completed_video_ids)
        
        if valid_podcasts_count >= 35:
            print(f"Creator {creator.get('name')} already has {valid_podcasts_count} COMPLETED podcasts. Skipping.")
            continue

        latest_scanned_published_at = creator.get("latestScannedPublishedAt") or creator.get("latestProcessedPublishedAt")
        
        # If we still haven't hit the limit, ignore the last scanned date to dig deeper into their history
        if valid_podcasts_count < 35:
            latest_scanned_published_at = None

        # 3. Fetch new videos from YouTube
        # By passing all_completed_video_ids, we force fetch_new_videos to return videos that were FAILED previously.
        fetch_result = youtube_svc.fetch_new_videos(
            playlist_id=uploads_playlist_id, 
            processed_video_ids=all_completed_video_ids, 
            latest_published_at=latest_scanned_published_at,
            max_scans=80
        )
        new_videos = fetch_result["videos"]
        newest_scanned_published_at = fetch_result.get("latestScannedPublishedAt")
        print(f"Found {len(new_videos)} new video candidates for {creator.get('name')}")

        for video in new_videos:
            if valid_podcasts_count >= 35:
                print(f"Reached 35 podcasts for {creator.get('name')}. Stopping scan.")
                break
                
            video_id = video["youtubeVideoId"]
            safe_title = video['title'].encode('ascii', 'ignore').decode('ascii')

            if video_id in all_processed_video_ids:
                existing_podcast = firestore_svc.get_podcast(video_id)
                if existing_podcast and existing_podcast.get("summaryStatus") == "COMPLETED":
                    print(f"[{video_id}] Summary already COMPLETED. Skipping duplicate.")
                    continue
                else:
                    print(f"[{video_id}] Existing podcast has incomplete summary. Retrying generation...")
                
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
            valid_podcasts_count += 1
            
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
                "publishedAt": datetime.strptime(video["publishedAt"], "%Y-%m-%dT%H:%M:%SZ"),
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
                summary_data = ai_svc.generate_summary(transcript_text)

                if is_summary_complete(summary_data):
                    podcast_doc["category"] = summary_data.get("category", "General")
                    podcast_doc["topics"] = summary_data.get("topics", [])
                    
                    # Store the correct summary fields
                    podcast_doc["tldr"] = summary_data.get("tldr", "")
                    podcast_doc["summarySections"] = summary_data.get("summary", [])
                    
                    # Calculate reading time from tldr + summary content (assuming ~200 words per minute)
                    import math
                    word_count = len(podcast_doc["tldr"].split())
                    for section in podcast_doc["summarySections"]:
                        word_count += len(section.get("heading", "").split())
                        word_count += len(section.get("content", "").split())
                    
                    podcast_doc["readingTimeMinutes"] = max(1, math.ceil(word_count / 200.0))
                    
                    podcast_doc["keyTakeaways"] = summary_data.get("keyTakeaways", [])
                    podcast_doc["actionItems"] = summary_data.get("actionItems", [])
                    podcast_doc["importantQuotes"] = summary_data.get("quotes", [])
                    podcast_doc["summaryStatus"] = "COMPLETED"
                    podcast_doc["searchTerms"] = build_search_terms(
                        video["title"],
                        video["description"],
                        creator.get("name"),
                        podcast_doc["topics"],
                        podcast_doc["keyTakeaways"],
                    )
                    
                    # Save Summary Document for backwards compatibility if needed
                    summary_doc = {
                        "podcastId": video_id,
                        "tldr": summary_data.get("tldr", ""),
                        "summarySections": summary_data.get("summary", []),
                        "keyTakeaways": summary_data.get("keyTakeaways", []),
                        "actionItems": summary_data.get("actionItems", []),
                        "importantQuotes": summary_data.get("quotes", []),
                        "generatedAtEpochMillis": int(time.time() * 1000)
                    }
                    firestore_svc.save_summary(summary_doc)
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

        # Update scan cursor for incremental ingestion, even when scanned videos are rejected.
        if newest_scanned_published_at and (
            not latest_scanned_published_at or newest_scanned_published_at > latest_scanned_published_at
        ):
            creator["latestScannedPublishedAt"] = newest_scanned_published_at
            firestore_svc.save_creator(creator)

    # 7. Update Trending Collection
    print("Updating trending collection...")
    firestore_svc.update_trending()
    
    print("Job completed.")

if __name__ == "__main__":
    # Run once immediately on startup
    process_podcasts()
    
    # Schedule every 30 minutes
    schedule.every(30).minutes.do(process_podcasts)
    
    print("Scheduler running. Waiting for next job...")
    while True:
        schedule.run_pending()
        time.sleep(1)
