@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.pocketnotes.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pocketnotes.BuildConfig
import app.pocketnotes.data.ArticleBlock
import app.pocketnotes.data.LinkCollection
import app.pocketnotes.data.LinkKind
import app.pocketnotes.data.OpenPlace
import app.pocketnotes.data.isImage
import app.pocketnotes.data.placeToOpen
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val LINKS = "links"
private const val POCKETS = "collections"
private const val POCKET = "collection/{id}"
private const val DETAIL = "link/{id}"
private const val READER = "read/{id}"
private const val SUGGESTIONS = "suggestions"
private const val TASTE = "taste"
private const val SETTINGS = "settings"
private const val IMAGE = "image/{id}"
private const val BROWSER = "web/{address}"

/** Files get no other ending than the one the app gives them. */
private const val BACKUP_TYPE = "application/octet-stream"

/** Which collection the collection sheet is for: a new one, or the one with this id. */
private const val NEW_POCKET = 0L

/** Languages and place are asked once, before anything else, also of people who had the app before it asked. */
@Composable
fun PocketNotesRoot(viewModel: PocketNotesViewModel, saveViewModel: SaveViewModel) {
    val taste by viewModel.suggestionState.collectAsStateWithLifecycle()
    if (taste.place == null) TasteScreen(taste.languages, null, onBack = null, onDone = viewModel::setTaste) else Main(viewModel, saveViewModel)
}

/** The screens that are side by side in the bar at the bottom. */
private val tabs = setOf(LINKS, SUGGESTIONS, POCKETS)
private val withNavBar = tabs + POCKET
private val withId = listOf(navArgument("id") { type = NavType.LongType })

private typealias Move = AnimatedContentTransitionScope<NavBackStackEntry>

private val Move.betweenTabs get() = initialState.destination.route in tabs && targetState.destination.route in tabs

/** Between a list and a link's page the picture travels, which is movement enough. A web page is too heavy to slide. */
private val Move.fadesOnly get() = listOf(initialState, targetState).any { it.destination.route == DETAIL || it.destination.route == BROWSER || it.destination.route == IMAGE }

private fun Move.arrive(forward: Boolean): EnterTransition = when {
    betweenTabs -> fadeIn(tween(220, delayMillis = 60)) + scaleIn(tween(280, delayMillis = 60), initialScale = 0.98f)
    fadesOnly -> fadeIn(tween(CALM))
    else -> fadeIn(tween(CALM)) + slideInHorizontally(tween(CALM)) { if (forward) it / 6 else -it / 12 }
}

private fun Move.leave(forward: Boolean): ExitTransition = when {
    betweenTabs -> fadeOut(tween(90))
    fadesOnly -> fadeOut(tween(CALM))
    else -> fadeOut(tween(QUICK)) + slideOutHorizontally(tween(CALM)) { if (forward) -it / 12 else it / 6 }
}

/** A screen whose pictures can travel to another one. */
private fun NavGraphBuilder.pictureScreen(route: String, shared: SharedTransitionScope, arguments: List<NamedNavArgument> = emptyList(), content: @Composable (NavBackStackEntry) -> Unit) =
    composable(route, arguments) { entry ->
        CompositionLocalProvider(LocalPictureTravel provides remember(shared, this) { PictureTravel(shared, this) }) { content(entry) }
    }

@Composable
private fun Main(viewModel: PocketNotesViewModel, saveViewModel: SaveViewModel) {
    val taste by viewModel.suggestionState.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    // The first screen is not known yet when the app starts, and the bar should be there from the start.
    val route = entry?.destination?.route ?: LINKS
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var saving by rememberSaveable { mutableStateOf(false) }
    var editingCollection by rememberSaveable { mutableStateOf<Long?>(null) }
    /** A collection made from a link's page takes that link straight away. */
    var linkForNewCollection by rememberSaveable { mutableStateOf<Long?>(null) }

    val updateStatus by viewModel.updateStatus.collectAsStateWithLifecycle()
    val updateNotice by viewModel.updateNotice.collectAsStateWithLifecycle()
    val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
    val chooseBackupPlace = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { it?.let(viewModel::backUp) }
    val chooseBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::restoreBackup) }
    val autoBackup by viewModel.autoBackupState.collectAsStateWithLifecycle()
    val chooseAutoBackupPlace = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { it?.let(viewModel::turnOnAutoBackup) }
    val linkToOpen by viewModel.linkToOpen.collectAsStateWithLifecycle()
    // Every file type, because storage apps label a backup in different ways and would grey it out.
    val restoreBackup = { context.pickFile(chooseBackup, arrayOf("*/*")) }

    val clipboard = LocalClipboard.current
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(SaveViewModel.MAX_IMAGES)) { images ->
        if (images.isNotEmpty()) {
            saveViewModel.startImages(images)
            saving = true
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.checkForUpdate()
        onPauseOrDispose {}
    }
    LaunchedEffect(linkToOpen) {
        linkToOpen?.let { id ->
            saving = false
            editingCollection = null
            val shown = nav.currentBackStackEntry?.takeIf { it.destination.route == DETAIL }?.arguments?.getLong("id")
            if (shown != id) nav.navigate("link/$id")
            viewModel.linkOpened()
        }
    }
    LaunchedEffect(backupMessage) {
        backupMessage?.let {
            snackbar.showSnackbar(it, duration = SnackbarDuration.Long)
            viewModel.backupMessageShown()
        }
    }

    Box(Modifier.fillMaxSize().background(AppTheme.colors.background)) {
        Column {
            SharedTransitionLayout(Modifier.weight(1f)) {
                NavHost(
                    nav, startDestination = LINKS,
                    enterTransition = { arrive(forward = true) }, exitTransition = { leave(forward = true) },
                    popEnterTransition = { arrive(forward = false) }, popExitTransition = { leave(forward = false) },
                ) {
                    pictureScreen(LINKS, this@SharedTransitionLayout) {
                        val suggestions by viewModel.suggestionList.collectAsStateWithLifecycle()
                        LinksScreen(
                            library, suggestions.items.filter { it.url !in suggestions.savedIds }, updateNotice, autoBackup.failed,
                            LinksActions(
                                open = { nav.navigate("link/$it") },
                                settings = { nav.navigate(SETTINGS) { launchSingleTop = true } },
                                update = { context.openLink(it.downloadUrl) },
                                updateLater = viewModel::hideUpdateNotice,
                                paste = {
                                    scope.launch {
                                        saveViewModel.start(clipboard.text(context))
                                        saving = true
                                    }
                                },
                                chooseImages = { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                restoreBackup = restoreBackup,
                                loadSuggestions = { viewModel.refreshSuggestions(false) },
                                openSuggestion = { nav.openPage(context, it.url, it.kind) },
                                allSuggestions = { nav.switchTo(SUGGESTIONS) },
                            ),
                        )
                    }
                    composable(SETTINGS) {
                        SettingsScreen(
                            BuildConfig.VERSION_NAME, updateStatus, autoBackup,
                            taste = tasteSummary(taste.languages, taste.place),
                            onTaste = { nav.navigate(TASTE) { launchSingleTop = true } },
                            onBack = { nav.popBackStack() },
                            onBackUp = {
                                if (library.links.isEmpty() && library.collections.isEmpty()) viewModel.nothingToBackUp()
                                else context.pickFile(chooseBackupPlace, "pocket-notes-${LocalDate.now()}.backup")
                            },
                            onRestore = restoreBackup,
                            onAutoBackup = { context.pickFile(chooseAutoBackupPlace, "pocket-notes-automatic.backup") },
                            onAutoBackupOff = viewModel::turnOffAutoBackup,
                            onUpdate = { context.openLink(it.downloadUrl) },
                        )
                    }
                    composable(SUGGESTIONS) {
                        val suggestions by viewModel.suggestionList.collectAsStateWithLifecycle()
                        SuggestionsScreen(
                            suggestions,
                            onKind = viewModel::setSuggestedKind,
                            onRefresh = viewModel::refreshSuggestions,
                            onOpen = { nav.openPage(context, it.url, it.kind) },
                            onSave = { viewModel.saveSuggestion(it) { scope.launch { snackbar.showSnackbar(savedMessage(null)) } } },
                            onOpenSaved = { nav.navigate("link/$it") },
                            onTaste = { nav.navigate(TASTE) { launchSingleTop = true } },
                        )
                    }
                    composable(TASTE) {
                        TasteScreen(taste.languages, taste.place, onBack = { nav.popBackStack() }, onDone = { languages, place ->
                            viewModel.setTaste(languages, place)
                            nav.popBackStack()
                        })
                    }
                    composable(POCKETS) {
                        CollectionsScreen(library, onOpen = { nav.navigate("collection/$it") }, onNew = { editingCollection = NEW_POCKET })
                    }
                    pictureScreen(POCKET, this@SharedTransitionLayout, withId) { backStackEntry ->
                        val collection = library.collection(backStackEntry.arguments?.getLong("id"))
                        if (collection != null) {
                            CollectionScreen(
                                collection, library.inCollection(collection.id), library::isOffline,
                                onBack = { nav.popBackStack() },
                                onOpen = { nav.navigate("link/$it") },
                                onEdit = { editingCollection = collection.id },
                                onDelete = { viewModel.deleteCollection(collection.id) },
                            )
                        } else {
                            LeaveIfGone(library, nav, POCKET)
                        }
                    }
                    pictureScreen(DETAIL, this@SharedTransitionLayout, withId) { backStackEntry ->
                        val link = library.link(backStackEntry.arguments?.getLong("id") ?: 0)
                        if (link != null) {
                            DetailScreen(
                                link, library.offlineState(link), library.collections,
                                DetailActions(
                                    back = { nav.popBackStack() },
                                    delete = {
                                        viewModel.delete(link.id) { deleted ->
                                            scope.launch {
                                                val result = snackbar.showSnackbar(if (deleted.isImage) "Image deleted" else "Link deleted", "Undo", duration = SnackbarDuration.Long)
                                                if (result == SnackbarResult.ActionPerformed) viewModel.restore(deleted)
                                            }
                                        }
                                    },
                                    open = { if (link.isImage) nav.navigate("image/${link.id}") { launchSingleTop = true } else nav.openPage(context, link.url, link.kind) },
                                    setDone = { viewModel.setDone(link.id, it) },
                                    setTitle = { viewModel.setTitle(link.id, it) },
                                    setNote = { viewModel.setNote(link.id, it) },
                                    setKind = { viewModel.setKind(link.id, it) },
                                    setReminder = { viewModel.setReminder(link.id, it) },
                                    setCollection = { viewModel.setCollection(link.id, it) },
                                    newCollection = { linkForNewCollection = link.id; editingCollection = NEW_POCKET },
                                    toggleIngredient = { viewModel.toggleIngredient(link.id, it) },
                                    retryPreview = { viewModel.retryPreview(link.id) },
                                    read = { nav.navigate("read/${link.id}") { launchSingleTop = true } },
                                    retryArticle = { viewModel.retryArticle(link.id) },
                                ),
                            )
                        } else {
                            LeaveIfGone(library, nav, DETAIL)
                        }
                    }
                    composable(IMAGE, withId) { backStackEntry ->
                        val link = library.link(backStackEntry.arguments?.getLong("id") ?: 0)
                        if (link != null) ImageScreen(link, onBack = { nav.popBackStack() }) else LeaveIfGone(library, nav, IMAGE)
                    }
                    composable(BROWSER) { backStackEntry ->
                        BrowserScreen(
                            backStackEntry.arguments?.getString("address").orEmpty(),
                            onClose = { nav.popBackStack(BROWSER, inclusive = true) },
                            onOpenElsewhere = { context.openLink(it) },
                        )
                    }
                    composable(READER, withId) { backStackEntry ->
                        val id = backStackEntry.arguments?.getLong("id") ?: 0
                        var article by remember { mutableStateOf<List<ArticleBlock>?>(null) }
                        LaunchedEffect(id) {
                            article = viewModel.article(id)
                            if (article == null) nav.popBackStack()
                        }
                        val link = library.link(id)
                        val blocks = article
                        if (link != null && blocks != null) {
                            ReaderScreen(
                                link, blocks,
                                onBack = { nav.popBackStack() },
                                onOpenLink = { nav.openPage(context, it, LinkKind.ARTICLE) },
                                onDone = {
                                    viewModel.setDone(id, true)
                                    nav.popBackStack()
                                },
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                route in withNavBar,
                enter = expandVertically(tween(CALM), Alignment.Top) + fadeIn(tween(CALM)), exit = shrinkVertically(tween(CALM), Alignment.Top) + fadeOut(tween(QUICK)),
            ) {
                NavBar(
                    route,
                    onLinks = { nav.switchTo(LINKS) },
                    onSuggestions = { nav.switchTo(SUGGESTIONS) },
                    onCollections = { if (route == POCKET) nav.popBackStack() else nav.switchTo(POCKETS) },
                    onSave = {
                        saveViewModel.start(collectionId = entry?.takeIf { route == POCKET }?.arguments?.getLong("id"))
                        saving = true
                    },
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 92.dp)) { data ->
            Toast(data.visuals.message, data.visuals.actionLabel, data::performAction)
        }
    }

    if (saving) {
        SaveSheet(saveViewModel, onDismiss = { saving = false }) { message ->
            saving = false
            scope.launch { snackbar.showSnackbar(message) }
        }
    }
    editingCollection?.let { id ->
        fun close() {
            editingCollection = null
            linkForNewCollection = null
        }
        CollectionSheet(library.collection(id), onDismiss = ::close) { collection: LinkCollection ->
            val linkId = linkForNewCollection
            viewModel.saveCollection(collection) { savedId -> if (linkId != null) viewModel.setCollection(linkId, savedId) }
            close()
        }
    }
}

fun savedMessage(collectionName: String?, images: Int = 0) = when {
    collectionName != null -> "Saved to $collectionName"
    images == 0 -> "Link saved"
    images == 1 -> "Image saved"
    else -> "$images images saved"
}

/** Steps back once the link or collection on screen has been deleted. */
@Composable
private fun LeaveIfGone(library: Library, nav: NavHostController, route: String) {
    LaunchedEffect(library.loaded) {
        if (library.loaded && nav.currentDestination?.route == route) nav.popBackStack()
    }
}

private fun NavHostController.switchTo(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun <I> Context.pickFile(picker: ManagedActivityResultLauncher<I, *>, input: I) {
    try {
        picker.launch(input)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "This phone has no app for choosing files", Toast.LENGTH_LONG).show()
    }
}

/** Shows a page inside the app, or in another app where that works better. */
private fun NavHostController.openPage(context: Context, url: String, kind: LinkKind) {
    val inOtherApp = when (placeToOpen(url, kind)) {
        OpenPlace.IN_APP -> false
        OpenPlace.OTHER_APP -> {
            context.openLink(url)
            true
        }
        OpenPlace.OTHER_APP_IF_INSTALLED -> context.openInItsOwnApp(url)
    }
    if (!inOtherApp) navigate("web/${Uri.encode(url)}") { launchSingleTop = true }
}

/** False when only a browser could show this address. Before Android 11 there is no way to tell. */
private fun Context.openInItsOwnApp(url: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
    return try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun Context.openLink(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "No app on this phone can open that link", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun NavBar(route: String?, onLinks: () -> Unit, onSuggestions: () -> Unit, onCollections: () -> Unit, onSave: () -> Unit) {
    val colors = AppTheme.colors
    Column(Modifier.background(colors.sheet)) {
        HorizontalDivider(color = colors.line)
        Row(Modifier.navigationBarsPadding().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem("Links", Icons.Links, route == LINKS, onLinks, Modifier.weight(0.85f))
            NavItem("Suggestions", Icons.Suggestions, route == SUGGESTIONS, onSuggestions, Modifier.weight(1.1f))
            NavItem("Collections", Icons.Collection, route == POCKETS || route == POCKET, onCollections, Modifier.weight(1.1f))
            Row(
                Modifier.padding(start = 6.dp).heightIn(min = 52.dp).clip(Shapes.control).background(colors.accent)
                    .clickable(role = Role.Button, onClick = onSave).padding(start = 14.dp, end = 17.dp),
                Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(Icons.Add, null, Modifier.size(19.dp), tint = colors.onAccent)
                Text("Save", style = Type.button, color = colors.onAccent, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = AppTheme.colors
    val tint by animateColorAsState(if (selected) colors.onSoft else colors.sub, tween(QUICK), label = "tint")
    val shown by animateFloatAsState(if (selected) 1f else 0f, tween(CALM, easing = FastOutSlowInEasing), label = "pill")
    Column(
        modifier.heightIn(min = 56.dp).clip(Shapes.control).selectable(selected, role = Role.Tab, onClick = onClick),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp, 28.dp), Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 0.4f + 0.6f * shown; alpha = shown }.background(colors.soft, Shapes.round))

            Icon(icon, null, Modifier.size(21.dp), tint = tint)
        }
        Text(label, Modifier.padding(top = 3.dp), style = Type.nav, color = tint, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Toast(message: String, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Ink, Shapes.control).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f), style = Type.detail, color = Color.White)
        if (action != null) {
            Text(
                action,
                Modifier.clip(Shapes.control).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 14.dp, vertical = 11.dp),
                style = Type.section, color = AppTheme.colors.accent,
            )
        }
    }
}

/** What was last copied, or nothing. */
suspend fun Clipboard.text(context: Context): String =
    getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
