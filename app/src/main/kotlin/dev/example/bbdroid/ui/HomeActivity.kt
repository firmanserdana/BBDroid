package dev.example.bbdroid.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.BuildConfig
import dev.example.bbdroid.domain.HardwareKeyAction
import dev.example.bbdroid.domain.HardwareKeyRouter
import dev.example.bbdroid.domain.SpeedDialKeys
import dev.example.bbdroid.ui.theme.BBAccent
import dev.example.bbdroid.ui.theme.BBDroidTheme
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

private const val TAG = "BBDroid"
private const val REQ_CONFIGURE_WIDGET = 0xB10

/**
 * The home app. Single activity; everything else is Compose.
 * Registered with CATEGORY_HOME so the user can pick BBDroid as the default home app.
 */
class HomeActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()

    /** Fires when Home is pressed or swiped up while BBDroid is already showing (true = from swipe-up). */
    private val homePressed = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Hardware keyboard actions (BB10 type-to-search, Ctrl+H, Escape, DPAD page switching). */
    private val hardwareKeys = MutableSharedFlow<HardwareKeyAction>(
        extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val speedDialKeys = SpeedDialKeys { viewModel.appForSpeedDial(it) != null }

    /** System dialog asking the user to allow BBDroid to host a widget. */
    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = viewModel.pendingWidgetId ?: return@registerForActivityResult
        if (result.resultCode == RESULT_OK) configureOrAdd(id) else cancelPending(id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Always light icons: BBDroid is dark regardless of the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Log.i(TAG, "HomeActivity created")
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val accentId by viewModel.accentId.collectAsStateWithLifecycle()
            val accentColor = BBAccent.resolveColor(BBAccent.fromId(accentId), this)
            BBDroidTheme(accent = accentColor) {
                HomeScreen(
                    viewModel = viewModel,
                    homePressed = homePressed,
                    hardwareKeys = hardwareKeys,
                    onAddWidget = ::addWidget,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.widgets.host.startListening()
    }

    override fun onResume() {
        super.onResume()
        dev.example.bbdroid.quickstep.QuickstepService.homeResumed = true
        // User may have just granted/revoked access in Settings.
        viewModel.hub.refreshAccess()
        viewModel.refreshContactsAccess()
        viewModel.refreshRecents()
        viewModel.mediaFrames.refresh()
    }

    override fun onPause() {
        dev.example.bbdroid.quickstep.QuickstepService.homeResumed = false
        speedDialKeys.clear()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        viewModel.widgets.host.stopListening()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0 || event.isLongPress) {
            val action = HardwareKeyRouter.route(
                keyCode = keyCode,
                unicodeChar = event.unicodeChar,
                isCtrlPressed = event.isCtrlPressed,
                isAltPressed = event.isAltPressed,
                isMetaPressed = event.isMetaPressed,
                isLongPress = event.isLongPress,
            )
            speedDialKeys.onDown(keyCode, action).forEach(hardwareKeys::tryEmit)
            if (action != null) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val typed = speedDialKeys.onUp(keyCode)
        if (typed.isEmpty()) return super.onKeyUp(keyCode, event)
        if (!event.isCanceled) typed.forEach(hardwareKeys::tryEmit)
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            val fromSwipeUp = intent.getBooleanExtra(dev.example.bbdroid.quickstep.QuickstepService.EXTRA_FROM_SWIPE_UP, false)
            if (!intent.hasExtra(EXTRA_REQUEST)) homePressed.tryEmit(fromSwipeUp)
        }
        handleIntent(intent)
    }

    /** New-mail notification taps (open the Hub, or one mail in the reader) and the Microsoft sign-in redirect. */
    private fun handleIntent(intent: Intent?) {
        val argument = intent?.getStringExtra(EXTRA_ARGUMENT)
        when (intent?.getStringExtra(EXTRA_REQUEST)) {
            REQUEST_HUB -> viewModel.hub.show(argument)
            REQUEST_MICROSOFT -> argument?.let { viewModel.hub.finishMicrosoft(it.toUri()) }
        }
    }

    // --- Adding a widget frame: allocate id -> bind (may ask user) -> configure (if needed) -> add ---

    private fun addWidget(info: AppWidgetProviderInfo) {
        val widgets = viewModel.widgets
        val id = widgets.allocate()
        viewModel.pendingWidgetId = id
        if (widgets.bindIfAllowed(id, info)) {
            configureOrAdd(id)
        } else {
            bindWidget.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
            )
        }
    }

    private fun configureOrAdd(id: Int) {
        val widgets = viewModel.widgets
        val info = widgets.info(id) ?: return cancelPending(id)
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure != null && !optional) {
            try {
                widgets.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIGURE_WIDGET, null)
                return
            } catch (e: Exception) { // ActivityNotFoundException / SecurityException from odd providers
                Log.w(TAG, "Configure activity failed for $id; adding unconfigured", e)
            }
        }
        finishAdd(id)
    }

    @Deprecated("AppWidgetHost configure API only reports through onActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_CONFIGURE_WIDGET) return super.onActivityResult(requestCode, resultCode, data)
        val id = viewModel.pendingWidgetId ?: return
        if (resultCode == RESULT_OK) finishAdd(id) else cancelPending(id)
    }

    private fun finishAdd(id: Int) {
        viewModel.widgets.add(id)
        viewModel.pendingWidgetId = null
        viewModel.setPickerOpen(false)
    }

    private fun cancelPending(id: Int) {
        viewModel.widgets.discard(id)
        viewModel.pendingWidgetId = null
    }

    companion object {
        private const val EXTRA_REQUEST = "${BuildConfig.APPLICATION_ID}.REQUEST"
        private const val EXTRA_ARGUMENT = "${BuildConfig.APPLICATION_ID}.ARGUMENT"
        private const val REQUEST_HUB = "hub"
        private const val REQUEST_MICROSOFT = "microsoft"

        /** Shows the Hub, with the item [key] open in the reader if given. */
        fun hubIntent(context: Context, key: String? = null): Intent = homeIntent(context, REQUEST_HUB, key)

        /** Finishes the Microsoft sign-in the browser came back from. */
        fun microsoftIntent(context: Context, redirect: Uri): Intent = homeIntent(context, REQUEST_MICROSOFT, redirect.toString())

        /**
         * The same kind of HOME intent the swipe-up gesture sends, so both reach the same home screen. As a priv-app
         * BBDroid is also the system's recents component, and Android opens its other intents in a separate task.
         */
        private fun homeIntent(context: Context, request: String, argument: String?): Intent =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setPackage(context.packageName)
                .setIdentifier("$request:${argument.orEmpty()}") // PendingIntents ignore extras when comparing
                .putExtra(EXTRA_REQUEST, request)
                .putExtra(EXTRA_ARGUMENT, argument)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
