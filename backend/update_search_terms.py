import re
from dotenv import load_dotenv
load_dotenv()
from firestore_service import FirestoreService

db = FirestoreService().db

def build_search_terms(*values):
    terms = set()
    for value in values:
        if not value:
            continue
        if isinstance(value, list):
            text = " ".join(str(item) for item in value)
        else:
            text = str(value)
        for token in re.findall(r"[a-z0-9]+", text.lower()):
            if len(token) >= 2:
                terms.add(token)
                # Add prefixes for partial/fuzzy search
                for i in range(2, len(token) + 1):
                    terms.add(token[:i])
    return sorted(terms)

def update_all_search_terms():
    podcasts_ref = db.collection("podcasts")
    docs = podcasts_ref.stream()
    count = 0
    for doc in docs:
        data = doc.to_dict()
        
        # Extract fields to index
        title = data.get("title", "")
        creator_name = data.get("creatorName", "")
        category = data.get("category", "")
        topics = data.get("topics", [])
        speaker = ""
        quotes = data.get("importantQuotes", [])
        if quotes and len(quotes) > 0:
            speaker = quotes[0].get("speaker", "")
            
        new_search_terms = build_search_terms(title, creator_name, category, topics, speaker)
        
        doc.reference.update({
            "searchTerms": new_search_terms
        })
        count += 1
        print(f"Updated searchTerms for podcast {count}")
        
    print(f"Finished updating {count} podcasts.")

if __name__ == "__main__":
    update_all_search_terms()
