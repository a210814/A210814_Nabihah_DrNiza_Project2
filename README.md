# A210814_NurNabihah_DrNiza_Project2 — MyKerja Project 2

## SDG Theme
**SDG 1: No Poverty**  
MyKerja helps jobseekers access income opportunities, apply with a proper resume, and communicate with companies. Companies can post jobs and manage applicants.

## Demo Accounts
- Jobseeker: `seeker@mykerja.com` / `123456`
- Company: `company@mykerja.com` / `123456`

## Project 2 Features Added

### 1. Room Database — Local Persistence
The app stores users, jobs, saved jobs, applications, resume file references, and chat messages locally using Room.

Important files:
- `data/Entities.kt`
- `data/UserDao.kt`
- `data/JobDao.kt`
- `data/ApplicationDao.kt`
- `data/MessageDao.kt`
- `data/MyKerjaDatabase.kt`
- `data/MyKerjaRepository.kt`

### 2. Resume Upload Required Before Apply
Jobseekers cannot apply directly without a resume. The Apply button on Home, Search Results, My Jobs, and Details opens a popup. The jobseeker must choose a PDF/DOC/DOCX resume from Google Drive or device file storage before the application proceeds.

Important files:
- `screen/ResumeApplyDialog.kt`
- `screen/HomeScreen.kt`
- `screen/SearchResultScreen.kt`
- `screen/MyJobsScreen.kt`
- `screen/DetailsScreen.kt`

### 3. Jobseeker and Company Messaging
Jobseekers can message a company before or after applying. Companies have a Messages tab in the bottom navigation and can reply to applicant messages.

Important files:
- `screen/MessagesScreen.kt`
- `screen/ChatScreen.kt`
- `data/MessageDao.kt`

### 4. Company Job Posting and Applicant Review
Company users can post, edit, and delete job posts. They can also view applicants, see uploaded resume file names, and update application status.

Important files:
- `screen/CompanyDashboardScreen.kt`
- `screen/PostJobScreen.kt`
- `screen/ApplicantsScreen.kt`

### 5. Firebase Firestore — Cloud Backup
The app includes Firestore backup code for posted jobs, applications, and messages. The code is safe: if Firebase is not configured yet, the app still runs locally without crashing.

Important file:
- `cloud/FirebaseCloudRepository.kt`

To activate Firestore:
1. Create a Firebase project.
2. Add Android app package: `com.example.a210814_nurnabihah_drniza_project2`.
3. Download `google-services.json`.
4. Put the file in the `app/` folder.
5. Open `app/build.gradle.kts` and uncomment:
   ```kotlin
   id("com.google.gms.google-services")
   ```
6. Sync Gradle and run the app again.

### 6. Internet REST API — Retrofit
The Live API Jobs screen fetches live job data from a public REST API using Retrofit. Jobseekers can import a live job into MyKerja and then view it in the normal details/apply flow.

Important files:
- `network/RemoteJobApi.kt`
- `screen/LiveJobsScreen.kt`

### 7. Sensor Integration — GPS Location
The GPS screen reads the phone location using the fused location provider. This demonstrates hardware sensor integration and supports nearby job searching.

Important file:
- `screen/LocationScreen.kt`

## Minimum 7 Screens
This project includes more than 7 screens:
1. Login
2. Register
3. Home
4. Search Results
5. Job Details
6. My Jobs
7. Messages
8. Chat
9. Live API Jobs
10. GPS Location
11. Profile
12. Career Assistant
13. SDG Support
14. Company Dashboard
15. Post Job
16. Applicants

## VSR Video Checklist
Show these in your Project 2 video:
1. Explain SDG 1 problem: job access and income stability.
2. Login as jobseeker.
3. Show Home, Search, Details, My Jobs, Messages, Live API Jobs, GPS Location.
4. Tap Apply and show that resume upload is required.
5. Upload resume and proceed apply.
6. Send message to company before/after applying.
7. Login as company, post a job, view applicants, and open Messages.
8. Show code briefly: Room database, Retrofit API, GPS location, Firestore repository.

## Notes for Live Q&A
You should be able to explain:
- Room: Entity → DAO → Repository → ViewModel → Compose screen.
- Resume flow: `ResumeApplyDialog` uses Android file picker, then `applyToJob(job, uri, fileName)` stores it in Room.
- API flow: `RemoteJobApi.kt` uses Retrofit; `LiveJobsScreen` calls `viewModel.loadRemoteJobs()`.
- Sensor flow: `LocationScreen` requests permission and reads GPS location.
- Firebase flow: `FirebaseCloudRepository` backs up jobs, applications, and messages to Firestore when Firebase is configured.
