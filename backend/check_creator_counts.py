import sys, os
from dotenv import load_dotenv
load_dotenv()
from firestore_service import FirestoreService

svc = FirestoreService()
creators = svc.get_configured_creators()
for creator in creators:
    cid = creator.get('id')
    name = creator.get('name')
    pods = list(svc.db.collection('podcasts').where('creatorId', '==', cid).stream())
    print(f"{name}: {len(pods)}")
