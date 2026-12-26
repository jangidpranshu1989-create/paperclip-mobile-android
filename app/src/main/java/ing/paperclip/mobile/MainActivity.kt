package ing.paperclip.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import ing.paperclip.mobile.core.model.ApprovalStatus
import ing.paperclip.mobile.ui.MainViewModel
import ing.paperclip.mobile.ui.screens.*
import ing.paperclip.mobile.ui.theme.LocalPaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipColors
import ing.paperclip.mobile.ui.theme.PaperclipTheme

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

private val bottomTabs = listOf(
    BottomTab("home", "Home", Icons.Outlined.Home),
    BottomTab("tasks", "Tasks", Icons.Outlined.TaskAlt),
    BottomTab("team", "Team", Icons.Outlined.Groups),
    BottomTab("inbox", "Inbox", Icons.Outlined.Inbox),
    BottomTab("more", "More", Icons.Outlined.GridView),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PaperclipApp).container
        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(container))
            val state by vm.uiState.collectAsStateWithLifecycle()
            PaperclipTheme(themeMode = state.themeMode) {
                PaperclipRoot(state = state, viewModel = vm)
            }
        }
    }
}

@Composable
private fun PaperclipRoot(state: ing.paperclip.mobile.ui.AppUiState, viewModel: MainViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    if (state.loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PaperclipColors.LivenessBlue)
        }
        return
    }

    if (state.activeCompany == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                OnboardingScreen(
                    onQuickStart = viewModel::quickStartCompany,
                    onCreateCompany = viewModel::createCompany,
                    onImportJson = viewModel::importCompanyJson,
                )
            }
        }
        return
    }

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "home"
    val showBottomBar = bottomTabs.any { it.route == currentRoute }
    val pendingApprovals = state.approvals.count { it.status == ApprovalStatus.PENDING.name }
    val openIncidents = state.budgetIncidents.count { !it.resolved }
    val inboxBadge = pendingApprovals + openIncidents
    var triggerNewTask by remember { mutableStateOf(false) }
    val extra = LocalPaperclipColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = extra.border)
                    NavigationBar(containerColor = extra.rail, tonalElevation = 0.dp) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab.route == "inbox" && inboxBadge > 0) {
                                        BadgedBox(badge = { Badge(containerColor = PaperclipColors.LivenessBlue) { Text("$inboxBadge") } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PaperclipColors.LivenessBlue,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = PaperclipColors.LivenessBlue.copy(alpha = 0.14f),
                                    unselectedIconColor = extra.muted,
                                    unselectedTextColor = extra.muted,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
            composable("home") {
                HomeScreen(
                    state = state,
                    onSwitchCompany = viewModel::switchCompany,
                    onCreateCompany = viewModel::createCompany,
                    onToggleCompanyPause = viewModel::toggleCompanyPause,
                    onOpenTasks = { navController.navigate("tasks") { popUpTo("home") { saveState = true }; launchSingleTop = true } },
                    onOpenTask = { id -> navController.navigate("task/$id") },
                    onOpenTeam = { navController.navigate("team") { popUpTo("home") { saveState = true }; launchSingleTop = true } },
                    onOpenInbox = { navController.navigate("inbox") { popUpTo("home") { saveState = true }; launchSingleTop = true } },
                    onOpenCosts = { navController.navigate("costs") },
                    onWakeTeam = viewModel::wakeAllIdleAgents,
                    onQuickNewTask = {
                        triggerNewTask = true
                        navController.navigate("tasks") { popUpTo("home") { saveState = true }; launchSingleTop = true }
                    },
                    onDecideApproval = { id, approve -> viewModel.decideApproval(id, approve) },
                )
            }
            composable("tasks") {
                TasksScreen(
                    state = state,
                    openCreateInitially = triggerNewTask,
                    onConsumedCreateTrigger = { triggerNewTask = false },
                    onOpenTask = { id -> navController.navigate("task/$id") },
                    onCreateTask = { t, d, p, a, g, pr -> viewModel.createIssue(t, d, p, a, g, pr) },
                )
            }
            composable("task/{issueId}", arguments = listOf(navArgument("issueId") { type = NavType.StringType })) { entry ->
                val issueId = entry.arguments?.getString("issueId").orEmpty()
                TaskDetailScreen(
                    issueId = issueId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenTask = { id -> navController.navigate("task/$id") },
                )
            }
            composable("team") {
                TeamScreen(
                    state = state,
                    onOpenAgent = { id -> navController.navigate("agent/$id") },
                    onWakeAgent = viewModel::wakeAgent,
                    onTogglePause = viewModel::toggleAgentPause,
                    onHireAgent = viewModel::hireAgent,
                )
            }
            composable("agent/{agentId}", arguments = listOf(navArgument("agentId") { type = NavType.StringType })) { entry ->
                val agentId = entry.arguments?.getString("agentId").orEmpty()
                AgentDetailScreen(
                    agentId = agentId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("inbox") {
                InboxScreen(
                    state = state,
                    onDecideApproval = viewModel::decideApproval,
                    onOpenCosts = { navController.navigate("costs") },
                )
            }
            composable("more") {
                MoreScreen(
                    state = state,
                    onNavigate = { route -> navController.navigate(route) },
                    onThemeChange = viewModel::setThemeMode,
                    onExportCompany = viewModel::exportActiveCompanyJson,
                    onImportCompany = viewModel::importCompanyJson,
                    onDeleteCompany = viewModel::deleteActiveCompany,
                )
            }
            composable("goals") { GoalsScreen(state, viewModel) { navController.popBackStack() } }
            composable("projects") { ProjectsScreen(state, viewModel) { navController.popBackStack() } }
            composable("routines") { RoutinesScreen(state, viewModel) { navController.popBackStack() } }
            composable("costs") { CostsScreen(state, viewModel) { navController.popBackStack() } }
            composable("secrets") { SecretsScreen(state, viewModel) { navController.popBackStack() } }
            composable("remote") { RemoteServerScreen(state, viewModel) { navController.popBackStack() } }
        }
    }
}
