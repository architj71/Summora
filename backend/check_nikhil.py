import os
from dotenv import load_dotenv
load_dotenv()
from googleapiclient.discovery import build

def main():
    api_key = os.getenv("YOUTUBE_API_KEY")
    youtube = build("youtube", "v3", developerKey=api_key)
    
    response = youtube.search().list(
        q="Nikhil Kamath",
        type="channel",
        part="snippet",
        maxResults=5
    ).execute()
    
    for item in response.get("items", []):
        print(f"{item['snippet']['title']} -> {item['snippet']['channelId']}")

if __name__ == "__main__":
    main()
