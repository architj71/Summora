# Summora 🎙️✨

### Turn podcasts into 5-minute reads.

Summora uses AI to turn long-form podcasts into concise, engaging summaries — so you can discover ideas, learn faster, and keep up with more of the podcasts you love.

**Less time listening. More ideas understood.**

---

## ✨ Why Summora?

### 🎧 Too many podcasts. Too little time.

A great podcast can take an hour or more to finish. Summora helps you get the important ideas in minutes.

- ⚡ **5-minute reads** — Get the key ideas from long episodes without listening to the entire conversation.
- 🧠 **AI-powered summaries** — Understand the arguments, insights, frameworks, and lessons that matter.
- 💬 **Ask AI** — Ask questions about an episode and explore its ideas further.
- 🔖 **Save what matters** — Build a personal library of episodes worth coming back to.
- 👤 **Follow creators** — Keep up with the creators and podcasts you care about.
- 🔍 **Discover more** — Explore podcasts across topics, categories, and creators.

---

## 📱 Experience Summora

<p align="center">
  <img src="app/src/main/res/drawable/summora_onb1.png" alt="Discover Podcasts" width="30%" />
  &nbsp;&nbsp;&nbsp;
  <img src="app/src/main/res/drawable/summora_onb2.png" alt="Read Summaries" width="30%" />
  &nbsp;&nbsp;&nbsp;
  <img src="app/src/main/res/drawable/summora_onb3.png" alt="Ask AI" width="30%" />
</p>

---

## 🚀 Built for curious minds

Summora is for people who love learning but don't always have an hour to spare.

Whether you're interested in:

**Business · Technology · Science · Self-improvement · Psychology · Entrepreneurship · More**

Summora helps turn your podcast backlog into something you can actually keep up with.

> **One podcast. Five minutes. The ideas that matter.**

---

## 🌟 A simpler way to learn from podcasts

**Discover → Read → Understand → Explore**

Instead of digging through long episodes or transcripts, Summora gives you a focused way to understand what an episode is really about.

Read the summary.  
Save the ideas you want to remember.  
Ask AI when you want to go deeper.  
Then move on to the next episode.

---

## 🛠️ Tech Stack

Summora combines a native Android application with an automated AI-powered content pipeline.

### Android

- **Kotlin**
- **Jetpack Compose**
- **Clean Architecture**
- **MVVM**
- **Dagger Hilt**
- **Kotlin Coroutines & Flows**
- **Firebase Authentication**
- **Cloud Firestore**
- **Room**
- **Firebase App Check + Play Integrity**

### AI & Data Pipeline

- **Python 3**
- **Google Gemini**
- **YouTube Data API v3**
- **YouTube Transcript API**
- **Firebase Admin SDK**
- Automated transcript processing and AI summarization
- API-key failover and rate-limit handling

---

## 📂 Project Structure

```text
Summora/
├── app/                  # Android application, UI and ViewModels
├── backend/              # AI summarization and content ingestion
├── core/                 # Shared models and common utilities
├── data/                 # Repositories, Firebase, Room and data sources
├── domain/               # Use cases and repository interfaces
└── firestore.rules       # Firestore security rules
```

---

## ⚙️ Setup Instructions

### 1. Android Application
1. Add your `google-services.json` file to the `app/` directory.
2. Build and run the app in **Android Studio**.

### 2. Python Backend (Data Pipeline)
1. Navigate to the backend directory:
   ```bash
   cd backend
   ```
2. Create a virtual environment and install dependencies:
   ```bash
   python -m venv venv
   source venv/bin/activate  # On Windows: venv\Scripts\activate
   pip install -r requirements.txt
   ```
3. Set up your `.env` file in the `backend/` directory:
   ```env
   YOUTUBE_API_KEY=your_youtube_api_key
   GEMINI_API_KEY_1=your_primary_gemini_key
   # You can add GEMINI_API_KEY_2 up to 10 for automatic failover
   FIREBASE_SERVICE_ACCOUNT_PATH=firebase/serviceAccountKey.json
   ```
4. Place your Firebase credentials in `backend/firebase/serviceAccountKey.json`.
5. Run the ingestion script:
   ```bash
   python run_once.py
   ```
