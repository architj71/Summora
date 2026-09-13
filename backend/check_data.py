import os
from dotenv import load_dotenv
from firestore_service import FirestoreService

load_dotenv()
firestore_svc = FirestoreService()
podcasts = list(firestore_svc.db.collection("podcasts").stream())
print(f"Total podcasts in Firestore: {len(podcasts)}")
for p in podcasts:
    data = p.to_dict()
    print(f"- {data.get('creatorName')}: {data.get('title')}")
