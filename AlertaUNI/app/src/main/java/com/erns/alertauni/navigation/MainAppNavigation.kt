package com.erns.alertauni.navigation

import androidx.compose.foundation.layout.padding
import android.app.Activity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import com.erns.alertauni.ui.theme.esAlturaCompacta
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.erns.alertauni.screen.contact.StudentContactScreen
import com.erns.alertauni.screen.contact.TeacherContactScreen
import com.erns.alertauni.screen.course.StudentCourseScreen
import com.erns.alertauni.screen.login.LoginScreen
import com.erns.alertauni.screen.login.ProfileScreen
import com.erns.alertauni.screen.post.PostCommentScreen
import com.erns.alertauni.screen.post.PostScreen
import com.erns.alertauni.screen.post.PostViewModel
import com.erns.alertauni.screen.post.borradores.BorradoresScreen
import com.erns.alertauni.screen.post.nuevo.NuevoAnuncioScreen
import com.erns.alertauni.screen.post.nuevo.NuevoAnuncioViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.erns.alertauni.screen.course.CourseViewModel
import com.erns.alertauni.screen.course.NuevoCursoScreen
import android.Manifest
import androidx.compose.runtime.CompositionLocalProvider
import com.erns.alertauni.screen.login.LocalMenuCuenta
import com.erns.alertauni.screen.login.MenuCuenta
import com.erns.alertauni.screen.login.SesionViewModel
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first


@Composable
fun MainAppNavigation(navController: NavHostController = rememberNavController()) {
    // rememberSaveable: al girar la pantalla la Activity se recrea; con remember se perdía el rol
    // y se volvía a la pantalla de inicio de sesión.
    val userTypeSelected = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    // Contenedor común para el login y el menú (que se dibuja encima). Sin él, al cerrar
    // sesión el menú salía de la composición pero la ventana no se volvía a dibujar: se
    // seguía viendo el muro aunque el login ya estaba activo (recibía los toques a ciegas).
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = RouteScreen.Login.route
    ) {
        composable(RouteScreen.Login.route) {
            LoginScreen(
                onIncompleteProfile = {
                    navController.navigate(RouteScreen.Profile.route) {
                        popUpTo(RouteScreen.Login.route) {
                            inclusive = false
                        }
                    }
                },
                onLoginSuccess = {userType ->
                    userTypeSelected.value = userType
                }
            )
        }

        composable(RouteScreen.Profile.route) {
            ProfileScreen(
                onSignedOut = {
                    navController.popBackStack(RouteScreen.Login.route, inclusive = false)
                }
            )
        }

    }

    if(userTypeSelected.value.isNotEmpty()){
        // key: si se cierra sesión y entra otra cuenta, el menú (y su NavHost) se crea de cero.
        androidx.compose.runtime.key(userTypeSelected.value) {
            MainMenuScreen(
                userType = userTypeSelected.value,
                onSesionCerrada = { userTypeSelected.value = "" }
            )
        }
    }
    }
}

/** Resultado del formulario hacia el muro (SavedStateHandle de la entrada del muro). */
private const val RESULTADO_CLIENT_UUID = "enviado_client_uuid"
private const val RESULTADO_MENSAJE = "enviado_mensaje"
/** Resultado del formulario «Nuevo curso» hacia la pestaña Cursos. */
private const val RESULTADO_CURSO_CREADO = "curso_creado"

@Composable
fun MainMenuScreen(userType: String, onSesionCerrada: () -> Unit = {}) {
    // Menú de la cuenta de la cabecera: correo y «Cerrar sesión» (vuelve al inicio de sesión).
    val sesionViewModel: SesionViewModel = hiltViewModel()
    val correo by sesionViewModel.correo.collectAsStateWithLifecycle()
    val cerrando by sesionViewModel.cerrando.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    LaunchedEffect(Unit) { sesionViewModel.cargarCorreo() }
    val menuCuenta = MenuCuenta(
        correo = correo,
        cerrando = cerrando,
        onCerrarSesion = { sesionViewModel.cerrarSesion(contexto, onSesionCerrada) }
    )
    CompositionLocalProvider(LocalMenuCuenta provides menuCuenta) {
        ContenidoMenuPrincipal(userType)
    }
}

@Composable
private fun ContenidoMenuPrincipal(userType: String) {
    val items = mutableListOf<RouteMainMenu>()
    val fabAction = remember { mutableStateOf<() -> Unit>({}) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val currentBackStackEntry = navController.currentBackStackEntryAsState()
    val currentDestination = currentBackStackEntry.value?.destination?.route

    // Notificación tocada → se abre ese anuncio (detalle + comentarios); Atrás vuelve al muro.
    // Si la app estaba cerrada, este menú aparece tras iniciar sesión y entonces se navega.
    val anuncioPendiente by AperturaDesdeNotificacion.postId.collectAsStateWithLifecycle()
    LaunchedEffect(anuncioPendiente) {
        val id = anuncioPendiente ?: return@LaunchedEffect
        navController.currentBackStackEntryFlow.first() // espera a que el NavHost tenga su grafo
        navController.navigate(RouteScreen.Comment.route + "/$id") { launchSingleTop = true }
        AperturaDesdeNotificacion.consumir()
    }
    PedirPermisoNotificaciones()

    if (userType == "PROFESSOR") {
        items.addAll(
            listOf(
                RouteMainMenu.Posts,
                RouteMainMenu.TeacherContacts,
                RouteMainMenu.Courses
            )
        )
    } else if (userType == "STUDENT") {
        items.addAll(
            listOf(
                RouteMainMenu.Posts,
                RouteMainMenu.StudentContacts,
                RouteMainMenu.Courses
            )
        )
    }

    // Pestañas principales: con poca altura (teléfono en horizontal) la navegación pasa a un
    // riel lateral para no robar 80 dp de alto a la lista (incidencia PT-01). En vertical, barra inferior.
    val enPestana = items.any { it.route == currentDestination }
    val usarRiel = enPestana && esAlturaCompacta()
    val irAPestana: (RouteMainMenu) -> Unit = { screen ->
        navController.navigate(screen.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Texto e íconos claros sobre la cabecera azul.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
        // Al cerrar sesión el menú sale de la composición: se restauran los íconos oscuros
        // para el fondo claro del inicio de sesión (si no, quedaban blancos sobre blanco).
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                val window = (view.context as Activity).window
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
            }
        }
    }

    Scaffold(
        // Las cabeceras gestionan la barra de estado; la NavigationBar, la de navegación.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentDestination == RouteScreen.Posts.route && userType == "PROFESSOR") {
                // FAB extendido con etiqueta: la acción es explícita (antes era un "+" circular).
                ExtendedFloatingActionButton(
                    onClick = fabAction.value,
                    // Sin barra inferior (riel), el FAB debe quedar por encima de la barra de gestos.
                    modifier = if (usarRiel) Modifier.navigationBarsPadding() else Modifier,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Nuevo anuncio") },
                    containerColor = MyPrimaryColor,
                    contentColor = MyPrimaryForegroundColor,
                    shape = RoundedCornerShape(16.dp)
                )
            } else if (currentDestination == RouteMainMenu.Courses.route && userType == "PROFESSOR") {
                // Parte 1: el docente crea su curso y obtiene el código de clase para compartirlo.
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate(RouteScreen.NuevoCurso.route) },
                    modifier = if (usarRiel) Modifier.navigationBarsPadding() else Modifier,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Nuevo curso") },
                    containerColor = MyPrimaryColor,
                    contentColor = MyPrimaryForegroundColor,
                    shape = RoundedCornerShape(16.dp)
                )
            } else if (currentDestination == RouteMainMenu.Courses.route && userType == "STUDENT") {
                // Solo el estudiante se une a cursos (service-course-enroll exige rol estudiante).
                ExtendedFloatingActionButton(
                    onClick = fabAction.value,
                    modifier = if (usarRiel) Modifier.navigationBarsPadding() else Modifier,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Unirme a un curso") },
                    containerColor = MyPrimaryColor,
                    contentColor = MyPrimaryForegroundColor,
                    shape = RoundedCornerShape(16.dp)
                )
            }
        },
        bottomBar = {
            // La barra inferior solo se ve en las pestañas principales; el formulario y
            // los comentarios son pantallas de detalle con flecha atrás (como en Figma).
            if (enPestana && !usarRiel) NavigationBar {
                items.forEach { screen ->
                    NavigationBarItem(
                        selected = currentDestination == screen.route,
                        onClick = { irAPestana(screen) },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Row(Modifier.padding(innerPadding)) {
            if (usarRiel) {
                NavigationRail(containerColor = NavigationBarDefaults.containerColor) {
                    Spacer(Modifier.weight(1f))
                    items.forEach { screen ->
                        NavigationRailItem(
                            selected = currentDestination == screen.route,
                            onClick = { irAPestana(screen) },
                            icon = { Icon(screen.icon, contentDescription = screen.label) },
                            label = { Text(screen.label) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            NavHost(
                navController = navController,
                startDestination = RouteMainMenu.Posts.route,
                // Con el riel no hay barra inferior que reserve la zona de gestos del sistema.
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (usarRiel) Modifier.windowInsetsPadding(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)
                        ) else Modifier
                    )
            ) {
                composable(RouteMainMenu.Posts.route) { entry ->
                    val postViewModel: PostViewModel = hiltViewModel()
                    // Resultado del formulario: resalta el anuncio enviado y confirma.
                    val enviado by entry.savedStateHandle
                        .getStateFlow<String?>(RESULTADO_CLIENT_UUID, null).collectAsStateWithLifecycle()
                    // LaunchedEffect(key = enviado): se ejecuta cuando llega un resultado nuevo;
                    // luego se limpia para que una rotación no lo repita.
                    LaunchedEffect(enviado) {
                        enviado?.let { uuid ->
                            postViewModel.onEnviado(uuid, entry.savedStateHandle[RESULTADO_MENSAJE] ?: "Anuncio enviado")
                            entry.savedStateHandle[RESULTADO_CLIENT_UUID] = null
                        }
                    }
                    PostScreen(
                        onClickComment = { postId ->
                            navController.navigate(RouteScreen.Comment.route + "/$postId")
                        },
                        snackbarHostState = snackbarHostState,
                        onFabActionReady = { fabAction.value = it },
                        onNuevoAnuncio = { navController.navigate(RouteScreen.NuevoAnuncio.crear()) },
                        onBorradores = { navController.navigate(RouteScreen.Borradores.route) },
                        viewModel = postViewModel
                    )
                }
                composable(
                    route = RouteScreen.NuevoAnuncio.route + RouteScreen.NuevoAnuncio.ARGS,
                    arguments = listOf(
                        navArgument(NuevoAnuncioViewModel.ARG_CURSO) { type = NavType.StringType; defaultValue = "" },
                        navArgument(NuevoAnuncioViewModel.ARG_ESTUDIANTE) { type = NavType.StringType; defaultValue = "" },
                        navArgument(NuevoAnuncioViewModel.ARG_BORRADOR) { type = NavType.StringType; defaultValue = "" }
                    )
                ) {
                    NuevoAnuncioScreen(
                        onCerrar = { navController.popBackStack() },
                        onSalir = { mensaje ->
                            navController.popBackStack()
                            if (mensaje != null) scope.launch { snackbarHostState.showSnackbar(mensaje) }
                        },
                        onEnviado = { uuid, mensaje ->
                            // El resultado vuelve al muro aunque se haya abierto desde Contactos o Borradores.
                            navController.getBackStackEntry(RouteMainMenu.Posts.route).savedStateHandle.apply {
                                set(RESULTADO_MENSAJE, mensaje)
                                set(RESULTADO_CLIENT_UUID, uuid)
                            }
                            navController.navigate(RouteMainMenu.Posts.route) {
                                popUpTo(RouteMainMenu.Posts.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(RouteScreen.Borradores.route) {
                    BorradoresScreen(
                        onVolver = { navController.popBackStack() },
                        onContinuar = { id -> navController.navigate(RouteScreen.NuevoAnuncio.crear(borradorId = id)) }
                    )
                }
                composable(
                    route = RouteScreen.Comment.route + "/{postId}",
                    arguments = listOf(
                        navArgument("postId") {
                            type = NavType.StringType
                        }
                    )
                ) {
                    PostCommentScreen(onVolver = { navController.popBackStack() })
                }

                composable(RouteMainMenu.Courses.route) { entry ->
                    val courseViewModel: CourseViewModel = hiltViewModel()
                    // Curso creado en el formulario: se recarga la lista y se resalta; luego se
                    // limpia el resultado para que una rotación no lo repita.
                    val creado by entry.savedStateHandle
                        .getStateFlow<String?>(RESULTADO_CURSO_CREADO, null).collectAsStateWithLifecycle()
                    LaunchedEffect(creado) {
                        creado?.let {
                            courseViewModel.onCursoCreado(it)
                            entry.savedStateHandle[RESULTADO_CURSO_CREADO] = null
                        }
                    }
                    StudentCourseScreen(
                        snackbarHostState = snackbarHostState,
                        onFabActionReady = { fabAction.value = it },
                        onNuevoCurso = { navController.navigate(RouteScreen.NuevoCurso.route) },
                        viewModel = courseViewModel
                    )
                }
                composable(RouteScreen.NuevoCurso.route) {
                    NuevoCursoScreen(
                        onVolver = { navController.popBackStack() },
                        onCreado = { id ->
                            navController.previousBackStackEntry?.savedStateHandle?.set(RESULTADO_CURSO_CREADO, id)
                            navController.popBackStack()
                        }
                    )
                }

                composable(RouteMainMenu.TeacherContacts.route) {
                    TeacherContactScreen(
                        onNuevoPrivado = { cursoId, estudianteId ->
                            navController.navigate(RouteScreen.NuevoAnuncio.crear(cursoId, estudianteId))
                        }
                    )
                }
                composable(RouteMainMenu.StudentContacts.route) {
                    StudentContactScreen()
                }

            }
        }
    }
}

/**
 * Android 13+: pide POST_NOTIFICATIONS una vez que el usuario ya inició sesión y está en la
 * app (antes de que pueda llegar un aviso), no al abrirla en frío sobre la pantalla de login.
 * LaunchedEffect(Unit): una sola vez por entrada al menú principal.
 */
@Composable
private fun PedirPermisoNotificaciones() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        Log.d("Notificaciones", "Permiso de notificaciones ${if (concedido) "concedido" else "denegado"}")
    }
    LaunchedEffect(Unit) {
        val concedido = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!concedido) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
