package com.pokeradar.fakegps

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.pokeradar.fakegps.databinding.ActivityMainBinding
import com.pokeradar.fakegps.geocode.GeocodeResult
import com.pokeradar.fakegps.geocode.NominatimClient
import com.pokeradar.fakegps.location.FakeLocationService
import com.pokeradar.fakegps.ui.JoystickView
import com.pokeradar.fakegps.util.GeoMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

class MainActivity : AppCompatActivity() {

    companion object {
        private const val DEFAULT_ZOOM = 17.0
        private const val JOYSTICK_TICK_MS = 300L
        private const val JOYSTICK_MAX_SPEED_MPS = 8.0 // roughly a fast jog
    }

    private lateinit var binding: ActivityMainBinding
    private val uiJob = Job()
    private val uiScope = CoroutineScope(Dispatchers.Main + uiJob)

    private var fakeLocationService: FakeLocationService? = null
    private var serviceBound = false

    private var selectedPoint: GeoPoint? = null
    private var marker: Marker? = null

    private var joystickDirection = Pair(0f, 0f)
    private val joystickHandler = Handler(Looper.getMainLooper())
    private var joystickTicking = false

    private lateinit var nominatimClient: NominatimClient

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            fakeLocationService = (binder as FakeLocationService.LocalBinder).getService()
            serviceBound = true
            refreshMockButtonState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            fakeLocationService = null
            serviceBound = false
        }
    }

    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshMockButtonState() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        nominatimClient = NominatimClient(appUserAgent = "${packageName}/1.0")

        setupMap()
        setupSearch()
        setupControls()
        requestNeededPermissions()
    }

    // ---------------------------------------------------------------------
    // Map
    // ---------------------------------------------------------------------

    private fun setupMap() {
        binding.map.setTileSource(TileSourceFactory.MAPNIK)
        binding.map.setMultiTouchControls(true)
        binding.map.controller.setZoom(DEFAULT_ZOOM)

        val startPoint = lastKnownRealLocation() ?: GeoPoint(-23.5505, -46.6333) // São Paulo fallback
        binding.map.controller.setCenter(startPoint)

        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                selectPoint(p)
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        }
        binding.map.overlays.add(MapEventsOverlay(receiver))
    }

    private fun lastKnownRealLocation(): GeoPoint? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return null

        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            val location = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
            if (location != null) return GeoPoint(location.latitude, location.longitude)
        }
        return null
    }

    private fun selectPoint(point: GeoPoint) {
        selectedPoint = point
        if (marker == null) {
            marker = Marker(binding.map).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                binding.map.overlays.add(this)
            }
        }
        marker?.position = point
        binding.map.invalidate()

        binding.statusText.text = getString(R.string.status_point_selected, point.latitude, point.longitude)
        refreshMockButtonState()

        fakeLocationService?.takeIf { it.isMocking }?.updateLocation(point.latitude, point.longitude)
    }

    private fun moveMapAndMarker(point: GeoPoint) {
        binding.map.controller.animateTo(point)
        selectPoint(point)
    }

    // ---------------------------------------------------------------------
    // Search
    // ---------------------------------------------------------------------

    private fun setupSearch() {
        binding.searchInput.setOnEditorActionListener { _, actionId, event ->
            val isSearchAction = actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isSearchAction) {
                performSearch()
                true
            } else {
                false
            }
        }
        binding.searchButton.setOnClickListener { performSearch() }
    }

    private fun performSearch() {
        val query = binding.searchInput.text?.toString().orEmpty()
        if (query.isBlank()) return

        uiScope.launch {
            val results = runCatching { nominatimClient.search(query) }.getOrDefault(emptyList())
            if (results.isEmpty()) {
                Toast.makeText(this@MainActivity, R.string.error_search_failed, Toast.LENGTH_SHORT).show()
                binding.searchResultsCard.visibility = android.view.View.GONE
                return@launch
            }
            showSearchResults(results)
        }
    }

    private fun showSearchResults(results: List<GeocodeResult>) {
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            results.map { it.displayName },
        )
        binding.searchResults.adapter = adapter
        binding.searchResultsCard.visibility = android.view.View.VISIBLE
        binding.searchResults.setOnItemClickListener { _, _, position, _ ->
            val result = results[position]
            binding.searchResultsCard.visibility = android.view.View.GONE
            binding.searchInput.setText(result.displayName)
            moveMapAndMarker(GeoPoint(result.lat, result.lon))
        }
    }

    // ---------------------------------------------------------------------
    // Mock location controls
    // ---------------------------------------------------------------------

    private fun setupControls() {
        binding.btnToggleMock.setOnClickListener { onToggleMockClicked() }
        binding.btnOpenDevSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        }
        binding.btnToggleJoystick.setOnClickListener { toggleJoystick() }
        binding.fabMyLocation.setOnClickListener {
            lastKnownRealLocation()?.let { moveMapAndMarker(it) }
                ?: Toast.makeText(this, R.string.permission_location_rationale, Toast.LENGTH_SHORT).show()
        }
        binding.joystick.listener = JoystickView.Listener { dx, dy -> onJoystickDirectionChanged(dx, dy) }
    }

    private fun onToggleMockClicked() {
        val service = fakeLocationService ?: return
        if (service.isMocking) {
            service.stopMocking()
            binding.statusText.text = selectedPoint?.let {
                getString(R.string.status_point_selected, it.latitude, it.longitude)
            } ?: getString(R.string.status_idle)
        } else {
            val point = selectedPoint ?: return
            try {
                service.startMocking(point.latitude, point.longitude)
                binding.statusText.text = getString(R.string.status_mocking_active, point.latitude, point.longitude)
                binding.mockWarningRow.visibility = android.view.View.GONE
            } catch (e: SecurityException) {
                binding.mockWarningRow.visibility = android.view.View.VISIBLE
                Toast.makeText(this, R.string.error_set_mock_provider, Toast.LENGTH_LONG).show()
            }
        }
        refreshMockButtonState()
    }

    private fun refreshMockButtonState() {
        val service = fakeLocationService
        val mocking = service?.isMocking == true
        binding.btnToggleMock.isEnabled = selectedPoint != null && service != null
        binding.btnToggleMock.text = getString(if (mocking) R.string.btn_stop_mock else R.string.btn_start_mock)
        binding.btnToggleMock.setIconResource(if (mocking) R.drawable.ic_stop else R.drawable.ic_play)
    }

    // ---------------------------------------------------------------------
    // Joystick movement
    // ---------------------------------------------------------------------

    private fun toggleJoystick() {
        val show = binding.joystick.visibility != android.view.View.VISIBLE
        binding.joystick.visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
        if (!show) onJoystickDirectionChanged(0f, 0f)
    }

    private fun onJoystickDirectionChanged(dx: Float, dy: Float) {
        joystickDirection = Pair(dx, dy)
        if ((dx != 0f || dy != 0f) && !joystickTicking) {
            joystickTicking = true
            joystickHandler.post(joystickTick)
        }
    }

    private val joystickTick = object : Runnable {
        override fun run() {
            val (dx, dy) = joystickDirection
            if (dx == 0f && dy == 0f) {
                joystickTicking = false
                return
            }
            applyJoystickMovement(dx, dy)
            joystickHandler.postDelayed(this, JOYSTICK_TICK_MS)
        }
    }

    private fun applyJoystickMovement(dx: Float, dy: Float) {
        val current = selectedPoint ?: return
        val dtSeconds = JOYSTICK_TICK_MS / 1000.0
        val eastMeters = dx * JOYSTICK_MAX_SPEED_MPS * dtSeconds
        val northMeters = -dy * JOYSTICK_MAX_SPEED_MPS * dtSeconds

        val offset = GeoMath.offset(current.latitude, current.longitude, eastMeters, northMeters)
        val newPoint = GeoPoint(offset[0], offset[1])
        selectedPoint = newPoint

        marker?.position = newPoint
        binding.map.controller.setCenter(newPoint)
        binding.map.invalidate()

        val service = fakeLocationService
        if (service?.isMocking == true) {
            service.updateLocation(newPoint.latitude, newPoint.longitude)
            binding.statusText.text = getString(R.string.status_mocking_active, newPoint.latitude, newPoint.longitude)
        }
    }

    // ---------------------------------------------------------------------
    // Permissions & lifecycle
    // ---------------------------------------------------------------------

    private fun requestNeededPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    override fun onStart() {
        super.onStart()
        binding.map.onResume()
        val intent = Intent(this, FakeLocationService::class.java)
        startService(intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        binding.map.onPause()
        if (serviceBound) {
            unbindService(serviceConnection)
            serviceBound = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        joystickHandler.removeCallbacksAndMessages(null)
        uiJob.cancel()
    }
}
