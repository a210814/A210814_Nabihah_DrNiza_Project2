package com.example.a210814_nurnabihah_drniza_project2

import android.app.Application
import androidx.compose.runtime.*
import androidx.core.text.HtmlCompat
import androidx.lifecycle.*
import com.example.a210814_nurnabihah_drniza_project2.data.*
import com.example.a210814_nurnabihah_drniza_project2.network.*
import com.example.a210814_nurnabihah_drniza_project2.cloud.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

// UI Data Models
data class Job(
    val id: Long,
    val title: String,
    val company: String,
    val salary: String,
    val type: String,
    val location: String,
    val description: String,
    val isUserPosted: Boolean,
    val postedByUserId: Long?,
    val source: String
)

data class ChatMessage(
    val company: String,
    val jobTitle: String,
    val senderName: String,
    val message: String,
    val isMine: Boolean,
    val id: Long = 0,
    val jobId: Long = 0,
    val jobseekerId: Long = 0,
    val senderUserId: Long = 0,
    val sentAt: Long = System.currentTimeMillis()
)

data class SupportResource(val title: String, val description: String, val category: String)
data class SearchData(val job: String = "", val city: String = "")
data class PostJobData(val title: String = "", val company: String = "", val salary: String = "", val type: String = "Full-time", val location: String = "Malaysia", val description: String = "")
data class UserProfile(val name: String = "", val email: String = "", val location: String = "", val role: String = "")
data class LocationUiState(val lat: Double = 0.0, val lon: Double = 0.0, val status: String = "Not Active")
data class AssistantMessage(val text: String, val isUser: Boolean)

// UI model for API data
data class RemoteJobUi(
    val title: String,
    val company: String,
    val type: String,
    val location: String,
    val description: String,
    val url: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class JobViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: MyKerjaRepository
    var currentUser by mutableStateOf<UserEntity?>(null)
        private set
    private val currentUserId = MutableStateFlow<Long?>(null)

    var jobs by mutableStateOf<List<Job>>(emptyList())
        private set
    var authError by mutableStateOf<String?>(null)
        private set
    var savedJobs by mutableStateOf<List<Job>>(emptyList())
        private set
    var appliedJobs by mutableStateOf<List<Job>>(emptyList())
        private set
    var postedJobs by mutableStateOf<List<Job>>(emptyList())
        private set
    var companyApplicants by mutableStateOf<List<ApplicantRow>>(emptyList())
        private set
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set

    private var savedIds by mutableStateOf<Set<Long>>(emptySet())
    private var appliedIds by mutableStateOf<Set<Long>>(emptySet())

    val supportResources = listOf(
        SupportResource("Free Interview Preparation", "Learn simple interview tips before applying for jobs.", "Career Support"),
        SupportResource("Part-Time Income Ideas", "Explore flexible work such as cafe crew, tutor, delivery rider.", "Income Support"),
        SupportResource("Basic Resume Checklist", "Prepare your contact details, education, and skills.", "Job Readiness"),
        SupportResource("Low-Entry Opportunities", "Focus on jobs that require minimal experience.", "SDG 1 Support")
    )

    init {
        val db = MyKerjaDatabase.getInstance(application)
        repository = MyKerjaRepository(
            db.userDao(), db.jobDao(), db.savedJobDao(), db.applicationDao(), db.messageDao()
        )
        viewModelScope.launch { repository.seedIfEmpty() }
        
        observeJobs()
        observeUserScopedData()
        observeMessages()
    }

    // --- Authentication ---
    val isLoggedIn: Boolean get() = currentUser != null
    val isCompany: Boolean get() = currentUser?.role == Role.COMPANY
    val isJobSeeker: Boolean get() = currentUser?.role == Role.JOBSEEKER

    fun clearAuthError() { authError = null }

    fun login(email: String, password: String, role: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            authError = "Please enter your email and password."
            return
        }
        viewModelScope.launch {
            var user = repository.login(cleanEmail, password)
            if (user == null) {
                val cloudUserMap = FirebaseCloudRepository.fetchUserByEmail(cleanEmail)
                if (cloudUserMap != null) {
                    val newUser = UserEntity(
                        name = cloudUserMap["name"] as? String ?: "User",
                        email = cleanEmail,
                        password = password,
                        role = cloudUserMap["role"] as? String ?: Role.JOBSEEKER,
                        companyName = cloudUserMap["companyName"] as? String ?: "",
                        location = cloudUserMap["location"] as? String ?: "Malaysia"
                    )
                    val id = repository.register(newUser)
                    user = newUser.copy(id = id)
                }
            }
            if (user == null) authError = "Invalid email or password."
            else if (user.role != role) authError = "Account is registered as ${Role.label(user.role)}."
            else setLoggedInUser(user)
        }
    }

    fun register(name: String, email: String, password: String, role: String, companyName: String, location: String) {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        if (cleanName.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
            authError = "Please fill in all details."
            return
        }
        viewModelScope.launch {
            if (repository.findByEmail(cleanEmail) != null) {
                authError = "This email is already registered."
                return@launch
            }
            val newUser = UserEntity(
                name = cleanName, email = cleanEmail, password = password, role = role,
                companyName = if (role == Role.COMPANY) companyName.trim() else "",
                location = location.trim().ifBlank { "Malaysia" }
            )
            val id = repository.register(newUser)
            val savedUser = newUser.copy(id = id)
            setLoggedInUser(savedUser)
            FirebaseCloudRepository.backupUser(id.toString(), savedUser.name, savedUser.email, savedUser.role, savedUser.location, password)
        }
    }

    private fun setLoggedInUser(user: UserEntity) {
        authError = null
        currentUser = user
        currentUserId.value = user.id
        searchData = SearchData()
        selectedJob = null
        selectedChatJob = null
        resetAssistant()
    }

    fun logout() {
        currentUser = null
        currentUserId.value = null
        searchData = SearchData()
        selectedJob = null
        selectedChatJob = null
        editingJob = null
        postJobData = PostJobData()
    }

    val userProfile: UserProfile get() = currentUser?.let { UserProfile(it.name, it.email, it.location, Role.label(it.role)) } ?: UserProfile()

    fun updateUserProfile(name: String, role: String, email: String, location: String) {
        val user = currentUser ?: return
        val updated = user.copy(
            name = name.trim().ifBlank { user.name },
            email = email.trim().ifBlank { user.email },
            location = location.trim().ifBlank { user.location }
        )
        currentUser = updated
        viewModelScope.launch { 
            repository.updateUser(updated)
            FirebaseCloudRepository.backupUser(updated.id.toString(), updated.name, updated.email, updated.role, updated.location)
        }
    }

    // --- Real-time Observers ---
    private fun observeJobs() {
        viewModelScope.launch {
            combine(repository.allJobs(), FirebaseCloudRepository.getJobsFlow(), currentUserId) { localEntities, cloudJobs, uid ->
                val localJobs = localEntities.map { it.toJob(uid) }
                (localJobs + cloudJobs).distinctBy { "${it.title}-${it.company}-${it.id}" }
            }
            .catch { jobs = emptyList() }
            .collect { jobs = it }
        }
    }

    private fun observeUserScopedData() {
        viewModelScope.launch {
            currentUserId.flatMapLatest { uid ->
                if (uid == null) flowOf(emptyList())
                else repository.savedJobs(uid).map { list -> list.map { it.toJob(uid) } }
            }.collect { savedJobs = it; savedIds = it.map { job -> job.id }.toSet() }
        }
        viewModelScope.launch {
            currentUserId.flatMapLatest { uid ->
                if (uid == null) flowOf(emptyList())
                else repository.appliedJobs(uid).map { list -> list.map { it.toJob(uid) } }
            }.collect { appliedJobs = it; appliedIds = it.map { job -> job.id }.toSet() }
        }
        viewModelScope.launch {
            currentUserId.flatMapLatest { uid ->
                if (uid == null) flowOf(emptyList())
                else repository.jobsByCompany(uid).map { list -> list.map { it.toJob(uid) } }
            }.collect { postedJobs = it }
        }
        viewModelScope.launch {
            currentUserId.flatMapLatest { uid ->
                if (uid == null) flowOf(emptyList())
                else repository.applicantsForCompany(uid)
            }.collect { companyApplicants = it }
        }
    }

    private fun observeMessages() {
        viewModelScope.launch {
            currentUserId.flatMapLatest { uid ->
                if (uid == null) flowOf(emptyList())
                else repository.messagesForUser(uid)
            }.collect { rows ->
                val uid = currentUserId.value
                messages = rows.map { it.toChatMessage(uid) }
            }
        }
    }

    // --- Search & Selection ---
    var searchData by mutableStateOf(SearchData())
        private set
    var selectedJob by mutableStateOf<Job?>(null)
        private set
    var selectedChatJob by mutableStateOf<Job?>(null)
        private set
    var editingJob by mutableStateOf<Job?>(null)
        private set
    var postJobData by mutableStateOf(PostJobData())
        private set

    fun updateJob(job: String) { searchData = searchData.copy(job = job) }
    fun updateCity(city: String) { searchData = searchData.copy(city = city) }
    fun selectJob(job: Job) { selectedJob = job }

    fun getFilteredJobs(): List<Job> {
        val jobKeyword = searchData.job.trim()
        val cityKeyword = searchData.city.trim()
        return jobs.filter { job ->
            val matchJob = jobKeyword.isBlank() || job.title.contains(jobKeyword, true) || job.company.contains(jobKeyword, true)
            val matchCity = cityKeyword.isBlank() || job.location.contains(cityKeyword, true)
            matchJob && matchCity
        }
    }

    fun getMatchScore(job: Job): Int = 85

    // --- Actions ---
    fun isJobSaved(job: Job): Boolean = job.id in savedIds
    fun toggleSaveJob(job: Job) {
        val userId = currentUser?.id ?: return
        viewModelScope.launch {
            if (isJobSaved(job)) repository.unsaveJob(userId, job.id)
            else repository.saveJob(userId, job.id)
        }
    }

    fun isApplied(job: Job): Boolean = job.id in appliedIds
    fun applyToJob(job: Job, resumeUri: String, resumeFileName: String) {
        val user = currentUser ?: return
        if (!isApplied(job)) {
            viewModelScope.launch {
                repository.apply(ApplicationEntity(jobId = job.id, applicantUserId = user.id, applicantName = user.name, applicantEmail = user.email, resumeUri = resumeUri, resumeFileName = resumeFileName))
                FirebaseCloudRepository.backupApplication(job, user.id, user.name, user.email, resumeFileName)
                val autoReply = ChatMessageEntity(jobId = job.id, company = job.company, jobTitle = job.title, jobseekerId = user.id, senderUserId = job.postedByUserId ?: 0L, senderName = job.company, message = "Hi ${user.name}, we received your resume: $resumeFileName.")
                repository.sendMessage(autoReply)
            }
        }
        openChat(job)
    }

    fun applyToJob(job: Job) { openChat(job) }
    fun withdrawApplication(job: Job) {
        val user = currentUser ?: return
        viewModelScope.launch { 
            repository.withdraw(job.id, user.id)
            FirebaseCloudRepository.deleteApplication(job.id, user.id)
            openChat(job) 
        }
    }

    // --- Company actions ---
    fun updateApplicationStatus(applicationId: Long, jobId: Long, applicantUserId: Long, status: String) {
        viewModelScope.launch { 
            repository.updateApplicationStatus(applicationId, status)
            FirebaseCloudRepository.updateApplicationStatus(jobId, applicantUserId, status)
        }
    }
    fun startNewPost() { editingJob = null; postJobData = PostJobData(company = currentUser?.companyName ?: "") }
    fun startEditPost(job: Job) { editingJob = job; postJobData = PostJobData(job.title, job.company, job.salary, job.type, job.location, job.description) }
    fun updatePostTitle(v: String) { postJobData = postJobData.copy(title = v) }
    fun updatePostCompany(v: String) { postJobData = postJobData.copy(company = v) }
    fun updatePostSalary(v: String) { postJobData = postJobData.copy(salary = v) }
    fun updatePostType(v: String) { postJobData = postJobData.copy(type = v) }
    fun updatePostLocation(v: String) { postJobData = postJobData.copy(location = v) }
    fun updatePostDescription(v: String) { postJobData = postJobData.copy(description = v) }

    fun submitJobPost(): Boolean {
        if (postJobData.title.isBlank() || postJobData.company.isBlank()) {
            return false
        }
        val user = currentUser ?: return false
        val entity = JobEntity(id = editingJob?.id ?: 0, title = postJobData.title.trim(), company = postJobData.company.trim(), salary = postJobData.salary.ifBlank { "Not stated" }, type = postJobData.type.ifBlank { "Full-time" }, location = postJobData.location.ifBlank { "Malaysia" }, description = postJobData.description.ifBlank { "No description." }, postedByUserId = user.id, source = "Company")
        viewModelScope.launch {
            val id = if (editingJob == null) repository.insertJob(entity) else { repository.updateJob(entity); entity.id }
            FirebaseCloudRepository.backupJob(entity.copy(id = id).toJob(user.id))
        }
        editingJob = null; postJobData = PostJobData(); return true
    }

    fun deletePostedJob(job: Job) {
        if (!job.isUserPosted) return
        viewModelScope.launch { 
            repository.deleteJob(job.toEntity()) 
            FirebaseCloudRepository.deleteJob(job.id)
        }
    }

    // --- Messaging ---
    fun openChat(job: Job) { selectedChatJob = job }
    fun getChatMessages(): List<ChatMessage> = messages.filter { it.jobId == selectedChatJob?.id }
    fun getConversationJobs(): List<Job> {
        val messageJobIds = messages.map { it.jobId }.distinct()
        return jobs.filter { it.id in messageJobIds }
    }
    fun getLatestMessage(job: Job): ChatMessage? = messages.filter { it.jobId == job.id }.maxByOrNull { it.sentAt }

    fun sendChatMessage(text: String) {
        val job = selectedChatJob ?: return
        val user = currentUser ?: return
        val entity = ChatMessageEntity(jobId = job.id, company = job.company, jobTitle = job.title, jobseekerId = if (user.role == Role.JOBSEEKER) user.id else 0L, senderUserId = user.id, senderName = user.name, message = text.trim())
        viewModelScope.launch { repository.sendMessage(entity); FirebaseCloudRepository.backupMessage(entity.toChatMessage(user.id)) }
    }

    // --- API & GPS & QR ---
    private var allRemoteJobs: List<RemoteJobUi> = emptyList()
    var remoteJobs by mutableStateOf<List<RemoteJobUi>>(emptyList())
        private set
    var isApiLoading by mutableStateOf(false)
        private set
    var apiError by mutableStateOf<String?>(null)
        private set
    var selectedCountry by mutableStateOf("all")
        private set

    fun loadRemoteJobs() {
        viewModelScope.launch {
            isApiLoading = true
            apiError = null
            runCatching { 
                JobApiClient.api.getJobs(limit = 100) 
            }
                .onSuccess { resp ->
                    allRemoteJobs = resp.jobs.map { dto ->
                        val rawContent = dto.description ?: "No description."
                        val cleanDescription = HtmlCompat.fromHtml(rawContent, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
                        
                        RemoteJobUi(
                            title = dto.title ?: "Untitled",
                            company = dto.company_name ?: "Unknown",
                            type = dto.job_type ?: "Remote/Hybrid",
                            location = dto.candidate_required_location ?: "Worldwide",
                            description = cleanDescription,
                            url = dto.url ?: ""
                        )
                    }
                    applyCountryFilter()
                }
                .onFailure { err -> apiError = "API Error: ${err.localizedMessage}" }
            isApiLoading = false
        }
    }

    fun selectCountry(country: String) {
        selectedCountry = country
        applyCountryFilter()
    }

    private fun applyCountryFilter() {
        remoteJobs = when (selectedCountry) {
            "all" -> allRemoteJobs
            "my" -> allRemoteJobs.filter { job ->
                val loc = job.location.lowercase()
                listOf("malaysia", "worldwide", "anywhere", "asia", "apac").any { loc.contains(it) }
            }
            "sg" -> allRemoteJobs.filter { job ->
                val loc = job.location.lowercase()
                listOf("singapore", "worldwide", "anywhere", "asia", "apac").any { loc.contains(it) }
            }
            else -> allRemoteJobs
        }
    }

    fun importRemoteJob(remoteJob: RemoteJobUi, onImported: () -> Unit) {
        viewModelScope.launch {
            val entity = JobEntity(title = remoteJob.title, company = remoteJob.company, salary = "Competitive", type = remoteJob.type, location = remoteJob.location, description = "Source URL: ${remoteJob.url}\n\n${remoteJob.description}", source = "Imported")
            val id = repository.insertJob(entity)
            selectedJob = entity.copy(id = id).toJob(currentUser?.id)
            onImported()
        }
    }

    var locationState by mutableStateOf(LocationUiState())
    fun updateLocation(lat: Double, lon: Double) { locationState = LocationUiState(lat, lon, "GPS Active") }
    fun updateLocationStatus(msg: String) { locationState = locationState.copy(status = msg) }

    fun buildJobQrValue(job: Job): String = "MYKERJA_JOB:${job.id}"
    fun selectJobFromQr(rawValue: String): Boolean {
        val jobId = if (rawValue.startsWith("MYKERJA_JOB:")) rawValue.removePrefix("MYKERJA_JOB:").toLongOrNull() else rawValue.toLongOrNull()
        val matchedJob = jobs.firstOrNull { it.id == jobId }
        return if (matchedJob != null) { selectedJob = matchedJob; true } else false
    }

    // --- Assistant ---
    var assistantMessages by mutableStateOf(listOf(AssistantMessage("Hi! I am your MyKerja Career Assistant.", false)))
    val assistantOptions = listOf("I need fast income", "I have no experience", "I want part-time work", "I need resume tips", "I need interview tips")
    fun sendAssistantPrompt(prompt: String) { assistantMessages = assistantMessages + AssistantMessage(prompt, true) + AssistantMessage("I can help with $prompt.", false) }
    fun resetAssistant() { assistantMessages = listOf(AssistantMessage("Hi!", false)) }

    // --- Mappers ---
    private fun JobEntity.toJob(uid: Long?): Job = Job(id, title, company, salary, type, location, description, postedByUserId == uid, postedByUserId, source)
    private fun Job.toEntity(): JobEntity = JobEntity(id, title, company, salary, type, location, description, postedByUserId, source)
    private fun ChatMessageEntity.toChatMessage(uid: Long?): ChatMessage = ChatMessage(company, jobTitle, senderName, message, senderUserId == uid, id = id, jobId = jobId, jobseekerId = jobseekerId, senderUserId = senderUserId, sentAt = sentAt)
    fun getUserPostedJobs(): List<Job> = postedJobs
    fun applicantsForJob(jobId: Long): List<ApplicantRow> = companyApplicants.filter { it.jobId == jobId }
    fun applicantCount(jobId: Long): Int = companyApplicants.count { it.jobId == jobId }
}
