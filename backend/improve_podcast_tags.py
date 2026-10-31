import re
from dotenv import load_dotenv

load_dotenv()
from firestore_service import FirestoreService

db = FirestoreService().db

CATEGORY_MAPPING = {
    "health & fitness": "Health",
    "mental health": "Health",
    "neuroscience": "Health",
    "behavioral science": "Health",
    "personal development": "Self-Help",
    "personal finance": "Finance",
    "economics": "Finance",
}

SPAM_TOPIC_KEYWORDS = {
    "podcast", "hindi podcast", "indian podcast", "english podcast", 
    "latest podcast", "trending podcast", "figuring out", "figuring out podcast",
    "shamani industries", "youtube", "video", "interview", "episode",
    "show", "the ranveer show", "trs", "trs clips"
}

def clean_topics(topics, creator_name=""):
    cleaned = []
    creator_lower = creator_name.lower().strip()
    for t in topics:
        if not t or not isinstance(t, str):
            continue
        tl = t.lower().strip()
        if tl in SPAM_TOPIC_KEYWORDS:
            continue
        if creator_lower and creator_lower in tl:
            continue
        if len(tl) < 2 or len(tl) > 35:
            continue
        # Deduplicate
        if not any(c.lower() == tl for c in cleaned):
            cleaned.append(t.strip().title())
    return cleaned

def infer_primary_category(title, existing_category, topics):
    cat_lower = (existing_category or "").lower().strip()
    if cat_lower in CATEGORY_MAPPING:
        return CATEGORY_MAPPING[cat_lower]

    # Valid standard categories
    valid_categories = {"Health", "Technology", "Self-Help", "Business", "Finance", "Science", "Sports", "True Crime", "Entertainment", "Politics", "Law", "Spirituality"}
    for vc in valid_categories:
        if cat_lower == vc.lower():
            return vc

    text = (title + " " + " ".join(topics)).lower()

    if any(k in text for k in ["health", "brain", "sleep", "doctor", "dr.", "diabetes", "longevity", "neuro", "mental health", "burnout", "anxiety", "sugar", "body", "diet", "fitness", "psychiatrist"]):
        return "Health"
    if any(k in text for k in ["artificial intelligence", "ai", "tech", "technology", "software", "solar", "batteries", "energy", "chips", "robot", "computing", "openai", "nvidia"]):
        return "Technology"
    if any(k in text for k in ["habit", "mindset", "productivity", "focus", "self-help", "personal growth", "happiness", "purpose", "discipline", "motivation", "life advice", "routine", "love", "relationship"]):
        return "Self-Help"
    if any(k in text for k in ["invest", "money", "wealth", "finance", "crypto", "bitcoin", "stock", "stocks", "rich", "crore", "real estate", "market"]):
        return "Finance"
    if any(k in text for k in ["business", "startup", "startups", "founder", "ceo", "entrepreneur", "scale", "company", "marketing"]):
        return "Business"
    if any(k in text for k in ["mma", "ufc", "fight", "sports", "football", "cricket"]):
        return "Sports"
    if any(k in text for k in ["murder", "crime", "investigation", "police", "arrest", "cbi"]):
        return "True Crime"

    return "General"

def enrich_tags(title, category, current_topics):
    text = (title + " " + category + " " + " ".join(current_topics)).lower()
    tags = list(current_topics)

    def add_if_not_present(tag):
        if not any(t.lower() == tag.lower() for t in tags):
            tags.append(tag)

    if category in ["Health", "Technology", "Self-Help", "Business", "Finance", "Sports"]:
        add_if_not_present(category)

    # Health check
    if any(k in text for k in ["health", "brain", "sleep", "doctor", "dr.", "diabetes", "longevity", "neuroscience", "mental health", "burnout", "anxiety", "diet", "fitness"]):
        add_if_not_present("Health")
        if "brain" in text or "neuro" in text:
            add_if_not_present("Neuroscience")
        if "sleep" in text:
            add_if_not_present("Sleep")
        if "mental health" in text or "anxiety" in text or "depression" in text:
            add_if_not_present("Mental Health")

    # Technology check
    if any(k in text for k in ["artificial intelligence", "ai", "tech", "technology", "software", "solar", "batteries", "energy", "robot", "computing", "openai"]):
        add_if_not_present("Technology")
        if "ai" in text or "artificial intelligence" in text:
            add_if_not_present("Artificial Intelligence")

    # Self-Help check
    if any(k in text for k in ["habit", "mindset", "productivity", "focus", "self-help", "personal growth", "happiness", "purpose", "discipline", "motivation", "routine"]):
        add_if_not_present("Self-Help")
        if "habit" in text:
            add_if_not_present("Habits")
        if "productivity" in text:
            add_if_not_present("Productivity")
        if "mindset" in text:
            add_if_not_present("Mindset")

    # Business check
    if any(k in text for k in ["business", "startup", "founder", "ceo", "entrepreneur", "marketing"]):
        add_if_not_present("Business")

    # Finance check
    if any(k in text for k in ["invest", "money", "wealth", "finance", "crypto", "bitcoin", "stocks"]):
        add_if_not_present("Finance")

    return tags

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
                for i in range(2, len(token) + 1):
                    terms.add(token[:i])
    return sorted(terms)

def update_podcasts():
    podcasts_ref = db.collection("podcasts")
    docs = list(podcasts_ref.stream())
    print(f"Total podcasts to inspect: {len(docs)}")

    updated_count = 0
    for doc in docs:
        data = doc.to_dict()
        title = data.get("title", "")
        old_cat = data.get("category", "")
        creator_name = data.get("creatorName", "")
        existing_topics = data.get("topics", [])

        # 1. Clean topics
        cleaned = clean_topics(existing_topics, creator_name)

        # 2. Infer clean category
        new_cat = infer_primary_category(title, old_cat, cleaned)

        # 3. Enrich topics with broad categories (Health, Technology, Self-Help, Business, Finance)
        enriched_topics = enrich_tags(title, new_cat, cleaned)

        # 4. Generate clean search terms (no 1000s of spam URL prefixes)
        quotes = data.get("importantQuotes", [])
        speaker = quotes[0].get("speaker", "") if quotes else ""
        new_search_terms = build_search_terms(title, creator_name, new_cat, enriched_topics, speaker)

        doc.reference.update({
            "category": new_cat,
            "topics": enriched_topics,
            "searchTerms": new_search_terms
        })

        updated_count += 1
        if updated_count % 25 == 0:
            print(f"Updated {updated_count}/{len(docs)} podcasts...")

    print(f"Done! Successfully updated all {updated_count} podcasts.")

if __name__ == "__main__":
    update_podcasts()
