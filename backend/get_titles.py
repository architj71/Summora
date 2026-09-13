import os
from dotenv import load_dotenv
from firestore_service import FirestoreService

load_dotenv()
fs = FirestoreService()
ids = ["-Lg2T5F-1nc", "0CrBPwS8OqU", "0TBjnUfulGw", "1S73MBFacFE"]
for vid in ids:
    doc = fs.get_podcast(vid)
    if doc:
        print(f"{doc.get('title')} (ID: {vid})")
    else:
        print(f"Unknown Title (ID: {vid})")
