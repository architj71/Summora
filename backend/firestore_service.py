import firebase_admin
from firebase_admin import credentials, firestore
import os
from pathlib import Path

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

    def get_processed_video_ids(self, creator_id):
        podcasts_ref = self.db.collection("podcasts").where("creatorId", "==", creator_id)
        docs = podcasts_ref.stream()
        processed_ids = set()
        for doc in docs:
            data = doc.to_dict()
            video_id = data.get("youtubeVideoId") or doc.id
            if video_id:
                processed_ids.add(video_id)
        return processed_ids

    def get_completed_video_ids(self):
        podcasts_ref = self.db.collection("podcasts").where("summaryStatus", "==", "COMPLETED")
        docs = podcasts_ref.stream()
        processed_ids = set()
        for doc in docs:
            data = doc.to_dict()
            video_id = data.get("youtubeVideoId") or doc.id
            if video_id:
                processed_ids.add(video_id)
        return processed_ids

    def get_all_processed_video_ids(self):
        podcasts_ref = self.db.collection("podcasts")
        docs = podcasts_ref.stream()
        processed_ids = set()
        for doc in docs:
            data = doc.to_dict()
            video_id = data.get("youtubeVideoId") or doc.id
            if video_id:
                processed_ids.add(video_id)
        return processed_ids

    def get_podcast(self, podcast_id):
        doc = self.db.collection("podcasts").document(podcast_id).get()
        if doc.exists:
            return doc.to_dict()
        return None

    def save_podcast(self, podcast_data):
        doc_id = podcast_data.get("id")
        self.db.collection("podcasts").document(doc_id).set(podcast_data, merge=True)
        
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
        # Simplistic initial logic: fetch latest podcasts and order by views.
        podcasts_ref = self.db.collection("podcasts").order_by("publishedAt", direction=firestore.Query.DESCENDING).limit(50)
        docs = podcasts_ref.stream()
        
        trending_list = []
        for doc in docs:
            data = doc.to_dict()
            data["id"] = data.get("id") or doc.id
            trending_list.append(data)
            
        # Sort by viewCount (descending)
        trending_list.sort(key=lambda x: int(x.get("viewCount", 0)), reverse=True)
        
        # Take top 10
        top_10 = trending_list[:10]
        
        # Keep the app-facing podcast flags and legacy trending collection in sync.
        previous_trending = self.db.collection("podcasts").where("isTrending", "==", True).stream()
        for doc in previous_trending:
            doc.reference.update({"isTrending": False})

        for podcast in top_10:
            podcast_id = podcast.get("id")
            if podcast_id:
                self.db.collection("podcasts").document(podcast_id).set({"isTrending": True}, merge=True)

        # Clear existing trending and repopulate
        trending_ref = self.db.collection("trending")
        for doc in trending_ref.stream():
            doc.reference.delete()
            
        for podcast in top_10:
            podcast_id = podcast.get("id")
            if podcast_id:
                trending_ref.document(podcast_id).set(podcast)
            
    def save_creator(self, creator_data):
        doc_id = creator_data.get("id")
        self.db.collection("creators").document(doc_id).set(creator_data, merge=True)
