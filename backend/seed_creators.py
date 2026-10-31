import firebase_admin
from firebase_admin import credentials, firestore
import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv()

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

cred_path = resolve_service_account_path(os.getenv("FIREBASE_SERVICE_ACCOUNT_PATH"))
if not firebase_admin._apps:
    cred = credentials.Certificate(cred_path)
    firebase_admin.initialize_app(cred)
db = firestore.client()

creators = [
    {
        "name": "Raj Shamani",
        "channelId": "UCzwCEE_PchiBULMnAJqhGVg",
        "description": "Figuring Out with Raj Shamani",
        "isFeatured": True,
        "featuredOrder": 1
    },
    {
        "name": "Call Her Daddy",
        "channelId": "UCyGi3eCuxko37WB6uUr7LjA",
        "description": "Call Her Daddy podcast",
        "isFeatured": True,
        "featuredOrder": 2
    },
    {
        "name": "Nikhil Kamath",
        "channelId": "UCnC8SAZzQiBGYVSKZ_S3y4Q",
        "description": "WTF is with Nikhil Kamath",
        "isFeatured": True,
        "featuredOrder": 3
    },
    {
        "name": "Mel Robbins",
        "channelId": "UCk2U-Oqn7RXf-ydPqfSxG5g",
        "description": "The Mel Robbins Podcast",
        "isFeatured": True,
        "featuredOrder": 4
    },
    {
        "name": "Joe Rogan Experience",
        "channelId": "UCzQUP1qoWDoEbmsQxvdjxgQ",
        "description": "The Joe Rogan Experience",
        "isFeatured": True,
        "featuredOrder": 5
    },
    {
        "name": "Diary of a CEO",
        "channelId": "UCGq-a57w-aPwyi3pW7XLiHw",
        "description": "The Diary Of A CEO with Steven Bartlett",
        "isFeatured": True,
        "featuredOrder": 6
    },
    {
        "name": "The Ranveer Show",
        "channelId": "UCneyi-aYq4VIBYIAQgWmk_w",
        "description": "The Ranveer Show by BeerBiceps",
        "isFeatured": True,
        "featuredOrder": 7
    },
    {
        "name": "Crime Junkie",
        "channelId": "UCpRiMGGX2hM9zqv6FgXXbKg",
        "description": "Crime Junkie Podcast",
        "isFeatured": True,
        "featuredOrder": 8
    }
]

for creator in creators:
    # Use channelId as the document ID to prevent duplicates
    creator["id"] = creator["channelId"]
    creator["youtubeChannelId"] = creator["channelId"]
    db.collection("creators").document(creator["id"]).set(creator, merge=True)
    print(f"Seeded creator {creator['name']}")
