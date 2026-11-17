import math

# Typical silent reading speed for non-fiction. Kept conservative because many readers
# are reading English as a second language.
WORDS_PER_MINUTE = 200


def _words(text):
    return len(str(text or "").split())


def page_word_count(podcast):
    """Words a reader sees on the summary page: About, summary sections, takeaways, action items, quotes and topics."""
    count = _words(podcast.get("tldr"))
    for section in podcast.get("summarySections") or []:
        count += _words(section.get("heading")) + _words(section.get("content"))
    count += sum(_words(t) for t in podcast.get("keyTakeaways") or [])
    count += sum(_words(a) for a in podcast.get("actionItems") or [])
    for quote in podcast.get("importantQuotes") or []:
        if isinstance(quote, dict):
            count += _words(quote.get("text")) + _words(quote.get("speaker"))
    count += sum(_words(t) for t in podcast.get("topics") or [])
    return count


def reading_time_minutes(podcast):
    """Minutes to read the whole summary page, rounded up, at least 1."""
    return max(1, math.ceil(page_word_count(podcast) / WORDS_PER_MINUTE))
