
import sys
import os
sys.path.append(os.path.dirname(os.path.abspath(__file__)))

def test_fetch():
    video_id = "2HIJlD46Kig"
    print(f"Testing transcript fetch for video ID: {video_id}")
    svc = TranscriptService()
    try:
        text, source = svc.get_transcript(video_id)
        print(f"\n--- Result ---")
        print(f"Source: {source}")
        print(f"Text length: {len(text)} characters")
        print(f"Preview (first 200 chars):\n{text[:200]}...")
    except Exception as e:
        print(f"Error testing transcript fetch: {e}")

if __name__ == "__main__":
    test_fetch()

