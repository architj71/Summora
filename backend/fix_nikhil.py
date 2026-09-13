import os
from dotenv import load_dotenv
load_dotenv()
from firestore_service import FirestoreService

def main():
    db_service = FirestoreService()
    db = db_service.db
    
    # Delete bad Nikhil Kamath
    bad_id = "UCixUKbAbj5dYgAYPP333lkA"
    doc_ref = db.collection("creators").document(bad_id)
    if doc_ref.get().exists:
        doc_ref.delete()
        print(f"Deleted bad Nikhil Kamath creator (ID: {bad_id})")
        
if __name__ == "__main__":
    main()
