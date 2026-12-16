# JewelWise — Chatbot Knowledge, Care & Help Centre Transfer Package

## Package Contents
Contains all 9 Phase 2 + Phase 3 chatbot files preserving exact relative paths:
- `backend/src/main/java/com/jewelwise/chat/JewelleryKnowledgeService.java`
- `backend/src/main/java/com/jewelwise/chat/ChatCatalogueService.java`
- `backend/src/main/java/com/jewelwise/chat/ChatService.java`
- `backend/src/main/java/com/jewelwise/chat/GeminiService.java`
- `backend/src/main/java/com/jewelwise/chat/GeminiConfig.java`
- `backend/src/main/resources/application-gemini.properties.example`
- `backend/src/test/java/com/jewelwise/chat/ChatChatbotTests.java`
- `frontend/script.js`
- `frontend/test/chat.test.js`

Metadata & validation docs at archive root:
- `PHASE3_MANIFEST.json` (SHA-256 checksums & exact byte sizes)
- `TRANSFER_README.md` (this guide)
- `VALIDATION_REPORT.md` (executed vs unexecuted verification summary)

## Installation Steps (Windows)
1. Back up your `JewelWise-Integrated` root folder.
2. Extract `JewelWise-Phase3-Chatbot-Knowledge-Help-Transfer.zip` into `JewelWise-Integrated` so `backend/` and `frontend/` update cleanly (preserving your `application.properties`, MySQL data, images, and cart/checkout files).
3. Run backend & frontend tests locally:
   ```powershell
   cd backend
   mvn test
   cd ..
   node --input-type=commonjs -e "process.chdir('frontend/test'); require('./chat.test.js');"
   ```
