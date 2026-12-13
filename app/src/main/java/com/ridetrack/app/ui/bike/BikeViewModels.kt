package com.ridetrack.app.ui.bike

import com.ridetrack.app.ui.format.Units
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.ridetrack.app.AppContainer
import com.ridetrack.app.data.BikePhotos
import com.ridetrack.app.fuel.Fuel
import com.ridetrack.app.fuel.FuelFill
import com.ridetrack.app.fuel.Mileage
import com.ridetrack.app.ui.common.BikeColors
import com.ridetrack.app.ui.common.Odometer
import com.ridetrack.app.ui.home.BikeCare
import com.ridetrack.app.ui.home.CareItem
import com.ridetrack.app.ui.home.CareStatus
import com.ridetrack.telemetry.model.Bike
import com.ridetrack.telemetry.model.FuelType
import com.ridetrack.telemetry.model.MountOrientation
import com.ridetrack.telemetry.model.SensorAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

data class BikesUiState(
    val loading: Boolean = true,
    val bikes: List<Bike> = emptyList(),
    val selectedId: String? = null,
    val sensors: SensorAvailability = SensorAvailability(false, false, false),
    val hasGps: Boolean = false,
    val message: String? = null,
    /** Current odometer per bike id, in km; null = not set. */
    val odometers: Map<String, Double?> = emptyMap(),
    /** "Ridden today" etc. per bike id. */
    val lastRidden: Map<String, String> = emptyMap(),
    /** Bike care reminders per bike id, most due first. */
    val care: Map<String, List<CareStatus>> = emptyMap(),
)

/** The fuel log on the Bike tab: fill-ups and mileage per bike, and the SMS switch. */
data class BikeFuel(
    val fills: Map<String, List<FuelFill>> = emptyMap(),
    val mileage: Map<String, Mileage> = emptyMap(),
    val readSms: Boolean = false,
    val lastPrice: Double? = null,
    /** Fill-ups waiting for an answer, per bike (sure ones, and "Not sure" stops). */
    val prompts: Map<String, List<com.ridetrack.app.fuel.FuelPrompt>> = emptyMap(),
)

class BikesViewModel(private val c: AppContainer) : ViewModel() {
    val fuel: StateFlow<BikeFuel> = combine(c.fuel.fills, c.rides.observeCompleted(), c.settings.settings, c.bikes.observeBikes()) { fills, rides, s, bikes ->
        BikeFuel(
            prompts = Fuel.decodePrompts(s.fuelPrompts).groupBy { it.bikeId }.mapValues { (_, p) -> p.sortedByDescending { it.timeMillis } },
            fills = fills.groupBy { it.bikeId }.mapValues { (_, f) -> f.sortedByDescending { it.timeMillis } },
            mileage = bikes.associate { b -> b.id to c.fuel.mileage(b.id, fills, rides) },
            readSms = s.fuelReadSms && c.fuel.canReadSms(),
            lastPrice = fills.sortedBy { it.timeMillis }.lastOrNull { it.pricePerLitre != null }?.pricePerLitre,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BikeFuel())

    fun addFill(bikeId: String, litres: Double, amount: Double?, price: Double?) {
        viewModelScope.launch { c.fuel.add(Fuel.newFill(bikeId, System.currentTimeMillis(), litres, amount, price, null, "typed")) }
    }

    fun updateFill(fill: FuelFill) {
        viewModelScope.launch { c.fuel.update(fill) }
    }

    fun confirmPrompt(prompt: com.ridetrack.app.fuel.FuelPrompt, litres: Double, amount: Double?, price: Double?) {
        viewModelScope.launch { c.fuel.confirm(prompt, litres, amount, price) }
    }

    fun dismissPrompt(prompt: com.ridetrack.app.fuel.FuelPrompt) {
        viewModelScope.launch { c.fuel.dismiss(prompt) }
    }

    fun deleteFill(id: String) {
        viewModelScope.launch { c.fuel.delete(id) }
    }

    fun setReadSms(on: Boolean) {
        viewModelScope.launch {
            c.settings.setFuelReadSms(on)
            // Turned on after a ride: look at recent pump stops again with the SMS.
            if (on) c.fuel.checkRecent()
        }
    }

    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<BikesUiState> = combine(c.bikes.observeBikes(), c.settings.settings, message, c.rides.observeCompleted()) { bikes, settings, msg, rides ->
        val now = java.time.ZonedDateTime.now()
        val real = rides.filter { it.source != com.ridetrack.telemetry.model.DataSourceKind.DEMO }
        BikesUiState(
            odometers = bikes.associate { it.id to Odometer.readingKm(it, rides) },
            lastRidden = bikes.associate { b -> b.id to com.ridetrack.app.ui.home.lastRiddenLabel(real.filter { it.bikeId == b.id }.maxOfOrNull { it.startTimeMillis }, now) },
            loading = false,
            bikes = bikes,
            selectedId = bikes.firstOrNull { it.id == settings.selectedBikeId }?.id ?: bikes.firstOrNull()?.id,
            sensors = c.sensorInventory.availability(),
            hasGps = c.sensorInventory.hasGpsHardware(),
            message = msg,
            care = BikeCare.decode(settings.bikeCare).groupBy { it.bikeId }.mapValues { (id, items) ->
                BikeCare.sorted(items, bikes.firstOrNull { it.id == id }?.let { Odometer.readingKm(it, rides) }, System.currentTimeMillis())
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BikesUiState())

    init {
        // Start km reminders counting once the bike has an odometer.
        viewModelScope.launch {
            state.collect { st ->
                if (st.loading) return@collect
                val settings = c.settings.settings.first()
                BikeCare.anchor(BikeCare.decode(settings.bikeCare), st.odometers)?.let { c.settings.setBikeCare(BikeCare.encode(it)) }
            }
        }
    }

    fun select(id: String) {
        viewModelScope.launch { c.settings.setSelectedBike(id) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            if (!c.bikes.deleteIfUnused(id)) {
                message.value = "This bike has recorded rides, so it can't be deleted."
            }
        }
    }

    fun dismissMessage() {
        message.value = null
    }

    /** Adds [item], or replaces the one with its id. */
    fun saveCare(item: CareItem) = editCare { list -> if (list.any { it.id == item.id }) list.map { if (it.id == item.id) item else it } else list + item }

    fun deleteCare(id: String) = editCare { list -> list.filterNot { it.id == id } }

    /** Done today, at the bike's current odometer: the countdown starts again. */
    fun markCareDone(item: CareItem) = editCare { list -> BikeCare.markDone(list, item.id, state.value.odometers[item.bikeId], System.currentTimeMillis()) }

    /** The last "done" taken back. */
    fun undoCare(item: CareItem) = editCare { list -> BikeCare.undo(list, item.id) }

    private fun editCare(change: (List<CareItem>) -> List<CareItem>) {
        viewModelScope.launch {
            val now = BikeCare.decode(c.settings.settings.first().bikeCare)
            c.settings.setBikeCare(BikeCare.encode(change(now)))
        }
    }
}

data class BikeForm(
    val make: String = "",
    val model: String = "",
    val year: String = "",
    val displacementCc: String = "",
    val weightKg: String = "",
    val fuelType: FuelType = FuelType.PETROL,
    val mountOrientation: MountOrientation = MountOrientation.PORTRAIT,
    val redlineRpm: String = "",
    val photoFile: String? = null,
    val photoBusy: Boolean = false,
    /** Whole km; blank = not set. */
    val odometerKm: String = "",
    /** The picked route colour (ARGB); null = [defaultColor]. */
    val routeColor: Int? = null,
    /** What the bike gets without a pick: by its place in the garage. */
    val defaultColor: Int = BikeColors.argb(BikeColors.PALETTE[0]),
) {
    val shownColor: Int get() = routeColor ?: defaultColor

    val odometerError: Boolean get() = odometerKm.isNotBlank() && (odometerKm.toLongOrNull() ?: -1) !in 0..2_000_000
    val redlineError: Boolean get() = redlineRpm.isNotBlank() && (redlineRpm.toIntOrNull() ?: 0) !in 2_000..25_000
    val yearError: Boolean get() = year.isNotBlank() && (year.toIntOrNull() ?: 0) !in 1900..2100
    val ccError: Boolean get() = displacementCc.isNotBlank() && (displacementCc.toIntOrNull() ?: 0) !in 1..5000
    val weightError: Boolean get() = weightKg.isNotBlank() && (weightKg.toIntOrNull() ?: 0) !in 1..2000
    val isValid: Boolean get() = (make.isNotBlank() || model.isNotBlank()) && !yearError && !ccError && !weightError && !redlineError && !odometerError && !photoBusy
}

class BikeEditViewModel(private val c: AppContainer, private val bikeId: String?) : ViewModel() {
    private val _form = MutableStateFlow(BikeForm())
    val form: StateFlow<BikeForm> = _form.asStateFlow()
    private var existing: Bike? = null
    val isNew: Boolean = bikeId == null
    private val id = bikeId ?: UUID.randomUUID().toString()
    /** Photos imported in this session; unsaved ones are cleaned up. */
    private val imported = mutableListOf<String>()
    private var saved = false
    /** The odometer as shown when the form opened; unchanged means keep the stored reading. */
    private var initialOdometer = ""

    init {
        if (bikeId == null) {
            viewModelScope.launch {
                // A new bike is the newest in the garage.
                val n = c.bikes.observeBikes().first().size
                _form.update { it.copy(defaultColor = BikeColors.argb(BikeColors.PALETTE[n % BikeColors.PALETTE.size])) }
            }
        }
        if (bikeId != null) {
            viewModelScope.launch {
                c.bikes.get(bikeId)?.let { b ->
                    existing = b
                    val reading = Odometer.readingKm(b, c.rides.observeCompleted().first())
                    initialOdometer = reading?.let { String.format(Locale.US, "%d", Units.fromKm(it).roundToLong()) }.orEmpty()
                    _form.value = BikeForm(
                        make = b.make,
                        model = b.model,
                        year = b.year?.toString().orEmpty(),
                        displacementCc = b.displacementCc?.toString().orEmpty(),
                        weightKg = b.weightKg?.toString().orEmpty(),
                        fuelType = b.fuelType,
                        mountOrientation = b.mountOrientation,
                        redlineRpm = b.redlineRpm?.toString().orEmpty(),
                        photoFile = b.photoFile,
                        odometerKm = initialOdometer,
                        routeColor = b.routeColor,
                        defaultColor = BikeColors.argb(BikeColors.default(b, c.bikes.observeBikes().first())),
                    )
                }
            }
        }
    }

    fun update(f: (BikeForm) -> BikeForm) = _form.update(f)

    fun pickPhoto(uri: Uri) {
        _form.update { it.copy(photoBusy = true) }
        viewModelScope.launch {
            val name = BikePhotos.import(c.appContext, uri, id)
            if (name != null) imported += name
            _form.update { it.copy(photoFile = name ?: it.photoFile, photoBusy = false) }
        }
    }

    fun removePhoto() = _form.update { it.copy(photoFile = null) }

    override fun onCleared() {
        // Drop photos that were picked but never saved (or replaced before saving).
        val keep = if (saved) _form.value.photoFile else existing?.photoFile
        val orphans = imported.filter { it != keep }
        if (orphans.isNotEmpty()) {
            c.appScope.launch { orphans.forEach { BikePhotos.delete(c.appContext, it) } }
        }
    }

    /** Saves and returns the bike id, or null if the form is invalid. */
    fun save(onSaved: (String) -> Unit) {
        val f = _form.value
        if (!f.isValid) return
        val prev = existing
        // A new reading restarts the count; rides from now on are added on top of it.
        val (odometer, odometerAt) = when {
            f.odometerKm.isBlank() -> null to null
            prev != null && f.odometerKm == initialOdometer -> prev.odometerKm to prev.odometerSetAtMillis
            // Typed in the rider's unit (km or mi); kept in km.
            else -> Units.toKm(f.odometerKm.toLong().toDouble()) to System.currentTimeMillis()
        }
        val bike = Bike(
            id = prev?.id ?: id,
            make = f.make.trim(),
            model = f.model.trim(),
            year = f.year.toIntOrNull(),
            displacementCc = f.displacementCc.toIntOrNull(),
            weightKg = f.weightKg.toIntOrNull(),
            fuelType = f.fuelType,
            mountOrientation = f.mountOrientation,
            calibration = prev?.calibration.takeIf { prev?.mountOrientation == f.mountOrientation },
            createdAtMillis = prev?.createdAtMillis ?: System.currentTimeMillis(),
            redlineRpm = f.redlineRpm.toIntOrNull(),
            photoFile = f.photoFile,
            odometerKm = odometer,
            odometerSetAtMillis = odometerAt,
            routeColor = f.routeColor,
        )
        viewModelScope.launch {
            c.bikes.save(bike)
            saved = true
            if (prev?.photoFile != null && prev.photoFile != bike.photoFile) BikePhotos.delete(c.appContext, prev.photoFile)
            val selected = c.settings.settings.first().selectedBikeId
            if (selected == null || prev == null) c.settings.setSelectedBike(bike.id)
            onSaved(bike.id)
        }
    }
}
