"""
Saves the app's Gemini API keys to Firestore (app_config/gemini, field `keys`).

The Android app no longer has the keys built in; it reads this document at runtime. Keys are
tried in the order given (first = primary). Run it again to add, remove or replace a key:
installed apps pick up the change within a few hours, or immediately after a key is rejected.

By default the keys are read from the project's local.properties, from GEMINI_API_KEY,
GEMINI_API_KEY_BACKUP, then GEMINI_API_KEY_3, GEMINI_API_KEY_4, ... Keys can also be passed
on the command line instead. Full keys are never printed.

Usage (from backend/):
    python set_gemini_keys.py                    # show what would be saved
    python set_gemini_keys.py --apply            # save it
    python set_gemini_keys.py --apply KEY1 KEY2  # save these keys instead
"""
import sys
from pathlib import Path

from dotenv import load_dotenv

from firestore_service import FirestoreService

LOCAL_PROPERTIES = Path(__file__).resolve().parent.parent / "local.properties"


def keys_from_local_properties():
    if not LOCAL_PROPERTIES.exists():
        return []
    values = {}
    for line in LOCAL_PROPERTIES.read_text(encoding="utf-8").splitlines():
        if "=" in line and not line.lstrip().startswith("#"):
            name, value = line.split("=", 1)
            values[name.strip()] = value.strip()
    names = ["GEMINI_API_KEY", "GEMINI_API_KEY_BACKUP"] + [f"GEMINI_API_KEY_{n}" for n in range(3, 11)]
    return [values[n] for n in names if values.get(n)]


def mask(key):
    return f"{key[:4]}...{key[-4:]}" if len(key) > 10 else "(too short?)"


def main(args):
    apply = "--apply" in args
    keys = [a.strip() for a in args if a != "--apply" and a.strip()] or keys_from_local_properties()
    keys = list(dict.fromkeys(keys))  # keep order, drop duplicates
    if not keys:
        print("No keys found. Pass them as arguments or add GEMINI_API_KEY... lines to local.properties.")
        return 1

    print(f"{len(keys)} key(s), in failover order:")
    for i, key in enumerate(keys, 1):
        print(f"  {i}. {mask(key)}")

    if not apply:
        print("\nNothing saved. Run again with --apply to save these keys to app_config/gemini.")
        return 0

    load_dotenv()
    svc = FirestoreService()
    svc.db.collection("app_config").document("gemini").set({"keys": keys})
    print("\nSaved to app_config/gemini.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
