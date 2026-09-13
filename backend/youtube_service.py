import os
from googleapiclient.discovery import build
import isodate

class YouTubeService:
    def __init__(self):
        api_key = os.getenv("YOUTUBE_API_KEY")
        self.youtube = build("youtube", "v3", developerKey=api_key)

    def fetch_channel_info(self, channel_id):
        import time
        for attempt in range(3):
            try:
                response = self.youtube.channels().list(
                    part="snippet,statistics,contentDetails",
                    id=channel_id
                ).execute()
                break
            except Exception as e:
                print(f"Error fetching channel info (attempt {attempt+1}): {e}")
                if attempt == 2:
                    return None
                time.sleep(2)

        if not response.get("items"):
            return None

        item = response["items"][0]
        snippet = item["snippet"]
        statistics = item["statistics"]
        content_details = item["contentDetails"]

        return {
            "name": snippet.get("title", ""),
            "thumbnail": snippet.get("thumbnails", {}).get("high", {}).get("url", ""),
            "description": snippet.get("description", ""),
            "subscriberCount": statistics.get("subscriberCount", "0"),
            "uploadsPlaylistId": content_details.get("relatedPlaylists", {}).get("uploads", "")
        }

    def calculate_relevance_score(self, title, description, duration_sec):
        score = 0
        title_lower = title.lower()
        desc_lower = description.lower()
        
        if any(kw in title_lower for kw in ["podcast", "conversation", "interview", "episode"]):
            score += 3
            
        # Baseline score for long-form content on these dedicated channels
        if duration_sec > 25 * 60:
            score += 3
            
        if duration_sec > 45 * 60:
            score += 1
            
        if "timestamps" in desc_lower or "time stamps" in desc_lower or "chapters" in desc_lower:
            score += 2
            
        if " w/ " in title_lower or " with " in title_lower or "|" in title:
            score += 1
            
        if any(kw in title_lower for kw in ["shorts", "short", "#shorts"]):
            score -= 5
        if "trailer" in title_lower:
            score -= 5
        if "teaser" in title_lower:
            score -= 5
        if "clip" in title_lower:
            score -= 5
        if "highlight" in title_lower:
            score -= 5
            
        return score

    def fetch_new_videos(self, playlist_id, processed_video_ids, latest_published_at=None, max_scans=80):
        # Fetch up to max_scans videos using pagination
        new_video_ids = []
        next_page_token = None
        scanned_count = 0
        latest_scanned_published_at = None
        
        while scanned_count < max_scans:
            request = self.youtube.playlistItems().list(
                part="contentDetails,snippet",
                playlistId=playlist_id,
                maxResults=min(50, max_scans - scanned_count),
                pageToken=next_page_token
            )
            response = request.execute()
            
            items = response.get("items", [])
            if not items:
                break
                
            for item in items:
                video_id = item["contentDetails"]["videoId"]
                published_at = item["snippet"]["publishedAt"]
                if not latest_scanned_published_at or published_at > latest_scanned_published_at:
                    latest_scanned_published_at = published_at
                
                # Check incremental boundary
                if latest_published_at and published_at <= latest_published_at:
                    # We reached previously processed time boundary
                    return {
                        "videos": self._fetch_video_details(new_video_ids),
                        "latestScannedPublishedAt": latest_scanned_published_at
                    }
                
                scanned_count += 1
                if video_id not in processed_video_ids:
                    new_video_ids.append(video_id)
                    
                if scanned_count >= max_scans:
                    break
                    
            next_page_token = response.get("nextPageToken")
            if not next_page_token:
                break

        return {
            "videos": self._fetch_video_details(new_video_ids),
            "latestScannedPublishedAt": latest_scanned_published_at
        }
        
    def _fetch_video_details(self, video_ids):
        if not video_ids:
            return []
            
        # The videos().list API can handle max 50 ids at a time
        videos_data = []
        
        for i in range(0, len(video_ids), 50):
            chunk_ids = video_ids[i:i+50]
            videos_response = self.youtube.videos().list(
                part="snippet,statistics,contentDetails",
                id=",".join(chunk_ids)
            ).execute()
            
            for item in videos_response.get("items", []):
                snippet = item["snippet"]
                statistics = item["statistics"]
                content_details = item["contentDetails"]

                # Parse ISO 8601 duration
                duration_iso = content_details.get("duration", "PT0S")
                duration_sec = int(isodate.parse_duration(duration_iso).total_seconds())

                # Minimum 25 minutes constraint
                if duration_sec < 25 * 60:
                    continue
                    
                title = snippet.get("title", "")
                description = snippet.get("description", "")
                
                relevance_score = self.calculate_relevance_score(title, description, duration_sec)

                videos_data.append({
                    "youtubeVideoId": item["id"],
                    "title": title,
                    "description": description,
                    "thumbnail": snippet.get("thumbnails", {}).get("high", {}).get("url", ""),
                    "publishedAt": snippet.get("publishedAt", ""),
                    "viewCount": statistics.get("viewCount", "0"),
                    "likeCount": statistics.get("likeCount", "0"),
                    "duration": duration_sec,
                    "channelId": snippet.get("channelId", ""),
                    "channelName": snippet.get("channelTitle", ""),
                    "tags": snippet.get("tags", []),
                    "categoryId": snippet.get("categoryId", ""),
                    "baseRelevanceScore": relevance_score
                })
                
        return videos_data
