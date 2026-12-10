package com.erns.alertauni.screen.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Abre la app de correo con el destinatario ya puesto (mailto: solo lo atienden apps de correo). */
fun escribirCorreo(context: Context, correo: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$correo"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No hay una aplicación de correo instalada", Toast.LENGTH_SHORT).show()
    }
}
