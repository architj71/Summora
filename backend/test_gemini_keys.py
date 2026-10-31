import os
import sys
import google.generativeai as genai
from dotenv import load_dotenv

# Force UTF-8 encoding for Windows terminals to support emojis
if sys.stdout.encoding.lower() != 'utf-8':
    sys.stdout.reconfigure(encoding='utf-8')

def mask_key(key):
    if not key or len(key) < 10:
        return "***"
    return f"{key[:6]}...{key[-4:]}"

def test_keys():
    # Load .env file
    load_dotenv()
    
    results = {}
    print("Testing Gemini API Keys...\n")
    
    # We want to check up to 19 keys
    for i in range(1, 20):
        env_var = f"GEMINI_API_KEY_{i}"
        key = os.getenv(env_var)
        
        if not key:
            continue
            
        masked = mask_key(key)
        print(f"Testing {env_var:18} ({masked:15}) ... ", end="")
        
        try:
            genai.configure(api_key=key)
            model = genai.GenerativeModel('gemini-flash-latest')
            response = model.generate_content("Reply with exactly: OK")
            
            # If it didn't throw an exception, it worked
            if response.text:
                status = "✅ WORKING"
            else:
                status = "✅ WORKING (but empty response)"
                
        except Exception as e:
            error_msg = str(e).lower()
            if "429" in error_msg or "quota" in error_msg or "rate limit" in error_msg:
                status = "⚠️ 429 — QUOTA/RATE LIMIT"
            elif "403" in error_msg or "permission" in error_msg or "denied" in error_msg:
                status = "🚫 403 — PROJECT ACCESS DENIED"
            elif "401" in error_msg or "invalid" in error_msg:
                status = "❌ 401 — INVALID API KEY"
            else:
                # Capture a short portion of the unknown error
                short_error = str(e).splitlines()[0] if str(e) else type(e).__name__
                status = f"❌ OTHER ERROR: {short_error}"
                
        print(status)
        results[env_var] = status

    # Print summary
    print("\n" + "=" * 50)
    print("SUMMARY REPORT")
    print("=" * 50)
    
    if not results:
        print("No GEMINI_API_KEY_X variables found in .env!")
        return

    for var_name, status in results.items():
        print(f"{var_name:20} : {status}")
    print("=" * 50)

if __name__ == "__main__":
    test_keys()
