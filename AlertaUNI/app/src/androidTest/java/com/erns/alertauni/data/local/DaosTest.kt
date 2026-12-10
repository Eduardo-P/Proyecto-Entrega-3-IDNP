package com.erns.alertauni.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** DAOs con Room en memoria: orden del muro, aislamiento por cuenta y outbox. */
@RunWith(AndroidJUnit4::class)
class DaosTest {

    private lateinit var db: AppDatabase
    private val docente = "uid-docente"
    private val otro = "uid-otro"

    @Before
    fun abrir() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun cerrar() = db.close()

    private fun post(cuenta: String, id: Long, creado: Long, titulo: String = "Anuncio $id") = MuroPostEntity(
        cuenta = cuenta, postId = id, courseCatalogId = "IDNP26A", courseCode = "IDNP",
        courseName = "Introducción", authorId = "uid-docente", authorName = "Docente",
        title = titulo, content = "Contenido", allowComments = true, countComments = 0,
        isPrivate = false, receiverId = null, receiverName = null, priority = 2,
        archivedAt = null, createdAtMillis = creado, published = "hoy", clientUuid = null
    )

    private fun pendiente(cuenta: String, uuid: String) = PendingPostEntity(
        clientUuid = uuid, cuenta = cuenta, courseCatalogId = "IDNP26A", courseCode = "IDNP",
        courseName = "Introducción", title = "Pendiente", content = "Texto", priority = 1,
        allowComments = true, isPrivate = false, receiverId = null, receiverName = null,
        creadoEn = 1L, actualizadoEn = 1L
    )

    @Test
    fun muroOrdenaMasRecientesPrimero() = runTest {
        val dao = db.muroPostDao()
        dao.upsert(listOf(post(docente, 1, 100), post(docente, 3, 300), post(docente, 2, 200)))
        assertEquals(listOf(3L, 2L, 1L), dao.observar(docente).first().map { it.postId })
    }

    @Test
    fun muroAisladoPorCuenta() = runTest {
        val dao = db.muroPostDao()
        dao.upsert(listOf(post(docente, 1, 100), post(otro, 2, 200)))
        assertEquals(listOf(1L), dao.observar(docente).first().map { it.postId })
        assertEquals(listOf(2L), dao.observar(otro).first().map { it.postId })
    }

    @Test
    fun reemplazarCuentaActualizaQuitaYNoTocaOtraCuenta() = runTest {
        val dao = db.muroPostDao()
        dao.upsert(listOf(post(docente, 1, 100), post(docente, 2, 200), post(otro, 9, 900)))
        // El servidor ahora devuelve: el 2 modificado y uno nuevo (el 1 ya no es visible).
        dao.reemplazarCuenta(docente, listOf(post(docente, 2, 200, "Editado"), post(docente, 3, 300)))
        val muro = dao.observar(docente).first()
        assertEquals(listOf(3L, 2L), muro.map { it.postId })
        assertEquals("Editado", muro.last().title)
        assertEquals(listOf(9L), dao.observar(otro).first().map { it.postId })
    }

    @Test
    fun borradoresAisladosPorCuenta() = runTest {
        val dao = db.draftDao()
        val id = dao.insertar(
            DraftEntity(
                cuenta = docente, privado = false, cursoId = "IDNP26A", cursoCodigo = "IDNP",
                estudianteId = null, estudianteNombre = null, prioridad = 2, titulo = "T",
                contenido = "C", permitirComentarios = true, creadoEn = 1, editadoEn = 1
            )
        )
        assertEquals(1, dao.observar(docente).first().size)
        assertTrue(dao.observar(otro).first().isEmpty())
        assertNull(dao.obtener(id, otro))          // otra cuenta no puede leerlo por id
        assertEquals(0, dao.eliminar(id, otro))     // ni borrarlo
    }

    @Test
    fun confirmarEnvioMueveElPendienteAlMuroEnUnaTransaccion() = runTest {
        val pend = db.pendingPostDao()
        pend.insertar(pendiente(docente, "uuid-1"))
        assertEquals(1, pend.observarNoEnviados(docente).first().size)

        pend.confirmarEnvio("uuid-1", post(docente, 15, 500).copy(clientUuid = "uuid-1"), 2L)

        assertTrue(pend.observarNoEnviados(docente).first().isEmpty())   // ya no se ve como pendiente
        assertEquals(EstadoEnvio.ENVIADO, pend.obtener("uuid-1")!!.estado)
        assertEquals(15L, pend.obtener("uuid-1")!!.serverPostId)
        assertEquals(listOf(15L), db.muroPostDao().observar(docente).first().map { it.postId })
    }

    @Test
    fun confirmarDosVecesNoDuplicaEnElMuro() = runTest {
        // Si el Worker reintenta y el servidor responde con el mismo post (duplicate=true),
        // el upsert por (cuenta, postId) deja una sola fila.
        val pend = db.pendingPostDao()
        pend.insertar(pendiente(docente, "uuid-2"))
        pend.confirmarEnvio("uuid-2", post(docente, 20, 500), 2L)
        pend.confirmarEnvio("uuid-2", post(docente, 20, 500), 3L)
        assertEquals(1, db.muroPostDao().observar(docente).first().size)
    }

    @Test
    fun pendientesAisladosYFallosCuentanIntentos() = runTest {
        val pend = db.pendingPostDao()
        pend.insertar(pendiente(docente, "uuid-3"))
        pend.insertar(pendiente(otro, "uuid-4"))
        assertEquals(listOf("uuid-3"), pend.observarNoEnviados(docente).first().map { it.clientUuid })

        pend.registrarFallo("uuid-3", EstadoEnvio.PENDIENTE, "timeout", 5L)
        pend.registrarFallo("uuid-3", EstadoEnvio.ERROR, "INVALID_DATA", 6L)
        val p = pend.obtener("uuid-3")!!
        assertEquals(2, p.intentos)
        assertEquals(EstadoEnvio.ERROR, p.estado)
        assertEquals("INVALID_DATA", p.ultimoError)

        assertEquals(0, pend.descartar("uuid-3", otro))   // otra cuenta no puede descartarlo
        assertEquals(1, pend.descartar("uuid-3", docente))
    }

    @Test
    fun noSePuedeDescartarMientrasSeEnvia() = runTest {
        val pend = db.pendingPostDao()
        pend.insertar(pendiente(docente, "uuid-5"))
        pend.cambiarEstado("uuid-5", EstadoEnvio.ENVIANDO, 2L)
        assertEquals(0, pend.descartar("uuid-5", docente))
    }
}
