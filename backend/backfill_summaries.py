import os
import time
import re
import math
import functools
from dotenv import load_dotenv
from ai_service import AiService
from firestore_service import FirestoreService

print = functools.partial(print, flush=True)

load_dotenv()

SUMMARY_FIELDS = ["tldr", "summary", "keyTakeaways", "actionItems", "quotes", "topics"]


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


def is_metadata_complete(podcast_doc):
    required_fields = [
        "tldr",
        "summarySections",
        "keyTakeaways",
        "actionItems",
        "importantQuotes",
        "topics",
    ]

    for field in required_fields:
        val = podcast_doc.get(field)
        if not val:
            return False

    return True


def is_summary_complete(summary_data):
    return all(summary_data.get(field) for field in SUMMARY_FIELDS)


def backfill():
    print("Starting backfill job...")

    try:
        firestore_svc = FirestoreService()
        ai_svc = AiService()
    except Exception as e:
        print(f"Failed to initialize services: {e}")
        return

    podcasts_ref = firestore_svc.db.collection("podcasts")
    podcasts = list(podcasts_ref.stream())

    for doc in podcasts:
        podcast_doc = doc.to_dict()

        video_id = (
            podcast_doc.get("id")
            or podcast_doc.get("youtubeVideoId")
            or doc.id
        )

        podcast_doc["id"] = video_id
        podcast_doc["youtubeVideoId"] = (
            podcast_doc.get("youtubeVideoId") or video_id
        )

        # Skip podcasts that already have all summary data
        if is_metadata_complete(podcast_doc):
            print(f"[{video_id}] Metadata complete. Skipping.")
            continue

        print(f"[{video_id}] Metadata incomplete. Checking for transcript...")

        # Check if transcript chunks exist
        chunks_ref = (
            podcasts_ref
            .document(video_id)
            .collection("transcript_chunks")
            .order_by("index")
        )

        chunks = [
            c.to_dict().get("text", "")
            for c in chunks_ref.stream()
        ]

        transcript_text = " ".join(chunks)

        if not transcript_text:
            print(
                f"[{video_id}] No transcript chunks found. "
                "Attempting to fetch from YouTube..."
            )

            from transcript_service import TranscriptService

            transcript_svc = TranscriptService()
            fetched_text, source = transcript_svc.get_transcript(video_id)

            if fetched_text:
                if source == "whisper":
                    fetched_text = ai_svc.clean_transcript(fetched_text)

                transcript_text = fetched_text

                # Save chunks for future
                words = transcript_text.split()
                chunk_size = 400

                new_chunks = [
                    " ".join(words[i:i + chunk_size])
                    for i in range(0, len(words), chunk_size)
                ]

                firestore_svc.save_transcript_chunks(
                    video_id,
                    new_chunks
                )

        if not transcript_text:
            print(
                f"[{video_id}] No transcript available. "
                "Cannot backfill."
            )
            continue

        print(f"[{video_id}] Generating new summary...")

        try:
            summary_data = ai_svc.generate_summary(transcript_text)

            if not is_summary_complete(summary_data):
                print(
                    f"[{video_id}] Generated summary was incomplete. "
                    "Leaving existing metadata untouched."
                )
                continue

            # Update summary data
            podcast_doc["category"] = summary_data.get(
                "category",
                podcast_doc.get("category", "General")
            )

            podcast_doc["topics"] = summary_data.get("topics", [])
            podcast_doc["tldr"] = summary_data.get("tldr", "")
            podcast_doc["summarySections"] = summary_data.get("summary", [])
            podcast_doc["keyTakeaways"] = summary_data.get(
                "keyTakeaways", []
            )
            podcast_doc["actionItems"] = summary_data.get(
                "actionItems", []
            )
            podcast_doc["importantQuotes"] = summary_data.get(
                "quotes", []
            )

            # Replace the old/fetched tags with AI-generated tags
            podcast_doc["tags"] = summary_data.get("tags", [])

            # Calculate reading time
            word_count = len(podcast_doc["tldr"].split())

            for section in podcast_doc["summarySections"]:
                word_count += len(
                    section.get("heading", "").split()
                )
                word_count += len(
                    section.get("content", "").split()
                )

            podcast_doc["readingTimeMinutes"] = max(
                1,
                math.ceil(word_count / 200.0)
            )

            podcast_doc["summaryStatus"] = "COMPLETED"
            podcast_doc["transcriptAvailable"] = True

            podcast_doc["searchTerms"] = build_search_terms(
                podcast_doc.get("title"),
                podcast_doc.get("description"),
                podcast_doc.get("creatorName"),
                podcast_doc["topics"],
                podcast_doc["keyTakeaways"],
            )

            summary_doc = {
                "podcastId": video_id,
                "tldr": summary_data.get("tldr", ""),
                "summarySections": summary_data.get("summary", []),
                "keyTakeaways": summary_data.get("keyTakeaways", []),
                "actionItems": summary_data.get("actionItems", []),
                "importantQuotes": summary_data.get("quotes", []),
                "generatedAtEpochMillis": int(time.time() * 1000),
            }

            firestore_svc.save_podcast(podcast_doc)
            firestore_svc.save_summary(summary_doc)

            print(
                f"[{video_id}] Successfully backfilled and saved."
            )

        except Exception as e:
            print(f"[{video_id}] Failed to generate summary: {e}")

    print("Backfill completed.")


if __name__ == "__main__":
    backfill()