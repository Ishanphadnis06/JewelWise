# JewelWise — Gemini AI Chatbot ("JewelWise AI") Setup & Verification Guide

## 1. Included Files (Exact Folder Structure)

### Backend (`Java 21` / `Spring Boot 4.1.2` / `Jackson 3`)
- `backend/src/main/java/com/jewelwise/chat/GeminiConfig.java` (New) — Reads `GEMINI_API_KEY` & `GEMINI_MODEL` (default `gemini-4-hydrogen`), timeouts, and bounded history/candidate limits.
- `backend/src/main/java/com/jewelwise/chat/ChatHistoryMessage.java` (New) — Validated multi-turn DTO (`user`/`assistant` roles only, max 800 chars).
- `backend/src/main/java/com/jewelwise/chat/ChatRequest.java` (Modified) — Backward-compatible 1-arg constructor plus bounded optional `history`.
- `backend/src/main/java/com/jewelwise/chat/ChatResponse.java` (Modified) — Backward-compatible 3-arg constructor plus `mode`, `aiPowered`, `model`, `recommendedItems`, `tradeoffSummary`, `followUpPrompts`, and `notice`.
- `backend/src/main/java/com/jewelwise/chat/ChatCatalogueService.java` (New) — Extracts multi-turn preferences, runs deterministic weighted scoring (`Budget 30%`, `Category 25%`, `Material 20%`, `Outfit 15%`, `Type 10%`), separates solid gold karatage from gold-plated finishes, and prepares a targeted MySQL candidate slice.
- `backend/src/main/java/com/jewelwise/chat/GeminiService.java` (New) — Server-side `java.net.http.HttpClient` + `x-goog-api-key` header + `systemInstruction` grounding + JSON schema structured output + timeout/auth/429/5xx error handling.
- `backend/src/main/java/com/jewelwise/chat/ChatService.java` (Modified) — Orchestrates history sanitization, Gemini consultation, strict ID validation against MySQL records, and seamless fallback responses.
- `backend/src/main/java/com/jewelwise/chat/ChatController.java` (Modified) — Passes validated `ChatRequest` (message + bounded history) to `ChatService`.
- `backend/src/main/resources/application-gemini.properties.example` (New) — Optional properties snippet (your existing `application.properties` with MySQL credentials is untouched).
- `backend/src/test/java/com/jewelwise/chat/ChatChatbotTests.java` (New) — JUnit 5 + MockMvc tests for validation, Gemini payload formatting, error fallbacks, ID hallucination filtering, multi-turn history, and solid-gold vs plated honesty.

### Frontend (`Vanilla JS` + `CSS`)
- `frontend/script.js` (Modified) — Appends global `initChatbotWidget()` mounted on all pages (`index.html`, `shop.html`, `recommend.html`, `cart.html`, `checkout.html`, `success.html`) with floating launcher, welcome + starter chips, XSS-escaped formatted text, verified product cards, retry button, Clear button, and bounded `sessionStorage` history.
- `frontend/style.css` (Modified) — Responsive JewelWise Purple / Ivory / Champagne styling for the chatbot launcher, expandable panel, product cards, and mobile drawer (`<= 640px`).
- `frontend/test/chat.test.js` (New) — Automated Node integration tests for the chatbot frontend.
- `.env.example` (Modified) — Adds `GEMINI_MODEL="gemini-4-hydrogen"` template.

## 2. Windows PowerShell Run & Test Commands

```powershell
# 1. Navigate to backend folder
cd C:\Users\ASUS\OneDrive\Desktop\JewelWise-final\JewelWise\JewelWise-Integrated\backend

# 2. Run all JUnit + MockMvc backend tests (uses H2 in-memory DB)
mvn test

# 3. Set Gemini environment variables cleanly (never commit keys)
$env:GEMINI_API_KEY="YOUR_GOOGLE_AI_STUDIO_API_KEY"
$env:GEMINI_MODEL="gemini-4-hydrogen"

# 4. Start Spring Boot backend on port 8080
mvn spring-boot:run
```

## 3. Manual Smoke Checks
1. Health check: `http://localhost:8080/api/health` -> `status: "UP"`, `availableProducts: 70`.
2. Open `http://localhost:5500/index.html`, click **JewelWise AI**, try: `"Gold rings under ₹15,000"`, followed by `"What about silver?"` and `"Tell me the difference between solid gold and gold-plated"`.
3. Verify `mode: "gemini"` & `aiPowered: true` in browser Network tab when `GEMINI_API_KEY` is set, and graceful `"Catalogue Mode"` fallback when the key is unset.
