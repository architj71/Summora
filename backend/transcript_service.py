import os
import whisper
import yt_dlp
from youtube_transcript_api import YouTubeTranscriptApi
from youtube_transcript_api.formatters import TextFormatter

class TranscriptService:
    def __init__(self):
        self.formatter = TextFormatter()
        self.whisper_model = None

    def get_transcript(self, video_id, allow_whisper=False):
        print(f"[{video_id}] 1. Video ID received")
        print(f"[{video_id}] 2. Start transcript fetch")
        try:
            api = YouTubeTranscriptApi()
            transcript_list = api.list(video_id)
            # Try to find english first, if not available, grab the first one we can find
            try:
                transcript_obj = transcript_list.find_transcript(['en', 'en-US', 'en-GB'])
            except:
                # If english isn't found, just grab the first available transcript
                transcript_obj = next(iter(transcript_list))
                
            transcript = transcript_obj.fetch()
            print(f"[{video_id}] 3. Transcript fetch success (Language: {transcript_obj.language})")
            print(f"[{video_id}] 4. Number of transcript segments: {len(transcript)}")
            
            # Combine all segments into a single plain text
            text = " ".join([item.text for item in transcript])
            return text, 'youtube'
        except Exception as e:
            print(f"[{video_id}] 3. Transcript fetch failure: {type(e).__name__} - {str(e)}")
            if allow_whisper:
                print(f"[{video_id}] Falling back to Whisper...")
                return self._generate_whisper_transcript(video_id)
            else:
                print(f"[{video_id}] Skipping Whisper fallback as per allow_whisper=False.")
                return "", 'error'

    def _generate_whisper_transcript(self, video_id):
        audio_filename = f"{video_id}.m4a"
        try:
            ydl_opts = {
                'format': 'm4a/bestaudio/best',
                'outtmpl': audio_filename,
                'quiet': True,
                'no_warnings': True,
                'nopart': True, # Fixes WinError 32 on Windows renaming
            }
            print(f"[{video_id}] Downloading audio with yt-dlp...")
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                ydl.download([f"https://www.youtube.com/watch?v={video_id}"])

            if self.whisper_model is None:
                print("Loading Whisper 'base' model (this might take a moment)...")
                self.whisper_model = whisper.load_model("base")

            print(f"[{video_id}] Transcribing audio with Whisper...")
            result = self.whisper_model.transcribe(audio_filename, fp16=False)
            text = result["text"].strip()
            print(f"[{video_id}] Whisper transcription complete.")
            return text, 'whisper'
            
        except Exception as e:
            print(f"[{video_id}] Whisper fallback failed: {e}")
            return "", 'error'
        finally:
            if os.path.exists(audio_filename):
                try:
                    os.remove(audio_filename)
                except Exception as e:
                    print(f"Failed to cleanup audio file: {e}")
