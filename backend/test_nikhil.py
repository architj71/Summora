import os
from youtube_service import YouTubeService
from dotenv import load_dotenv

load_dotenv()
svc = YouTubeService()
info = svc.fetch_channel_info("UCnC8SAZzQiBGYVSKZ_S3y4Q")
uploads_id = info["uploadsPlaylistId"]
videos = svc.fetch_new_videos(uploads_id, [])
print("Found videos:", len(videos))
for v in videos:
    print(v["title"], v["duration"])
