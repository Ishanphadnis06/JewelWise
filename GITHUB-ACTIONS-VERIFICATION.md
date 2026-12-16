# JewelWise GitHub Actions verification

The repository includes `.github/workflows/ci.yml`.

1. Extract this project and commit the complete project root to the GitHub repository.
2. Push to `main` (or `master`). A pull request targeting either branch also triggers the workflow.
3. In GitHub, open **Actions → JewelWise CI** and inspect the latest run.
4. A successful run verifies Java 21/Maven tests, frontend tests and JavaScript syntax, and initializes the MySQL 8.4 schema plus both migrations in an isolated CI database.
5. Download the `jewelwise-ci-results` artifact for the packaged backend and Maven Surefire reports.

The workflow is included in the project but is not considered executed until GitHub reports a completed green run. It does not use or require your local database credentials or Gemini API key. It does not deploy or host the application.
