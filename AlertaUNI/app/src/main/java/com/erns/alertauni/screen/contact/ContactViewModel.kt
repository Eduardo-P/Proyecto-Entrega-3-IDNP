package com.erns.alertauni.screen.contact

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.data.model.CourseCatalogRequest
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.model.StudentEntity
import com.erns.alertauni.data.repository.ContactRepository
import com.erns.alertauni.data.repository.StudentRepository
import com.erns.alertauni.domain.manager.DataStoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Un docente del estudiante con los cursos que le dicta (pestaña Contactos del estudiante). */
data class DocenteContacto(val nombre: String, val email: String, val cursos: List<String>)

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val contactRepository: ContactRepository,
    private val studentRepository: StudentRepository,
    private val dataStoreHelper: DataStoreHelper
) : ViewModel() {
    private val TAG = "ContactViewModel"
    private val _students = MutableStateFlow<List<StudentEntity>>(emptyList())
    val students: StateFlow<List<StudentEntity>> = _students

    private val _studentEnrollmentList = MutableStateFlow<List<StudentEnrollment>>(emptyList())
    val studentEnrollmentList: StateFlow<List<StudentEnrollment>> =
        _studentEnrollmentList.asStateFlow()

    /** null mientras carga; luego éxito o fallo de la descarga de cursos. */
    private val _cursosCargados = MutableStateFlow<Boolean?>(null)
    val cursosCargados: StateFlow<Boolean?> = _cursosCargados

    /**
     * Docentes del estudiante, agrupados por correo, a partir de los mismos cursos
     * matriculados (service-student-enrollment trae el docente de cada grupo): no hay otra descarga.
     */
    val docentes: StateFlow<List<DocenteContacto>> = _studentEnrollmentList
        .map { cursos ->
            cursos.groupBy { it.email.lowercase() }.map { (_, grupo) ->
                val d = grupo.first()
                DocenteContacto(
                    nombre = "${d.firstname} ${d.surname}",
                    email = d.email,
                    cursos = grupo.map { "${it.courseCode} ${it.groupType}" }.distinct().sorted()
                )
            }.sortedBy { it.nombre.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Nombre del docente en sesión (antes estaba escrito a mano en TeacherContactScreen).
    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username

    init {
        viewModelScope.launch {
            _username.value = dataStoreHelper.getFirstname() + " " + dataStoreHelper.getSurname()
        }
        getCourses()
    }

    fun getCourses() {
        viewModelScope.launch {
            studentRepository.getStudentEnrollment()
                .onSuccess {
                    _studentEnrollmentList.value = it
                    _cursosCargados.value = true
                }.onFailure {
                    Log.d(TAG, it.message.toString())
                    if (_cursosCargados.value != true) _cursosCargados.value = false
                }
        }

    }

    fun getStudentByCourse(courseCatalogRequest: CourseCatalogRequest) {
        viewModelScope.launch {
            contactRepository.getStudentsByCourse(courseCatalogRequest).onSuccess {
                _students.value = it
            }.onFailure {
                Log.d(TAG, it.message.toString())
            }
        }
    }
}