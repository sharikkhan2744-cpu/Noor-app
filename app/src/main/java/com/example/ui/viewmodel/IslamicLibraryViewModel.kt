package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.FileExportHelper
import com.example.data.local.NoorRoomDatabase
import com.example.data.local.OfflineAyahEntity
import com.example.data.local.OfflineHadithBookEntity
import com.example.data.local.OfflineHadithEntity
import com.example.data.local.OfflineSurahEntity
import com.example.data.model.BookmarkItemType
import com.example.data.model.FactCheckClaim
import com.example.data.model.HadithCollectionInfo
import com.example.data.model.HadithItem
import com.example.data.model.HadithSection
import com.example.data.model.HistoricalDossier
import com.example.data.model.HistoricalTimelineTopic
import com.example.data.model.IslamicAiMessage
import com.example.data.model.IslamicBookmark
import com.example.data.model.IslamicResearchResult
import com.example.data.model.NoteCategory
import com.example.data.model.PersonalNote
import com.example.data.model.QuranAyahItem
import com.example.data.model.QuranNavMode
import com.example.data.model.QuranReciter
import com.example.data.model.QuranTranslationEdition
import com.example.data.model.ResearchEntryType
import com.example.data.model.SavedResearchEntry
import com.example.data.model.SurahSummary
import com.example.data.remote.EncyclopediaSummary
import com.example.data.remote.FirebaseAiRepository
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.HadithApiService
import com.example.data.remote.HistoricalArchiveService
import com.example.data.remote.HistoricalMapItem
import com.example.data.remote.QuranApiService
import com.example.media.VoiceAndAudioEngine
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class IslamicLibraryViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val quranApi: QuranApiService,
    private val hadithApi: HadithApiService,
    private val aiRepo: FirebaseAiRepository,
    private val firestoreRepo: FirestoreRepository,
    private val roomDb: NoorRoomDatabase,
    val audioEngine: VoiceAndAudioEngine,
    private val historicalArchive: HistoricalArchiveService = HistoricalArchiveService()
) : ViewModel() {

    private val quranDao = roomDb.quranOfflineDao()
    private val hadithDao = roomDb.hadithOfflineDao()

    val translationEditions: List<QuranTranslationEdition> = quranApi.availableTranslations
    private val _tafsirEditions = MutableStateFlow(quranApi.availableTafsirs)
    val tafsirEditions: StateFlow<List<QuranTranslationEdition>> = _tafsirEditions.asStateFlow()
    val reciters: List<QuranReciter> = quranApi.availableReciters
    val hadithCollections: List<HadithCollectionInfo> = hadithApi.allCollections

    private val _selectedTranslation = MutableStateFlow(translationEditions.first())
    val selectedTranslation: StateFlow<QuranTranslationEdition> = _selectedTranslation.asStateFlow()

    private val _selectedTafsir = MutableStateFlow(quranApi.availableTafsirs.first())
    val selectedTafsir: StateFlow<QuranTranslationEdition> = _selectedTafsir.asStateFlow()

    private val _selectedReciter = MutableStateFlow(reciters.first())
    val selectedReciter: StateFlow<QuranReciter> = _selectedReciter.asStateFlow()

    private val _navMode = MutableStateFlow(QuranNavMode.SURAH)
    val navMode: StateFlow<QuranNavMode> = _navMode.asStateFlow()

    private val _activeDivisionNumber = MutableStateFlow<Int?>(null)
    val activeDivisionNumber: StateFlow<Int?> = _activeDivisionNumber.asStateFlow()

    private val _surahListRaw = MutableStateFlow<List<SurahSummary>>(emptyList())
    val downloadedSurahNumbers: StateFlow<List<Int>> = quranDao.observeDownloadedSurahNumbers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val downloadedSurahs: StateFlow<List<OfflineSurahEntity>> = quranDao.observeDownloadedSurahs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val surahList: StateFlow<List<SurahSummary>> = combine(_surahListRaw, downloadedSurahNumbers) { raw, dl ->
        val set = dl.toSet()
        raw.map { it.copy(isDownloadedOffline = it.number in set) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeSurah = MutableStateFlow<SurahSummary?>(null)
    val activeSurah: StateFlow<SurahSummary?> = _activeSurah.asStateFlow()

    private val _ayahsState = MutableStateFlow<UiState<List<QuranAyahItem>>>(UiState.Success(emptyList()))
    val ayahsState: StateFlow<UiState<List<QuranAyahItem>>> = _ayahsState.asStateFlow()

    private val _quranSearchResults = MutableStateFlow<List<QuranAyahItem>>(emptyList())
    val quranSearchResults: StateFlow<List<QuranAyahItem>> = _quranSearchResults.asStateFlow()

    private val _isDownloadingSurah = MutableStateFlow(false)
    val isDownloadingSurah: StateFlow<Boolean> = _isDownloadingSurah.asStateFlow()

    // Recitation controls
    private val _repeatAyah = MutableStateFlow(false)
    val repeatAyah: StateFlow<Boolean> = _repeatAyah.asStateFlow()
    private val _repeatSurah = MutableStateFlow(false)
    val repeatSurah: StateFlow<Boolean> = _repeatSurah.asStateFlow()
    private val _repeatRange = MutableStateFlow<Pair<Int, Int>?>(null)
    val repeatRange: StateFlow<Pair<Int, Int>?> = _repeatRange.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    private val _playingAyahNumber = MutableStateFlow<Int?>(null)
    val playingAyahNumber: StateFlow<Int?> = _playingAyahNumber.asStateFlow()

    // Hadith state
    val downloadedHadithBookIds: StateFlow<List<String>> = hadithDao.observeDownloadedBookIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val downloadedHadithBooks: StateFlow<List<OfflineHadithBookEntity>> = hadithDao.observeDownloadedBooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedCollection = MutableStateFlow(hadithCollections.first())
    val selectedCollection: StateFlow<HadithCollectionInfo> = _selectedCollection.asStateFlow()

    private val _hadithSections = MutableStateFlow<UiState<List<HadithSection>>>(UiState.Success(emptyList()))
    val hadithSections: StateFlow<UiState<List<HadithSection>>> = _hadithSections.asStateFlow()

    private val _hadithItems = MutableStateFlow<UiState<List<HadithItem>>>(UiState.Success(emptyList()))
    val hadithItems: StateFlow<UiState<List<HadithItem>>> = _hadithItems.asStateFlow()

    private val _hadithHindiOverrides = MutableStateFlow<Map<String, String>>(emptyMap())
    val hadithHindiOverrides: StateFlow<Map<String, String>> = _hadithHindiOverrides.asStateFlow()

    private val _translatingHadithKey = MutableStateFlow<String?>(null)
    val translatingHadithKey: StateFlow<String?> = _translatingHadithKey.asStateFlow()

    private val _isDownloadingHadith = MutableStateFlow(false)
    val isDownloadingHadith: StateFlow<Boolean> = _isDownloadingHadith.asStateFlow()

    // Bookmarks, Notes, Research History (Firestore)
    val bookmarks: StateFlow<List<IslamicBookmark>> =
        firestoreRepo.observeBookmarks(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val personalNotes: StateFlow<List<PersonalNote>> =
        firestoreRepo.observeNotes(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val researchHistory: StateFlow<List<SavedResearchEntry>> =
        firestoreRepo.observeResearchHistory(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Islamic Research, History & Fact Checker
    private val _researchState = MutableStateFlow<UiState<IslamicResearchResult>?>(null)
    val researchState: StateFlow<UiState<IslamicResearchResult>?> = _researchState.asStateFlow()

    private val _factCheckState = MutableStateFlow<UiState<List<FactCheckClaim>>?>(null)
    val factCheckState: StateFlow<UiState<List<FactCheckClaim>>?> = _factCheckState.asStateFlow()

    private val _historicalDossierState = MutableStateFlow<UiState<HistoricalDossier>?>(null)
    val historicalDossierState: StateFlow<UiState<HistoricalDossier>?> = _historicalDossierState.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<IslamicAiMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<IslamicAiMessage>> = _aiChatMessages.asStateFlow()

    private val _isSendingAiChat = MutableStateFlow(false)
    val isSendingAiChat: StateFlow<Boolean> = _isSendingAiChat.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _historicalMaps = MutableStateFlow<List<HistoricalMapItem>>(emptyList())
    val historicalMaps: StateFlow<List<HistoricalMapItem>> = _historicalMaps.asStateFlow()

    private val _encyclopediaSummary = MutableStateFlow<EncyclopediaSummary?>(null)
    val encyclopediaSummary: StateFlow<EncyclopediaSummary?> = _encyclopediaSummary.asStateFlow()

    private val _isLoadingArchive = MutableStateFlow(false)
    val isLoadingArchive: StateFlow<Boolean> = _isLoadingArchive.asStateFlow()

    val historicalTopics: List<HistoricalTimelineTopic> = listOf(
        HistoricalTimelineTopic("badr", "Battle of Badr", "Prophetic Era", "2 AH / 624 CE", "Battles", "First major defensive encounter between early Muslims of Madinah and Quraysh.", "Battle of Badr Arabia", "Battle of Badr"),
        HistoricalTimelineTopic("uhud", "Battle of Uhud", "Prophetic Era", "3 AH / 625 CE", "Battles", "Campaign near Mount Uhud north of Madinah following Badr.", "Mount Uhud Madinah", "Battle of Uhud"),
        HistoricalTimelineTopic("khandaq", "Battle of the Trench (Khandaq)", "Prophetic Era", "5 AH / 627 CE", "Battles", "Coalition siege of Madinah defended through strategic trench fortification.", "Battle of the Trench Medina", "Battle of the Trench"),
        HistoricalTimelineTopic("hudaybiyyah", "Treaty of Hudaybiyyah", "Prophetic Era", "6 AH / 628 CE", "Treaties", "Diplomatic peace agreement between Madinah and Quraysh near Makkah.", "Hudaybiyyah Makkah", "Treaty of Hudaybiyyah"),
        HistoricalTimelineTopic("jamal", "Battle of the Camel (Jamal)", "Early Caliphate", "36 AH / 656 CE", "Political Fitnah", "Sensitive early civil conflict near Basra; analyzed through classical historical sources and disputed accounts.", "Basra Iraq historical", "Battle of the Camel"),
        HistoricalTimelineTopic("siffin", "Battle of Siffin", "Early Caliphate", "37 AH / 657 CE", "Political Fitnah", "Early arbitration conflict near the Euphrates; studied strictly with source separation and disputed narratives.", "Siffin Syria Euphrates", "Battle of Siffin"),
        HistoricalTimelineTopic("rashidun", "Rightly Guided Caliphate", "Rashidun Era", "11–40 AH / 632–661 CE", "Dynasties", "Era of Abu Bakr, Umar, Uthman, and Ali (RA), administrative expansion & preservation of Quran.", "Rashidun Caliphate map", "Rashidun Caliphate"),
        HistoricalTimelineTopic("umayyad", "Umayyad Era & Al-Andalus", "Dynasties", "41–132 AH / Cordoba", "Dynasties", "Damascus governance and the enduring scholarly civilization of Cordoba in Al-Andalus.", "Umayyad Caliphate map", "Umayyad Caliphate"),
        HistoricalTimelineTopic("abbasid", "Abbasid House of Wisdom", "Golden Age", "132–656 AH / Baghdad", "Dynasties", "Baghdad era of translation, astronomy, mathematics, medicine, and fiqh codification.", "Abbasid Caliphate map", "Abbasid Caliphate"),
        HistoricalTimelineTopic("ottoman", "Ottoman Era", "Late Empires", "1299–1922 CE", "Dynasties", "Caliphate governance, architectural heritage, and historical manuscripts across three continents.", "Ottoman Empire map", "Ottoman Empire"),
        HistoricalTimelineTopic("sahaba_abu_bakr", "Abu Bakr al-Siddiq (RA)", "Sahaba", "573–634 CE", "Sahaba", "First Caliph, closest companion of Hijrah, compiler of the unified Mushaf.", "Arabian Peninsula 632", "Abu Bakr"),
        HistoricalTimelineTopic("sahaba_umar", "Umar ibn al-Khattab (RA)", "Sahaba", "584–644 CE", "Sahaba", "Second Caliph, established Hijri calendar, judiciary, and state diwans.", "Jerusalem Levant historical", "Umar"),
        HistoricalTimelineTopic("sahaba_ali", "Ali ibn Abi Talib (RA)", "Sahaba", "601–661 CE", "Sahaba", "Fourth Caliph, known for jurisprudence, eloquence, and governance from Kufa.", "Kufa Iraq historical", "Ali"),
        HistoricalTimelineTopic("sahaba_aisha", "Aisha bint Abi Bakr (RA)", "Sahaba", "613–678 CE", "Sahaba", "Mother of the Believers, major jurist and leading narrator of over two thousand Hadiths.", "Medina Arabian Peninsula", "Aisha")
    )

    init {
        loadSurahList()
        refreshSpa5kTafsirEditions()
        selectHadithCollection(hadithCollections.first())
    }

    private fun refreshSpa5kTafsirEditions() {
        viewModelScope.launch {
            runCatching { quranApi.fetchSpa5kTafsirEditions() }
                .onSuccess { remote ->
                    if (remote.isNotEmpty()) {
                        val merged = (quranApi.availableTafsirs + remote)
                            .distinctBy { it.id }
                            .take(24)
                        _tafsirEditions.value = merged
                    }
                }
        }
    }

    fun fetchHistoricalContextAndMaps(topic: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            _isLoadingArchive.value = true
            try {
                _encyclopediaSummary.value = historicalArchive.fetchEncyclopediaSummary(topic)
                _historicalMaps.value = runCatching { historicalArchive.searchHistoricalMaps(topic, 6) }
                    .getOrDefault(emptyList())
            } finally {
                _isLoadingArchive.value = false
            }
        }
    }

    fun downloadHistoricalMapToStudio(mapItem: HistoricalMapItem) {
        viewModelScope.launch {
            val dest = File(FileExportHelper.mediaDir(appContext), "map_${System.currentTimeMillis()}.jpg")
            val ok = historicalArchive.downloadMapImage(mapItem.imageUrl, dest)
            if (ok) {
                firestoreRepo.addMediaAsset(
                    com.example.data.model.MediaAsset(
                        userId = currentUserId,
                        title = mapItem.title.take(100),
                        assetType = com.example.data.model.MediaAssetType.IMAGE.name,
                        localPath = dest.absolutePath,
                        mimeType = mapItem.mimeType.ifBlank { "image/jpeg" },
                        aspectRatio = "16:9",
                        durationSec = 0L,
                        sizeBytes = dest.length(),
                        sourceProvider = "Wikimedia Commons",
                        licenseNote = "${mapItem.licenseName} — ${mapItem.attribution}"
                    )
                )
                _bannerMessage.value = "Historical map saved to Media Library (${mapItem.licenseName})."
            } else {
                _bannerMessage.value = "Failed to download historical map."
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun loadSurahList() {
        viewModelScope.launch {
            try {
                val remote = quranApi.fetchSurahList()
                _surahListRaw.value = remote
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Online Surah fetch failed, checking Room cache", e)
                val offline = downloadedSurahs.value.map {
                    SurahSummary(it.number, it.arabicName, it.englishName, it.englishNameTranslation, it.numberOfAyahs, it.revelationType, true)
                }
                if (offline.isNotEmpty()) {
                    _surahListRaw.value = offline
                }
            }
        }
    }

    fun setNavMode(mode: QuranNavMode) {
        _navMode.value = mode
        if (mode == QuranNavMode.SURAH) {
            _activeDivisionNumber.value = null
        } else {
            _activeSurah.value = null
        }
    }

    fun setTranslation(edition: QuranTranslationEdition) {
        _selectedTranslation.value = edition
        _activeSurah.value?.let { openSurah(it) }
            ?: _activeDivisionNumber.value?.let { loadDivision(_navMode.value, it) }
    }

    fun setTafsir(edition: QuranTranslationEdition) {
        _selectedTafsir.value = edition
        _activeSurah.value?.let { openSurah(it) }
    }

    fun setReciter(reciter: QuranReciter) {
        _selectedReciter.value = reciter
        _activeSurah.value?.let { openSurah(it) }
            ?: _activeDivisionNumber.value?.let { loadDivision(_navMode.value, it) }
    }

    fun loadDivision(mode: QuranNavMode, number: Int) {
        if (mode == QuranNavMode.SURAH) {
            surahList.value.firstOrNull { it.number == number }?.let { openSurah(it) }
            return
        }
        _navMode.value = mode
        _activeSurah.value = null
        _activeDivisionNumber.value = number.coerceIn(1, mode.maxCount)
        viewModelScope.launch {
            _ayahsState.value = UiState.Loading
            try {
                val ayahs = quranApi.fetchDivisionAyahs(
                    mode = mode,
                    divisionNumber = number,
                    translationEdition = _selectedTranslation.value.id,
                    tafsirEdition = _selectedTafsir.value.id,
                    reciterId = _selectedReciter.value.id
                )
                _ayahsState.value = UiState.Success(ayahs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ayahsState.value = UiState.Error(e.localizedMessage ?: "Failed to load ${mode.label} #$number")
            }
        }
    }

    fun clearActiveQuranSelection() {
        stopRecitation()
        _activeSurah.value = null
        _activeDivisionNumber.value = null
    }

    fun openSurah(surah: SurahSummary) {
        _navMode.value = QuranNavMode.SURAH
        _activeDivisionNumber.value = null
        _activeSurah.value = surah
        viewModelScope.launch {
            _ayahsState.value = UiState.Loading
            try {
                val ayahs = quranApi.fetchSurahFull(
                    surahNumber = surah.number,
                    translationEdition = _selectedTranslation.value.id,
                    tafsirEdition = _selectedTafsir.value.id,
                    reciterId = _selectedReciter.value.id
                )
                _ayahsState.value = UiState.Success(ayahs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Fall back to Room offline ayahs if downloaded
                val offline = quranDao.getAyahsForSurah(surah.number)
                if (offline.isNotEmpty()) {
                    _ayahsState.value = UiState.Success(
                        offline.map {
                            QuranAyahItem(
                                globalNumber = it.globalNumber,
                                numberInSurah = it.numberInSurah,
                                surahNumber = it.surahNumber,
                                surahName = surah.englishName,
                                arabicText = it.arabicText,
                                transliterationText = it.transliterationText,
                                translationText = it.translationText,
                                translationEdition = it.translationEdition,
                                tafsirText = it.tafsirText,
                                tafsirEdition = it.tafsirEdition,
                                audioUrl = it.localAudioPath ?: it.audioUrl,
                                juz = it.juz,
                                manzil = it.manzil,
                                page = it.page,
                                ruku = it.ruku
                            )
                        }
                    )
                    _bannerMessage.value = "Offline mode: Loaded Surah ${surah.englishName} from local storage."
                } else {
                    _ayahsState.value = UiState.Error(e.localizedMessage ?: "Unable to load Surah online or offline.")
                }
            }
        }
    }

    fun searchQuran(query: String) {
        if (query.isBlank()) {
            _quranSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            try {
                val results = quranApi.searchQuran(query, _selectedTranslation.value.id)
                _quranSearchResults.value = results
            } catch (_: Exception) {
                val local = quranDao.searchOfflineAyahs(query).map {
                    QuranAyahItem(
                        globalNumber = it.globalNumber,
                        numberInSurah = it.numberInSurah,
                        surahNumber = it.surahNumber,
                        surahName = "Surah ${it.surahNumber}",
                        arabicText = it.arabicText,
                        transliterationText = it.transliterationText,
                        translationText = it.translationText,
                        translationEdition = it.translationEdition,
                        tafsirText = it.tafsirText,
                        tafsirEdition = it.tafsirEdition,
                        audioUrl = it.localAudioPath ?: it.audioUrl,
                        juz = it.juz,
                        manzil = it.manzil,
                        page = it.page,
                        ruku = it.ruku
                    )
                }
                _quranSearchResults.value = local
            }
        }
    }

    fun downloadSurahOffline(surah: SurahSummary) {
        viewModelScope.launch {
            _isDownloadingSurah.value = true
            try {
                val ayahs = quranApi.fetchSurahFull(
                    surahNumber = surah.number,
                    translationEdition = _selectedTranslation.value.id,
                    tafsirEdition = _selectedTafsir.value.id,
                    reciterId = _selectedReciter.value.id
                )
                quranDao.insertSurah(
                    OfflineSurahEntity(
                        number = surah.number,
                        arabicName = surah.arabicName,
                        englishName = surah.englishName,
                        englishNameTranslation = surah.englishNameTranslation,
                        numberOfAyahs = surah.numberOfAyahs,
                        revelationType = surah.revelationType
                    )
                )
                val audioDir = File(FileExportHelper.mediaDir(appContext), "quran_audio/${surah.number}").apply { mkdirs() }
                val entities = ayahs.map { a ->
                    val audioFile = File(audioDir, "${a.numberInSurah}.mp3")
                    val savedPath = if (ayahs.size <= 30 && a.audioUrl.isNotBlank()) {
                        if (quranApi.downloadAudio(a.audioUrl, audioFile)) audioFile.absolutePath else null
                    } else null
                    OfflineAyahEntity(
                        id = "${a.surahNumber}:${a.numberInSurah}:${a.translationEdition}",
                        surahNumber = a.surahNumber,
                        numberInSurah = a.numberInSurah,
                        globalNumber = a.globalNumber,
                        arabicText = a.arabicText,
                        transliterationText = a.transliterationText,
                        translationText = a.translationText,
                        translationEdition = a.translationEdition,
                        tafsirText = a.tafsirText,
                        tafsirEdition = a.tafsirEdition,
                        audioUrl = a.audioUrl,
                        localAudioPath = savedPath,
                        juz = a.juz,
                        manzil = a.manzil,
                        page = a.page,
                        ruku = a.ruku
                    )
                }
                quranDao.insertAyahs(entities)
                _bannerMessage.value = "Surah ${surah.englishName} saved for offline reading."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = "Offline download failed: ${e.localizedMessage}"
            } finally {
                _isDownloadingSurah.value = false
            }
        }
    }

    fun deleteOfflineSurah(surahNumber: Int) {
        viewModelScope.launch {
            quranDao.deleteAyahsBySurah(surahNumber)
            quranDao.deleteSurah(surahNumber)
            File(FileExportHelper.mediaDir(appContext), "quran_audio/$surahNumber").deleteRecursively()
            _bannerMessage.value = "Removed offline Surah #$surahNumber."
        }
    }

    fun toggleRepeatAyah() {
        _repeatAyah.value = !_repeatAyah.value
    }

    fun toggleRepeatSurah() {
        _repeatSurah.value = !_repeatSurah.value
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
    }

    fun clearRepeatRange() {
        _repeatRange.value = null
    }

    fun playAyahRange(startAyah: Int, endAyah: Int, allAyahs: List<QuranAyahItem>) {
        if (allAyahs.isEmpty()) return
        val lo = minOf(startAyah, endAyah).coerceAtLeast(1)
        val hi = maxOf(startAyah, endAyah)
        val subset = allAyahs.filter { it.numberInSurah in lo..hi }
        if (subset.isEmpty()) return
        _repeatRange.value = lo to hi
        playAyahRecitation(subset.first(), allAyahs)
    }

    fun playAyahRecitation(ayah: QuranAyahItem, allAyahs: List<QuranAyahItem>) {
        _playingAyahNumber.value = ayah.numberInSurah
        audioEngine.playAudio(
            source = ayah.audioUrl,
            speed = _playbackSpeed.value,
            onCompletion = {
                val range = _repeatRange.value
                if (_repeatAyah.value) {
                    playAyahRecitation(ayah, allAyahs)
                } else if (range != null) {
                    val (lo, hi) = range
                    val rangeList = allAyahs.filter { it.numberInSurah in lo..hi }
                    val rIdx = rangeList.indexOfFirst { it.numberInSurah == ayah.numberInSurah }
                    if (rIdx >= 0 && rIdx + 1 < rangeList.size) {
                        playAyahRecitation(rangeList[rIdx + 1], allAyahs)
                    } else if (rangeList.isNotEmpty()) {
                        playAyahRecitation(rangeList.first(), allAyahs)
                    } else {
                        _playingAyahNumber.value = null
                    }
                } else {
                    val idx = allAyahs.indexOfFirst { it.numberInSurah == ayah.numberInSurah }
                    if (idx >= 0 && idx + 1 < allAyahs.size) {
                        playAyahRecitation(allAyahs[idx + 1], allAyahs)
                    } else if (_repeatSurah.value && allAyahs.isNotEmpty()) {
                        playAyahRecitation(allAyahs.first(), allAyahs)
                    } else {
                        _playingAyahNumber.value = null
                    }
                }
            },
            onError = { err ->
                _playingAyahNumber.value = null
                _bannerMessage.value = err
            }
        )
    }

    fun stopRecitation() {
        audioEngine.stopAudio()
        _playingAyahNumber.value = null
        _repeatRange.value = null
    }

    fun playSurahFullRecitation(surah: SurahSummary) {
        val url = quranApi.surahAudioUrl(surah.number, _selectedReciter.value.id)
        _playingAyahNumber.value = -surah.number
        audioEngine.playAudio(
            source = url,
            speed = _playbackSpeed.value,
            onCompletion = { _playingAyahNumber.value = null },
            onError = { err ->
                _playingAyahNumber.value = null
                _bannerMessage.value = err
            }
        )
    }

    // --- HADITH LIBRARY ---
    fun selectHadithCollection(collection: HadithCollectionInfo) {
        _selectedCollection.value = collection
        viewModelScope.launch {
            _hadithSections.value = UiState.Loading
            try {
                val sections = hadithApi.fetchSections(collection)
                _hadithSections.value = UiState.Success(sections)
                if (sections.isNotEmpty()) {
                    loadHadithSection(collection, sections.first().sectionNumber)
                } else {
                    _hadithItems.value = UiState.Success(emptyList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val offline = hadithDao.getHadithsForCollection(collection.id)
                if (offline.isNotEmpty()) {
                    _hadithSections.value = UiState.Success(listOf(HadithSection("offline", "Offline Saved Hadiths")))
                    _hadithItems.value = UiState.Success(
                        offline.map {
                            HadithItem(it.collectionId, it.collectionTitle, it.hadithNumber, it.chapterTitle, it.arabicText, it.englishText, it.urduText, it.gradeText, it.referenceText)
                        }
                    )
                    _bannerMessage.value = "Loaded offline ${collection.title}."
                } else {
                    _hadithSections.value = UiState.Error(e.localizedMessage ?: "Unable to load Hadith sections.")
                }
            }
        }
    }

    fun loadHadithSection(collection: HadithCollectionInfo, sectionNumber: String) {
        viewModelScope.launch {
            _hadithItems.value = UiState.Loading
            try {
                val items = hadithApi.fetchSectionHadiths(collection, sectionNumber)
                _hadithItems.value = UiState.Success(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _hadithItems.value = UiState.Error(e.localizedMessage ?: "Failed to load Hadiths.")
            }
        }
    }

    fun searchHadithsLocallyOrInCurrent(query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            val current = (_hadithItems.value as? UiState.Success)?.data.orEmpty()
            val directRef = HadithApiService.parseDirectHadithLookup(q)
            val directHit = if (directRef != null) {
                runCatching { hadithApi.fetchHadithByNumber(directRef.first, directRef.second) }.getOrNull()
            } else null

            val expandedTerms = HadithApiService.expandSearchTermsWithHindiAssist(q)
            val localMatches = expandedTerms.flatMap { term ->
                hadithDao.searchOfflineHadiths(term).map {
                    HadithItem(it.collectionId, it.collectionTitle, it.hadithNumber, it.chapterTitle, it.arabicText, it.englishText, it.urduText, it.gradeText, it.referenceText)
                }
            }
            val currentMatches = current.filter { item ->
                expandedTerms.any { term ->
                    item.englishText.contains(term, ignoreCase = true) ||
                        item.urduText.contains(term, ignoreCase = true) ||
                        item.arabicText.contains(term, ignoreCase = true) ||
                        item.hadithNumber.contains(term, ignoreCase = true)
                }
            }
            val combined = (listOfNotNull(directHit) + currentMatches + localMatches)
                .distinctBy { "${it.collectionId}:${it.hadithNumber}" }
            _hadithItems.value = UiState.Success(combined)
            if (directHit == null && directRef != null) {
                _bannerMessage.value = "Could not retrieve ${directRef.first} #${directRef.second} online."
            }
        }
    }

    fun lookupHadithByNumber(collectionId: String, hadithNumber: Int) {
        if (hadithNumber <= 0) {
            _bannerMessage.value = "Enter a valid Hadith number (e.g. 1 or 2812)."
            return
        }
        viewModelScope.launch {
            _hadithItems.value = UiState.Loading
            val item = hadithApi.fetchHadithByNumber(collectionId, hadithNumber)
            if (item != null) {
                _hadithItems.value = UiState.Success(listOf(item))
            } else {
                _hadithItems.value = UiState.Error("Hadith #$hadithNumber not found in $collectionId edition.")
            }
        }
    }

    fun speakHadithText(text: String, language: String = "Hindi") {
        if (text.isBlank()) return
        audioEngine.previewTts(text, language, 0.96f, 1.0f)
    }

    fun stopSpeakingHadith() {
        audioEngine.stopTts()
    }

    fun downloadCurrentHadithsOffline(collection: HadithCollectionInfo, items: List<HadithItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _isDownloadingHadith.value = true
            try {
                hadithDao.insertBook(
                    OfflineHadithBookEntity(
                        collectionId = collection.id,
                        title = collection.title,
                        arabicTitle = collection.arabicTitle,
                        compiler = collection.compiler,
                        hadithCount = items.size
                    )
                )
                hadithDao.insertHadiths(
                    items.map {
                        OfflineHadithEntity(
                            id = "${it.collectionId}:${it.hadithNumber}",
                            collectionId = it.collectionId,
                            collectionTitle = it.collectionTitle,
                            hadithNumber = it.hadithNumber,
                            chapterTitle = it.chapterTitle,
                            arabicText = it.arabicText,
                            englishText = it.englishText,
                            urduText = it.urduText,
                            gradeText = it.gradeText,
                            referenceText = it.referenceText
                        )
                    }
                )
                _bannerMessage.value = "Saved ${items.size} Hadiths from ${collection.title} for offline reading."
            } finally {
                _isDownloadingHadith.value = false
            }
        }
    }

    fun deleteOfflineHadithBook(collectionId: String) {
        viewModelScope.launch {
            hadithDao.deleteHadithsByBook(collectionId)
            hadithDao.deleteBook(collectionId)
            _bannerMessage.value = "Removed offline Hadith book."
        }
    }

    // --- BOOKMARKS ---
    fun toggleBookmarkAyah(ayah: QuranAyahItem) {
        val key = "${ayah.surahNumber}:${ayah.numberInSurah}"
        val existing = bookmarks.value.firstOrNull {
            it.itemType == BookmarkItemType.QURAN_AYAH.name && it.referenceKey == key
        }
        viewModelScope.launch {
            if (existing != null) {
                firestoreRepo.removeBookmark(existing.id)
                _bannerMessage.value = "Removed bookmark $key"
            } else {
                firestoreRepo.addBookmark(
                    IslamicBookmark(
                        userId = currentUserId,
                        itemType = BookmarkItemType.QURAN_AYAH.name,
                        collectionName = ayah.surahName.ifBlank { "Surah ${ayah.surahNumber}" },
                        referenceKey = key,
                        arabicText = ayah.arabicText,
                        translationText = ayah.translationText,
                        sourceName = "AlQuran.cloud (${ayah.translationEdition})"
                    )
                )
                _bannerMessage.value = "Bookmarked Quran $key"
            }
        }
    }

    fun toggleBookmarkHadith(hadith: HadithItem) {
        val key = "${hadith.collectionId}_${hadith.hadithNumber}"
        val existing = bookmarks.value.firstOrNull {
            it.itemType == BookmarkItemType.HADITH.name && it.referenceKey == key
        }
        viewModelScope.launch {
            if (existing != null) {
                firestoreRepo.removeBookmark(existing.id)
                _bannerMessage.value = "Removed Hadith bookmark"
            } else {
                firestoreRepo.addBookmark(
                    IslamicBookmark(
                        userId = currentUserId,
                        itemType = BookmarkItemType.HADITH.name,
                        collectionName = hadith.collectionTitle,
                        referenceKey = key,
                        arabicText = hadith.arabicText,
                        translationText = hadith.englishText,
                        sourceName = hadith.referenceText,
                        gradeNote = hadith.gradeText
                    )
                )
                _bannerMessage.value = "Bookmarked ${hadith.referenceText}"
            }
        }
    }

    fun translateHadithToHindiOnDemand(hadith: HadithItem) {
        val key = "${hadith.collectionId}:${hadith.hadithNumber}"
        viewModelScope.launch {
            _translatingHadithKey.value = key
            try {
                val hindi = aiRepo.translateHadithStudyHindi(hadith)
                _hadithHindiOverrides.value = _hadithHindiOverrides.value + (key to hindi)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = "Hindi translation failed: ${e.localizedMessage}"
            } finally {
                _translatingHadithKey.value = null
            }
        }
    }

    // --- PERSONAL NOTES & RESEARCH HISTORY ---
    fun savePersonalNote(
        id: String = "",
        title: String,
        category: NoteCategory,
        referenceKey: String,
        content: String
    ) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            val res = firestoreRepo.saveNote(
                PersonalNote(
                    id = id,
                    userId = currentUserId,
                    title = title.ifBlank { referenceKey.ifBlank { "Study Note" } },
                    category = category.name,
                    referenceKey = referenceKey,
                    content = content.ifBlank { title }
                )
            )
            _bannerMessage.value = if (res.isSuccess) "Saved personal note." else "Note save failed."
        }
    }

    fun deletePersonalNote(noteId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteNote(noteId)
            _bannerMessage.value = "Deleted note."
        }
    }

    fun deleteResearchHistoryEntry(entryId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteResearchEntry(entryId)
            _bannerMessage.value = "Removed history entry."
        }
    }

    // --- ISLAMIC RESEARCH, HISTORY, AI ASSISTANT & FACT CHECKER ---
    fun submitIslamicResearch(question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            _researchState.value = UiState.Loading
            try {
                val res = aiRepo.runIslamicResearch(question)
                _researchState.value = UiState.Success(res)
                val sourcesSummary = (res.quranSection + res.sahihHadithSection + res.historicalReportsSection)
                    .take(5).joinToString(" | ").ifBlank { res.verificationStatus }
                firestoreRepo.saveResearchEntry(
                    SavedResearchEntry(
                        userId = currentUserId,
                        query = question,
                        entryType = ResearchEntryType.ISLAMIC_RESEARCH.name,
                        summaryText = "${res.verificationStatus}\n${res.authenticityNotes}",
                        sourcesText = sourcesSummary
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _researchState.value = UiState.Error(e.localizedMessage ?: "Islamic research query failed.")
            }
        }
    }

    fun analyzeHistoricalTopic(topic: String, wikiLookup: String = topic, mapLookup: String = topic) {
        if (topic.isBlank()) return
        fetchHistoricalContextAndMaps(wikiLookup.ifBlank { mapLookup })
        viewModelScope.launch {
            _historicalDossierState.value = UiState.Loading
            try {
                val dossier = aiRepo.analyzeHistoricalEvent(topic)
                _historicalDossierState.value = UiState.Success(dossier)
                firestoreRepo.saveResearchEntry(
                    SavedResearchEntry(
                        userId = currentUserId,
                        query = topic,
                        entryType = ResearchEntryType.HISTORICAL_DOSSIER.name,
                        summaryText = "${dossier.dateAndEra} — ${dossier.causesAndContext}",
                        sourcesText = dossier.primarySources.joinToString("; ")
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _historicalDossierState.value = UiState.Error(e.localizedMessage ?: "Historical dossier generation failed.")
            }
        }
    }

    fun sendIslamicAiMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        val userMsg = IslamicAiMessage(id = UUID.randomUUID().toString(), isUser = true, text = clean)
        val prior = _aiChatMessages.value
        _aiChatMessages.value = prior + userMsg
        viewModelScope.launch {
            _isSendingAiChat.value = true
            try {
                val ctxSummary = prior.takeLast(4).joinToString("\n") {
                    (if (it.isUser) "User: " else "Assistant: ") + it.text.take(280)
                }
                val answer = aiRepo.askIslamicAiAssistant(clean, ctxSummary)
                _aiChatMessages.value = _aiChatMessages.value + IslamicAiMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = answer
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = "Islamic AI Assistant error: ${e.localizedMessage}"
            } finally {
                _isSendingAiChat.value = false
            }
        }
    }

    fun runFactCheck(scriptText: String) {
        if (scriptText.isBlank()) return
        viewModelScope.launch {
            _factCheckState.value = UiState.Loading
            try {
                val claims = aiRepo.factCheckScript(scriptText)
                _factCheckState.value = UiState.Success(claims)
                if (claims.isNotEmpty()) {
                    firestoreRepo.saveResearchEntry(
                        SavedResearchEntry(
                            userId = currentUserId,
                            query = scriptText.take(120),
                            entryType = ResearchEntryType.FACT_CHECK.name,
                            summaryText = "${claims.size} claims audited",
                            sourcesText = claims.take(4).joinToString(" | ") { "${it.status.label}: ${it.bookName}" }
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _factCheckState.value = UiState.Error(e.localizedMessage ?: "Fact-check failed.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }

    companion object {
        private const val TAG = "IslamicLibraryVM"

        fun provideFactory(appContext: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val ctx = appContext.applicationContext
                    val dbId = ctx.getString(com.example.R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    IslamicLibraryViewModel(
                        appContext = ctx,
                        currentUserId = currentUserId,
                        quranApi = QuranApiService(),
                        hadithApi = HadithApiService(),
                        aiRepo = FirebaseAiRepository(),
                        firestoreRepo = FirestoreRepository(db),
                        roomDb = NoorRoomDatabase.getInstance(ctx),
                        audioEngine = VoiceAndAudioEngine(ctx)
                    )
                }
            }
    }
}
