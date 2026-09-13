import os
from dotenv import load_dotenv
load_dotenv()
from firestore_service import FirestoreService

def main():
    db_service = FirestoreService()
    db = db_service.db
    
    target_creator_id = "UCzwCEE_PchiBULMnAJqhGVg"
    print(f"Target Creator ID: {target_creator_id}")
    
    print("Fetching podcasts...")
    podcasts_ref = db.collection("podcasts")
    podcasts = list(podcasts_ref.stream())
    
    updated_count = 0
    for p in podcasts:
        data = p.to_dict()
        c_name = data.get("creatorName", "").lower()
        c_id = data.get("creatorId", "")
        
        if "raj shamani" in c_name:
            if c_id != target_creator_id:
                print(f"Updating podcast {p.id}")
                
                db.collection("podcasts").document(p.id).update({
                    "creatorId": target_creator_id
                })
                updated_count += 1
                
    print(f"Done. Updated {updated_count} podcasts.")
    
    print("Deleting old Raj Shamani creator (ID=1) if it exists...")
    doc_ref = db.collection("creators").document("1")
    doc = doc_ref.get()
    if doc.exists:
        data = doc.to_dict()
        if "raj shamani" in data.get("name", "").lower():
            doc_ref.delete()
            print("Deleted old Raj Shamani creator (ID=1).")
        else:
            print("ID=1 is not Raj Shamani. Did not delete.")
    else:
        print("Old Raj Shamani creator (ID=1) not found.")

if __name__ == "__main__":
    main()
