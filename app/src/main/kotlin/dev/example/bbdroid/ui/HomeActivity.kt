package dev.example.bbdroid.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.domain.HardwareKeyAction
import dev.example.bbdroid.domain.HardwareKeyRouter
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
        extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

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
            if (action != null && hardwareKeys.tryEmit(action)) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            val fromSwipeUp = intent.getBooleanExtra(dev.example.bbdroid.quickstep.QuickstepService.EXTRA_FROM_SWIPE_UP, false)
            homePressed.tryEmit(fromSwipeUp)
        }
        handleIntent(intent)
    }

    /** New-mail notification taps (open the Hub, or one mail in the reader) and the Microsoft sign-in redirect. */
    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            dev.example.bbdroid.data.mail.MailNotifier.ACTION_OPEN_HUB,
            "${packageName}.SHOW_HUB",
            -> viewModel.hub.show(null)
            dev.example.bbdroid.data.mail.MailNotifier.ACTION_OPEN_HUB_ITEM ->
                viewModel.hub.show(intent.getStringExtra(dev.example.bbdroid.data.mail.MailNotifier.EXTRA_HUB_KEY))
            OAuthRedirectActivity.ACTION -> intent.data?.let(viewModel.hub::finishMicrosoft)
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
}
