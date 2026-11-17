import os
from dotenv import load_dotenv
from firestore_service import FirestoreService

load_dotenv()

def reset_db():
    try:
        firestore_svc = FirestoreService()
        
        # Delete all podcasts
        print("Deleting old podcasts...")
        podcasts = firestore_svc.db.collection("podcasts").stream()
        count = 0
        for doc in podcasts:
            doc.reference.delete()
            count += 1
        print(f"Deleted {count} old podcasts.")
        
        # Delete all summaries
        print("Deleting old summaries...")
        summaries = firestore_svc.db.collection("summaries").stream()
        count = 0
        for doc in summaries:
            doc.reference.delete()
            count += 1
        print(f"Deleted {count} old summaries.")
        
        # Delete all trending
        print("Deleting old trending...")
        trending = firestore_svc.db.collection("trending").stream()
        count = 0
        for doc in trending:
            doc.reference.delete()
            count += 1
        print(f"Deleted {count} old trending documents.")

        # The podcast index describes the podcasts just deleted, so drop it too.
        firestore_svc.invalidate_podcast_index()
        firestore_svc.delete_search_index()
        print("Deleted the podcast and search indexes (rebuilt on the next run).")

        print("Database reset complete. Ready to run main.py afresh.")
    except Exception as e:
        print(f"Failed to reset db: {e}")

if __name__ == "__main__":
    reset_db()
