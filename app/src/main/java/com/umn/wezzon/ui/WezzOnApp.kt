package com.umn.wezzon.ui

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.umn.wezzon.R
import com.umn.wezzon.data.CardBrand
import com.umn.wezzon.data.PaymentCardsRepository
import com.umn.wezzon.data.SavedCard
import com.umn.wezzon.data.UserPrefs
import com.umn.wezzon.data.UserPrefsRepository
import com.umn.wezzon.navigation.Destinations
import com.umn.wezzon.ui.gallery.GalleryScreen
import com.umn.wezzon.ui.home.HomeScreen
import com.umn.wezzon.ui.home.HomeViewModel
import com.umn.wezzon.ui.home.HomeViewModelFactory
import com.umn.wezzon.ui.slideshow.SlideshowScreen
import com.umn.wezzon.ui.theme.WezzOnTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ROUTE_PAYMENT = "payment"

// Visual + gesture tuning
private val HOOK_WIDTH_DP = 20.dp
private val HOOK_HEIGHT_DP = 72.dp
private val NAV_DRAWER_WIDTH_DP = 230.dp
private val SETTINGS_SHEET_WIDTH_DP = 220.dp

private const val SETTINGS_SHEET_HEIGHT_FRACTION = 0.7f
private const val PANEL_ANIMATION_DURATION_MS = 250

@Composable
fun WezzOnApp() {
    WezzOnTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            WezzOnScaffold()
        }
    }
}

@Composable
private fun WezzOnScaffold() {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val appContext = context.applicationContext

    // DataStore-backed user + payment repositories
    val userRepo = remember { UserPrefsRepository(appContext) }
    val paymentRepo = remember { PaymentCardsRepository(appContext) }

    val userPrefs by userRepo.userPrefs.collectAsStateWithLifecycle(initialValue = UserPrefs())
    val cards by paymentRepo.cards.collectAsStateWithLifecycle(initialValue = emptyList())
    val selectedCardId by paymentRepo.selectedCardId.collectAsStateWithLifecycle(initialValue = null)

    val hasAnyCard = cards.isNotEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val drawerWidthPx = with(density) { NAV_DRAWER_WIDTH_DP.toPx() }
        val settingsWidthPx = with(density) { SETTINGS_SHEET_WIDTH_DP.toPx() }

        // LEFT cluster
        val leftClosedX = -drawerWidthPx
        val leftOpenX = 0f
        val leftOffset = remember(drawerWidthPx) { Animatable(leftClosedX) }

        // RIGHT cluster
        val rightOpenX =
            screenWidthPx - (settingsWidthPx + with(density) { HOOK_WIDTH_DP.toPx() })
        val rightClosedX = screenWidthPx - with(density) { HOOK_WIDTH_DP.toPx() }
        val rightOffset = remember(screenWidthPx, settingsWidthPx) { Animatable(rightClosedX) }

        val leftOpenThresholdPx = drawerWidthPx / 2f
        val leftCloseThresholdPx = drawerWidthPx / 3f

        val rightOpenThresholdPx = settingsWidthPx / 2f
        val rightCloseThresholdPx = settingsWidthPx / 3f

        val showMessage: (String) -> Unit = { msg ->
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }

        val openLeftDrawer: () -> Unit = {
            scope.launch {
                leftOffset.stop()
                leftOffset.animateTo(
                    targetValue = leftOpenX,
                    animationSpec = tween(PANEL_ANIMATION_DURATION_MS)
                )
            }
        }

        val closeLeftDrawer: () -> Unit = {
            scope.launch {
                leftOffset.stop()
                leftOffset.animateTo(
                    targetValue = leftClosedX,
                    animationSpec = tween(PANEL_ANIMATION_DURATION_MS)
                )
            }
        }

        val navigateToPayment: () -> Unit = {
            navController.navigate(ROUTE_PAYMENT)
        }

        // MAIN CONTENT
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Destinations.Home.route,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(Destinations.Home.route) {
                        val homeViewModel: HomeViewModel = viewModel(
                            factory = HomeViewModelFactory(userRepo, paymentRepo)
                        )

                        HomeScreen(
                            viewModel = homeViewModel,
                            isLoggedIn = userPrefs.isLoggedIn,
                            hasPaymentMethod = hasAnyCard,
                            onOpenLoginDrawer = openLeftDrawer,
                            onNavigateToPayment = navigateToPayment
                        )
                    }


                    composable(Destinations.Gallery.route) {
                        GalleryScreen()
                    }

                    composable(Destinations.Slideshow.route) {
                        SlideshowScreen()
                    }

                    composable(ROUTE_PAYMENT) {
                        com.umn.wezzon.ui.payment.PaymentScreen(
                            cards = cards,
                            selectedCardId = selectedCardId,
                            onBack = { navController.popBackStack() },
                            onSelectCard = { id ->
                                scope.launch { paymentRepo.selectCard(id) }
                            },
                            onRemoveCard = { id ->
                                scope.launch { paymentRepo.removeCard(id) }
                            },
                            onAddCard = { numberDigits, holder, expM, expY, zipDigits ->
                                scope.launch {
                                    val result = paymentRepo.addCard(
                                        fullNumberDigits = numberDigits,
                                        holderName = holder,
                                        expMonth = expM,
                                        expYear = expY,
                                        zipDigits = zipDigits
                                    )

                                    if (result.isSuccess) {
                                        Toast.makeText(context, "Card added.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            result.exceptionOrNull()?.message ?: "Failed to add card",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // LEFT SIDEBAR
        LeftSidebarWithHook(
            clusterOffset = leftOffset,
            closedX = leftClosedX,
            openX = leftOpenX,
            drawerWidthDp = NAV_DRAWER_WIDTH_DP,
            hookWidthDp = HOOK_WIDTH_DP,
            openThresholdPx = leftOpenThresholdPx,
            closeThresholdPx = leftCloseThresholdPx,
            userPrefs = userPrefs,
            onLogin = { username, password ->
                scope.launch { userRepo.login(username, password) }
            },
            onLogout = {
                scope.launch { userRepo.logout() }
            },
            onPaymentClick = {
                // Payment is only shown when logged in, but keep logic safe.
                if (!userPrefs.isLoggedIn) {
                    Toast.makeText(context, "Please log in first.", Toast.LENGTH_SHORT).show()
                    openLeftDrawer()
                    return@LeftSidebarWithHook
                }
                navigateToPayment()
                closeLeftDrawer()
            },
            onMessage = { msg -> showMessage(msg) }
        )

        // RIGHT SETTINGS SIDEBAR
        RightSettingsWithHook(
            clusterOffset = rightOffset,
            closedX = rightClosedX,
            openX = rightOpenX,
            sheetWidthDp = SETTINGS_SHEET_WIDTH_DP,
            hookWidthDp = HOOK_WIDTH_DP,
            openThresholdPx = rightOpenThresholdPx,
            closeThresholdPx = rightCloseThresholdPx,
            onFullyClosed = { }
        )
    }
}

/**
 * Generic drag logic used for both sidebars as a Modifier extension.
 */
private fun Modifier.setupSidebarDragGesture(
    clusterOffset: Animatable<Float, AnimationVector1D>,
    closedX: Float,
    openX: Float,
    openThresholdPx: Float,
    closeThresholdPx: Float,
    scope: CoroutineScope
): Modifier = this.pointerInput(Unit) {
    val minX = minOf(closedX, openX)
    val maxX = maxOf(closedX, openX)

    var startX = clusterOffset.value

    detectDragGestures(
        onDragStart = {
            startX = clusterOffset.value
            scope.launch { clusterOffset.stop() }
        },
        onDragEnd = {
            val endX = clusterOffset.value

            scope.launch {
                val startedClosed =
                    abs(startX - closedX) < abs(startX - openX) + 1e-3f
                val startedOpen =
                    abs(startX - openX) < abs(startX - closedX) + 1e-3f

                if (startedClosed) {
                    val movedFromClosed = abs(endX - closedX)
                    if (movedFromClosed >= openThresholdPx) {
                        clusterOffset.animateTo(openX, tween(PANEL_ANIMATION_DURATION_MS))
                    } else {
                        clusterOffset.animateTo(closedX, tween(PANEL_ANIMATION_DURATION_MS))
                    }
                } else if (startedOpen) {
                    val movedFromOpen = abs(endX - openX)
                    if (movedFromOpen >= closeThresholdPx) {
                        clusterOffset.animateTo(closedX, tween(PANEL_ANIMATION_DURATION_MS))
                    } else {
                        clusterOffset.animateTo(openX, tween(PANEL_ANIMATION_DURATION_MS))
                    }
                } else {
                    val distToClosed = abs(endX - closedX)
                    val distToOpen = abs(endX - openX)
                    val target = if (distToOpen < distToClosed) openX else closedX
                    clusterOffset.animateTo(target, tween(PANEL_ANIMATION_DURATION_MS))
                }
            }
        },
        onDragCancel = {
            scope.launch {
                val current = clusterOffset.value
                val distToClosed = abs(current - closedX)
                val distToOpen = abs(current - openX)
                val target = if (distToOpen < distToClosed) openX else closedX
                clusterOffset.animateTo(target, tween(PANEL_ANIMATION_DURATION_MS))
            }
        }
    ) { change, dragAmount ->
        val newX = (clusterOffset.value + dragAmount.x).coerceIn(minX, maxX)
        scope.launch { clusterOffset.snapTo(newX) }
        change.consume()
    }
}

private enum class DrawerAction {
    Payment,
    Account,
    SafetyHub,
    SendGift,
    Help,
    ReferFriend,
    SwitchUser,
    Logout
}

private data class DrawerItemModel(
    val action: DrawerAction,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun LeftSidebarWithHook(
    clusterOffset: Animatable<Float, AnimationVector1D>,
    closedX: Float,
    openX: Float,
    drawerWidthDp: Dp,
    hookWidthDp: Dp,
    openThresholdPx: Float,
    closeThresholdPx: Float,
    userPrefs: UserPrefs,
    onLogin: (String, String) -> Unit,
    onLogout: () -> Unit,
    onPaymentClick: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()

    val drawerItems = remember {
        listOf(
            DrawerItemModel(DrawerAction.Payment, "Payment", Icons.Filled.Payment),
            DrawerItemModel(DrawerAction.Account, "Account", Icons.Filled.AccountCircle),
            DrawerItemModel(DrawerAction.SafetyHub, "Safety Hub", Icons.Filled.Security),
            DrawerItemModel(DrawerAction.SendGift, "Send a gift", Icons.Filled.CardGiftcard),
            DrawerItemModel(DrawerAction.Help, "Help", Icons.Filled.Help),
            DrawerItemModel(DrawerAction.ReferFriend, "Refer a friend", Icons.Filled.Group),
            DrawerItemModel(DrawerAction.SwitchUser, "Switch user", Icons.Filled.SwitchAccount),
            DrawerItemModel(DrawerAction.Logout, "Log out", Icons.Filled.Logout)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .offset { IntOffset(clusterOffset.value.roundToInt(), 0) }
                .setupSidebarDragGesture(
                    clusterOffset = clusterOffset,
                    closedX = closedX,
                    openX = openX,
                    openThresholdPx = openThresholdPx,
                    closeThresholdPx = closeThresholdPx,
                    scope = scope
                )
        ) {
            // Drawer panel
            Box(
                modifier = Modifier
                    .width(drawerWidthDp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp)
                ) {
                    if (!userPrefs.isLoggedIn) {
                        DrawerLoginContent(
                            onLogin = onLogin,
                            onForgot = { onMessage("Forgot username/password: not implemented yet") },
                            onSignUp = { onMessage("Sign up: not implemented yet") }
                        )
                    } else {
                        DrawerProfileHeader(userPrefs = userPrefs)

                        Spacer(Modifier.height(8.dp))
                        Divider()
                        Spacer(Modifier.height(8.dp))

                        drawerItems.forEach { item ->
                            NavigationDrawerItem(
                                label = { Text(item.title) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                selected = false,
                                onClick = {
                                    when (item.action) {
                                        DrawerAction.Payment -> onPaymentClick()
                                        DrawerAction.Logout -> onLogout()
                                        DrawerAction.SwitchUser -> onLogout()
                                        else -> onMessage("${item.title}: not implemented yet")
                                    }
                                },
                                modifier = Modifier.padding(
                                    NavigationDrawerItemDefaults.ItemPadding
                                )
                            )
                        }
                    }
                }
            }

            // Hook attached to right edge of sidebar, centered vertically
            Box(
                modifier = Modifier.fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                HookVisual(hookWidthDp = hookWidthDp, isLeft = true)
            }
        }
    }
}

@Composable
private fun DrawerLoginContent(
    onLogin: (String, String) -> Unit,
    onForgot: () -> Unit,
    onSignUp: () -> Unit
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = "Login",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = { onLogin(username, password) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Log in")
        }

        Spacer(Modifier.height(10.dp))

        TextButton(
            onClick = onForgot,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Forgot username/password?")
        }

        TextButton(
            onClick = onSignUp,
            modifier = Modifier.align(Alignment.Start)
        ) {
            Text("Sign up")
        }
    }
}

@Composable
private fun DrawerProfileHeader(
    userPrefs: UserPrefs
) {
    val context = LocalContext.current

    val avatarResId = remember(userPrefs.avatarResName) {
        val id = context.resources.getIdentifier(
            userPrefs.avatarResName,
            "drawable",
            context.packageName
        )
        if (id != 0) id else R.drawable.ic_launcher_foreground
    }

    val balanceText = remember(userPrefs.balanceCents) {
        val dollars = userPrefs.balanceCents / 100
        if (userPrefs.balanceCents >= 0) "+$$dollars" else "-$$dollars"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF26C6DA), Color(0xFF00838F))
                )
            )
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = avatarResId),
                contentDescription = "Profile photo",
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                contentScale = ContentScale.Crop
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = userPrefs.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = userPrefs.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = balanceText,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF2E7D32)
                )
            }
        }
    }
}

/**
 * RIGHT settings sidebar + hook cluster on the right edge.
 */
@Composable
private fun RightSettingsWithHook(
    clusterOffset: Animatable<Float, AnimationVector1D>,
    closedX: Float,
    openX: Float,
    sheetWidthDp: Dp,
    hookWidthDp: Dp,
    openThresholdPx: Float,
    closeThresholdPx: Float,
    onFullyClosed: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isVisible = abs(clusterOffset.value - closedX) > 1f

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim
        if (isVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        onClick = {
                            scope.launch {
                                clusterOffset.animateTo(
                                    targetValue = closedX,
                                    animationSpec = tween(PANEL_ANIMATION_DURATION_MS)
                                )
                                onFullyClosed()
                            }
                        },
                        indication = null,
                        interactionSource = remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        }
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxHeight(SETTINGS_SHEET_HEIGHT_FRACTION)
                .offset { IntOffset(clusterOffset.value.roundToInt(), 0) }
                .align(Alignment.CenterStart)
                .setupSidebarDragGesture(
                    clusterOffset = clusterOffset,
                    closedX = closedX,
                    openX = openX,
                    openThresholdPx = openThresholdPx,
                    closeThresholdPx = closeThresholdPx,
                    scope = scope
                )
        ) {
            // Hook at left edge of settings cluster, centered vertically
            Box(
                modifier = Modifier.fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                HookVisual(hookWidthDp = hookWidthDp, isLeft = false)
            }

            // Settings panel
            Box(
                modifier = Modifier
                    .width(sheetWidthDp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Settings sidebar (empty for now).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

/**
 * Visual representation of the hook "handle".
 * - Left hook: rounded on right side only (horizontal half-pill).
 * - Right hook: rounded on left side only.
 */
@Composable
private fun HookVisual(
    hookWidthDp: Dp,
    isLeft: Boolean
) {
    val shape = if (isLeft) {
        RoundedCornerShape(
            topStart = 0.dp,
            bottomStart = 0.dp,
            topEnd = HOOK_HEIGHT_DP / 2,
            bottomEnd = HOOK_HEIGHT_DP / 2
        )
    } else {
        RoundedCornerShape(
            topStart = HOOK_HEIGHT_DP / 2,
            bottomStart = HOOK_HEIGHT_DP / 2,
            topEnd = 0.dp,
            bottomEnd = 0.dp
        )
    }

    Box(
        modifier = Modifier
            .width(hookWidthDp)
            .height(HOOK_HEIGHT_DP)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
        )
    }
}

// -------------------------------
// PAYMENT SCREEN (FULL PAGE)
// -------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentScreen(
    cards: List<SavedCard>,
    selectedCardId: String?,
    onBack: () -> Unit,
    onSelectCard: (String) -> Unit,
    onRemoveCard: (String) -> Unit,
    onAddCard: (numberDigits: String, holder: String, expMonth: Int, expYear: Int) -> Unit
) {
    val context = LocalContext.current

    var numberInput by rememberSaveable { mutableStateOf("") }
    var holderInput by rememberSaveable { mutableStateOf("") }
    var expMonthInput by rememberSaveable { mutableStateOf("") }
    var expYearInput by rememberSaveable { mutableStateOf("") }
    var cvvInput by rememberSaveable { mutableStateOf("") } // UI only (not stored)

    val numberDigits = remember(numberInput) {
        numberInput.filter { it.isDigit() }.take(19)
    }

    val detectedBrand = remember(numberDigits) {
        PaymentCardsRepository.detectBrand(numberDigits)
    }

    val expMonthInt = expMonthInput.toIntOrNull()
    val expYearInt = expYearInput.toIntOrNull()

    val isFormValid = remember(numberDigits, holderInput, expMonthInt, expYearInt) {
        numberDigits.length >= 13 &&
                holderInput.isNotBlank() &&
                (expMonthInt != null && expMonthInt in 1..12) &&
                (expYearInt != null && expYearInt in 2024..2099)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Payment") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = "Saved cards (${cards.size}/5)",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            if (cards.isEmpty()) {
                Text(
                    text = "No cards yet. Add your first card below.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                cards.forEach { card ->
                    SavedCardRow(
                        card = card,
                        selected = card.id == selectedCardId,
                        onSelect = { onSelectCard(card.id) },
                        onRemove = { onRemoveCard(card.id) }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            Divider()
            Spacer(Modifier.height(14.dp))

            Text(
                text = "Add a new card",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            // Brand preview
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CreditCard, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (detectedBrand) {
                        CardBrand.VISA -> "Visa detected"
                        CardBrand.MASTERCARD -> "Mastercard detected"
                        CardBrand.AMEX -> "Amex detected"
                        CardBrand.DISCOVER -> "Discover detected"
                        else -> "Card type: Unknown"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = numberInput,
                onValueChange = { numberInput = it },
                label = { Text("Card number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = holderInput,
                onValueChange = { holderInput = it },
                label = { Text("Cardholder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = expMonthInput,
                    onValueChange = { expMonthInput = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("MM") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = expYearInput,
                    onValueChange = { expYearInput = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("YYYY") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cvvInput,
                    onValueChange = { cvvInput = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("CVV") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            val canAddMore = cards.size < 5

            Button(
                onClick = {
                    if (!canAddMore) {
                        Toast.makeText(context, "Maximum 5 cards reached.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (!isFormValid) {
                        Toast.makeText(context, "Please fill the form correctly.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    onAddCard(
                        numberDigits,
                        holderInput.trim(),
                        expMonthInt!!,
                        expYearInt!!
                    )

                    // Clear form
                    numberInput = ""
                    holderInput = ""
                    expMonthInput = ""
                    expYearInput = ""
                    cvvInput = ""
                },
                enabled = canAddMore,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (canAddMore) "Add card" else "Card limit reached")
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Note: cards are stored locally (no server validation).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SavedCardRow(
    card: SavedCard,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelect() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onSelect)

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${card.brand.name} •••• ${card.last4}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Exp: ${card.expMonth.toString().padStart(2, '0')}/${card.expYear}  •  ${card.holderName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove card")
            }
        }
    }
}
