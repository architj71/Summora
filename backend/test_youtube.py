import os
from youtube_service import YouTubeService
from dotenv import load_dotenv

load_dotenv()
svc = YouTubeService()
info = svc.fetch_channel_info("UCO_v50u444U-v4h9z1L9m-A")
print(info)
