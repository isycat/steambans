# steambans

Steam VAC & Friends Checker - A Spring Boot application that checks Steam accounts for VAC bans and analyzes their friends lists.

## Features

- Check Steam accounts by vanity name, profile URL, or Steam ID
- View VAC ban status and history
- Analyze friends lists for VAC/game bans
- Filter friends by ban status
- Dark/light theme support

## Requirements

- Java 17 or higher
- Steam Web API Key (get one at https://steamcommunity.com/dev/apikey)

## Building

```bash
./gradlew build
```

## Running Locally

Set your Steam API key as an environment variable:

```bash
export STEAM_API_KEY=your-api-key-here
./gradlew bootRun
```

Then open http://localhost:8080 in your browser.

## Running with Docker (Jib)

Build and run the container image locally:

```bash
# Build to Docker daemon
./gradlew jibDockerBuild

# Run the container
docker run -p 8080:8080 -e STEAM_API_KEY=your-api-key-here steambans:latest
```

Build and push to a registry:

```bash
# Configure your registry in build.gradle.kts first, then:
./gradlew jib
```

## Configuration

The application uses the `STEAM_API_KEY` environment variable. Make sure to set it before running the application.

## API Endpoints

- `GET /` - Main web interface
- `GET /steamapi/**` - Proxy endpoint for Steam API calls (automatically includes your API key)

## Deployment to Google Cloud Run

This project includes a GitHub Actions workflow that automatically builds and deploys the application to Google Container Registry (GCR) for use with Google Cloud Run.

### Prerequisites

Before setting up the automated deployment, you need to configure both Google Cloud Platform and GitHub.

#### Google Cloud Platform Setup

1. **Create or select a GCP project**
   ```bash
   gcloud projects create steambans  # Or use existing project
   gcloud config set project steambans
   ```

2. **Enable required APIs**
   ```bash
   gcloud services enable iamcredentials.googleapis.com
   gcloud services enable containerregistry.googleapis.com
   gcloud services enable run.googleapis.com
   ```

3. **Create a service account for GitHub Actions**
   ```bash
   gcloud iam service-accounts create github-actions-gcr \
     --display-name="GitHub Actions GCR Deployer"
   ```

4. **Grant necessary permissions to the service account**
   ```bash
   # Permission to push to GCR
   gcloud projects add-iam-policy-binding steambans \
     --member="serviceAccount:github-actions-gcr@steambans.iam.gserviceaccount.com" \
     --role="roles/storage.admin"
   
   # Optional: Permission to deploy to Cloud Run
   gcloud projects add-iam-policy-binding steambans \
     --member="serviceAccount:github-actions-gcr@steambans.iam.gserviceaccount.com" \
     --role="roles/run.admin"
   ```

5. **Create a Workload Identity Pool**
   ```bash
   gcloud iam workload-identity-pools create "github-pool" \
     --project="steambans" \
     --location="global" \
     --display-name="GitHub Actions Pool"
   ```

6. **Create a Workload Identity Provider for GitHub**
   ```bash
   gcloud iam workload-identity-pools providers create-oidc "github-provider" \
     --project="steambans" \
     --location="global" \
     --workload-identity-pool="github-pool" \
     --display-name="GitHub Provider" \
     --attribute-mapping="google.subject=assertion.sub,attribute.actor=assertion.actor,attribute.repository=assertion.repository,attribute.repository_owner=assertion.repository_owner" \
     --attribute-condition="assertion.repository_owner=='isycat'" \
     --issuer-uri="https://token.actions.githubusercontent.com"
   ```

7. **Allow the GitHub Actions service account to impersonate the GCP service account**
   ```bash
   gcloud iam service-accounts add-iam-policy-binding \
     github-actions-gcr@steambans.iam.gserviceaccount.com \
     --project="steambans" \
     --role="roles/iam.workloadIdentityUser" \
     --member="principalSet://iam.googleapis.com/projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github-pool/attribute.repository/isycat/steambans"
   ```
   
   Replace `PROJECT_NUMBER` with your GCP project number (find it with `gcloud projects describe steambans --format="value(projectNumber)"`).

8. **Get the Workload Identity Provider resource name**
   ```bash
   gcloud iam workload-identity-pools providers describe "github-provider" \
     --project="steambans" \
     --location="global" \
     --workload-identity-pool="github-pool" \
     --format="value(name)"
   ```
   
   This will output something like: `projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github-pool/providers/github-provider`

#### GitHub Repository Setup

Configure the following secrets in your GitHub repository (Settings → Secrets and variables → Actions):

1. **`GCP_WORKLOAD_IDENTITY_PROVIDER`**
   - The full resource name from step 8 above
   - Format: `projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github-pool/providers/github-provider`

2. **`GCP_SERVICE_ACCOUNT`**
   - The email of the service account created in step 3
   - Format: `github-actions-gcr@steambans.iam.gserviceaccount.com`

3. **`STEAM_API_KEY`**
   - Your Steam Web API key (get one at https://steamcommunity.com/dev/apikey)
   - This will be passed to the container as an environment variable

### Deployment Workflow

The workflow (`.github/workflows/deploy-gcr.yml`) is triggered:
- Automatically on every push to the `main` branch
- Manually via the GitHub Actions UI (workflow_dispatch)

The workflow will:
1. Build the application using Gradle and Jib
2. Authenticate to GCP using Workload Identity Federation
3. Push the container image to `gcr.io/steambans/steambans`
4. Tag the image with both the git commit SHA and `latest`
5. Include the `STEAM_API_KEY` in the container environment

### Deploying to Cloud Run

After the image is pushed to GCR, you can deploy it to Cloud Run:

```bash
gcloud run deploy steambans \
  --image=gcr.io/steambans/steambans:latest \
  --platform=managed \
  --region=us-central1 \
  --allow-unauthenticated \
  --set-env-vars=STEAM_API_KEY=your-steam-api-key
```

Or set up continuous deployment from GCR to Cloud Run using the Google Cloud Console.
